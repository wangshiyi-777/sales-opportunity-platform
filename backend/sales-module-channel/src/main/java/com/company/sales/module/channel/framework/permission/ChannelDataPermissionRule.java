package com.company.sales.module.channel.framework.permission;

import com.company.sales.framework.datapermission.core.rule.DataPermissionRule;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Lazy;

import java.util.Map;
import java.util.Set;

@Component
public class ChannelDataPermissionRule implements DataPermissionRule {

    private static final Map<String, String> PARENTS = Map.ofEntries(
            Map.entry("channel_opportunity", "{table}.id"),
            Map.entry("channel_opportunity_party", "{table}.opportunity_id"),
            Map.entry("channel_opportunity_member", "{table}.opportunity_id"),
            Map.entry("channel_follow_up", "{table}.opportunity_id"),
            Map.entry("channel_requirement", "{table}.opportunity_id"),
            Map.entry("channel_solution_version", "{table}.opportunity_id"),
            Map.entry("channel_solution_item", parent("solution_version", "solution_version_id", "opportunity_id")),
            Map.entry("channel_quote_version", "{table}.opportunity_id"),
            Map.entry("channel_quote_item", parent("quote_version", "quote_version_id", "opportunity_id")),
            Map.entry("channel_contract", "{table}.opportunity_id"),
            Map.entry("channel_contract_party", parent("contract", "contract_id", "opportunity_id")),
            Map.entry("channel_contract_relation", parent("contract", "own_contract_id", "opportunity_id")),
            Map.entry("channel_contract_adjustment", parent("contract", "contract_id", "opportunity_id")),
            Map.entry("channel_project", "{table}.opportunity_id"),
            Map.entry("channel_project_scope", parent("project", "project_id", "opportunity_id")),
            Map.entry("channel_change", parent("project", "project_id", "opportunity_id")),
            Map.entry("channel_change_item", "(SELECT parent_project.opportunity_id FROM channel_change parent_change"
                    + " JOIN channel_project parent_project ON parent_project.id=parent_change.project_id"
                    + " AND parent_project.tenant_id=parent_change.tenant_id WHERE parent_change.id={table}.change_id"
                    + " AND parent_change.tenant_id={table}.tenant_id AND parent_change.deleted=0 AND parent_project.deleted=0)"),
            Map.entry("channel_acceptance", parent("project", "project_id", "opportunity_id")),
            Map.entry("channel_receivable_plan", parent("contract", "contract_id", "opportunity_id")),
            Map.entry("channel_receipt", "{table}.opportunity_id"),
            Map.entry("channel_invoice", "{table}.opportunity_id"),
            Map.entry("channel_receipt_allocation", parent("receipt", "receipt_id", "opportunity_id")),
            Map.entry("channel_task", "{table}.opportunity_id"),
            Map.entry("channel_notification_draft", "{table}.opportunity_id"),
            Map.entry("channel_import_clue", "{table}.opportunity_id"),
            Map.entry("channel_event", "{table}.opportunity_id"),
            Map.entry("channel_ai_run", "{table}.opportunity_id"),
            Map.entry("channel_ai_tool_call", parent("ai_run", "ai_run_id", "opportunity_id")),
            Map.entry("channel_party", "{table}.id"),
            Map.entry("channel_party_contact", parent("party", "party_id", "id")),
            // 研发：已匹配仓库按所属商机，未匹配仓库只对有「研发查看」权限的人可见
            Map.entry("channel_dev_repository", "{table}.opportunity_id"),
            Map.entry("channel_dev_repo_analysis", "{table}.repository_id"),
            Map.entry("channel_dev_repo_match", "{table}.repository_id"),
            Map.entry("channel_dev_commit", "{table}.repository_id"),
            Map.entry("channel_dev_change_request", "{table}.repository_id"),
            Map.entry("channel_ai_review_task", "{table}.repository_id"),
            Map.entry("channel_ai_review_issue", "{table}.repository_id"),
            // 二期：财务指令与收件箱按商机归属；收件箱未认领时按投递人可见（见 isInboxVisible 的自定义规则）
            Map.entry("channel_finance_instruction", "{table}.opportunity_id"),
            Map.entry("channel_inbox_item", "{table}.matched_opportunity_id"),
            Map.entry("channel_delivery_item", "{table}.opportunity_id"));

    @Resource
    @Lazy
    private ChannelBusinessGuard businessGuard;

    @Override
    public Set<String> getTableNames() {
        return PARENTS.keySet();
    }

    @Override
    public Expression getExpression(String tableName, Alias tableAlias) {
        String qualifier = tableAlias == null ? tableName : tableAlias.getName();
        String condition;
        if (DEV_TABLES.contains(tableName)) {
            condition = devVisibility(qualifier, tableName);
        } else if ("channel_party".equals(tableName)) {
            condition = partyVisibility(qualifier);
        } else if ("channel_party_contact".equals(tableName)) {
            condition = "EXISTS (SELECT 1 FROM channel_party channel_scope_party WHERE channel_scope_party.id="
                    + qualifier + ".party_id AND channel_scope_party.tenant_id=" + qualifier
                    + ".tenant_id AND channel_scope_party.deleted=0 AND " + partyVisibility("channel_scope_party") + ")";
        } else if ("channel_ai_run".equals(tableName)) {
            // AI 运行：挂在商机上的按商机套数据权限；仓库级运行（深度分析、仓库匹配等）没有商机，
            // opportunity_id 是 NULL 或 0，按商机过滤会一条都看不到（调用监控空白的根因）。
            condition = aiVisibility(qualifier + ".opportunity_id");
        } else if ("channel_ai_tool_call".equals(tableName)) {
            // 工具调用挂在 AI 运行上：同样要认「没有商机的运行」
            condition = aiVisibility("(SELECT channel_scope_run.opportunity_id FROM channel_ai_run channel_scope_run"
                    + " WHERE channel_scope_run.id=" + qualifier + ".ai_run_id AND channel_scope_run.tenant_id="
                    + qualifier + ".tenant_id AND channel_scope_run.deleted=0)");
        } else {
            String parentId = PARENTS.get(tableName).replace("{table}", qualifier);
            // F-05/P2：数据权限框架的 getExpression 拿不到 SQL 类型（SELECT/UPDATE/DELETE），
            // 而本规则会被同时注入到对这些财务表本身的 UPDATE（MySQL 1093 self-update-in-FROM）。
            // 因此对「会成为 UPDATE 目标」的 3 张财务规则表统一用派生表形式；SELECT 用派生表结果正确、
            // 仅 EXPLAIN 稍重（派生表 LIMIT 巨值可被优化器穿透）。channel_payable 不在 PARENTS（不是规则表），
            // 不会走到这里更新自身，故不纳入。
            boolean financeUpdateTarget = Set.of("channel_receipt", "channel_invoice",
                    "channel_finance_instruction").contains(tableName);
            String visibility = businessGuard.visibility("channel_scope_op", false, financeUpdateTarget);
            if ("channel_opportunity_member".equals(tableName)) {
                visibility = visibility.replace("FROM channel_opportunity_member channel_scope_member",
                        "FROM (SELECT opportunity_id,tenant_id,deleted,user_id,access_level FROM channel_opportunity_member"
                                + " WHERE tenant_id=" + ChannelTenantContext.tenantId()
                                + " LIMIT 18446744073709551615) channel_scope_member");
            }
            if ("channel_project".equals(tableName)) {
                visibility = visibility.replace("FROM channel_project channel_scope_proj",
                        "FROM (SELECT opportunity_id,tenant_id,deleted,owner_user_id FROM channel_project"
                                + " WHERE tenant_id=" + ChannelTenantContext.tenantId()
                                + " LIMIT 18446744073709551615) channel_scope_proj");
            }
            condition = "channel_opportunity".equals(tableName) ? businessGuard.visibility(qualifier, false)
                    : "EXISTS (SELECT 1 FROM channel_opportunity channel_scope_op WHERE channel_scope_op.id="
                    + parentId + " AND channel_scope_op.tenant_id=" + ChannelTenantContext.tenantId()
                    + " AND channel_scope_op.deleted=0 AND " + visibility + ")";
            if ("channel_task".equals(tableName)) {
                // 渠道级待办（还款承诺、诉讼时效）没有商机，负责人本人可见
                condition = "((" + qualifier + ".opportunity_id IS NULL AND " + qualifier + ".owner_user_id="
                        + SecurityFrameworkUtils.getLoginUserId() + ") OR " + condition + ")";
            }
            if ("channel_project".equals(tableName)) {
                // 内部项目（没有商机）没有可套用的商机范围：负责人本人、或有研发查看权限的人可见
                condition = "((" + qualifier + ".opportunity_id IS NULL AND "
                        + businessGuard.internalProjectVisibility(qualifier) + ") OR " + condition + ")";
            }
            if ("channel_inbox_item".equals(tableName)) {
                // 收件箱：还没认领商机的（matched_opportunity_id 为 NULL）投递人自己可见，总控可见全部
                condition = "((" + qualifier + ".matched_opportunity_id IS NULL AND ("
                        + qualifier + ".submitter_user_id=" + SecurityFrameworkUtils.getLoginUserId()
                        + " OR " + businessGuard.hasPermission("channel:finance:secret") + ")) OR " + condition + ")";
            }
        }
        try {
            return CCJSqlParserUtil.parseCondExpression(condition);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot build channel data permission", error);
        }
    }

    /** 研发相关的表（都挂在仓库上） */
    private static final java.util.Set<String> DEV_TABLES = java.util.Set.of(
            "channel_dev_repository", "channel_dev_repo_analysis", "channel_dev_repo_match", "channel_dev_commit",
            "channel_dev_change_request", "channel_ai_review_task", "channel_ai_review_issue");

    /**
     * AI 运行 / 工具调用的可见性。
     *
     * <p>挂在商机上的（速览、深度分析某个商机、匹配建议）按商机套数据权限；
     * 仓库级运行（仓库深度分析、仓库匹配判定）没有商机，{@code opportunity_id} 是 NULL 或 0，
     * 按商机过滤会一条都看不到——这类按研发可见性处理：有 {@code channel:project-dev:query} 的人能看到。
     *
     * @param opportunityIdExpression 取商机编号的 SQL 表达式（可能为 NULL）
     */
    private String aiVisibility(String opportunityIdExpression) {
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            // 定时任务没有登录用户：不按用户范围过滤（与 visibility() 一致）
            return "1=1";
        }
        String byOpportunity = "EXISTS (SELECT 1 FROM channel_opportunity channel_scope_op WHERE channel_scope_op.id="
                + opportunityIdExpression + " AND channel_scope_op.tenant_id=" + ChannelTenantContext.tenantId()
                + " AND channel_scope_op.deleted=0 AND " + businessGuard.visibility("channel_scope_op", false) + ")";
        String noOpportunity = "(" + opportunityIdExpression + " IS NULL OR " + opportunityIdExpression + " = 0)";
        if (businessGuard.hasPermission("channel:project-dev:query")) {
            return "(" + noOpportunity + " OR " + byOpportunity + ")";
        }
        return "(NOT " + noOpportunity + " AND " + byOpportunity + ")";
    }

    /**
     * 研发可见性：已匹配的仓库按所属商机套用数据权限；未匹配的仓库没有商机，只对有
     * {@code channel:project-dev:query} 权限的人可见（不能因为没有商机就所有人可见/不可见）。
     */
    private String devVisibility(String qualifier, String tableName) {
        if (SecurityFrameworkUtils.getLoginUserId() == null) {
            // 定时任务没有登录用户：不按用户范围过滤（与 visibility() 一致），否则未匹配/内部项目的仓库会被挡掉
            return "1=1";
        }
        boolean repository = "channel_dev_repository".equals(tableName);
        String opportunityId = repository ? qualifier + ".opportunity_id"
                : "(SELECT dev_scope_repo.opportunity_id FROM channel_dev_repository dev_scope_repo"
                + " WHERE dev_scope_repo.id=" + qualifier + ".repository_id AND dev_scope_repo.tenant_id="
                + qualifier + ".tenant_id AND dev_scope_repo.deleted=0)";
        String visibility = businessGuard.visibility("dev_scope_op", false);
        if ("channel_dev_repository".equals(tableName)) {
            visibility = visibility.replace("FROM channel_dev_repository channel_scope_repo",
                    "FROM (SELECT id,opportunity_id,tenant_id,deleted FROM channel_dev_repository"
                            + " WHERE tenant_id=" + ChannelTenantContext.tenantId()
                            + " LIMIT 18446744073709551615) channel_scope_repo");
        }
        if ("channel_dev_commit".equals(tableName)) {
            visibility = visibility.replace("JOIN channel_dev_commit channel_scope_commit",
                    "JOIN (SELECT repository_id,tenant_id,deleted,user_id,author_email FROM channel_dev_commit"
                            + " WHERE tenant_id=" + ChannelTenantContext.tenantId()
                            + " LIMIT 18446744073709551615) channel_scope_commit");
        }
        String byOpportunity = "EXISTS (SELECT 1 FROM channel_opportunity dev_scope_op WHERE dev_scope_op.id="
                + opportunityId + " AND dev_scope_op.tenant_id=" + ChannelTenantContext.tenantId()
                + " AND dev_scope_op.deleted=0 AND " + visibility + ")";
        if (businessGuard.hasPermission("channel:project-dev:query")) {
            return "(" + opportunityId + " IS NULL OR " + byOpportunity + ")";
        }
        return "(" + opportunityId + " IS NOT NULL AND " + byOpportunity + ")";
    }

    /**
     * 参与主体可见性：维护负责人本人可见，或该主体参与了当前用户可见的商机。
     */
    private String partyVisibility(String alias) {
        return businessGuard.partyVisibility(alias);
    }

    private static String parent(String resource, String foreignKey, String opportunityColumn) {
        return "(SELECT channel_scope_parent." + opportunityColumn + " FROM channel_" + resource
                + " channel_scope_parent WHERE channel_scope_parent.id={table}." + foreignKey
                + " AND channel_scope_parent.tenant_id={table}.tenant_id AND channel_scope_parent.deleted=0)";
    }
}
