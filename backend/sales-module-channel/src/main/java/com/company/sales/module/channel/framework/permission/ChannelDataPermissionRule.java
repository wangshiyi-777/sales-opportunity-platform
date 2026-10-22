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
            Map.entry("channel_party_contact", parent("party", "party_id", "id")));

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
        if ("channel_party".equals(tableName)) {
            condition = partyVisibility(qualifier);
        } else if ("channel_party_contact".equals(tableName)) {
            condition = "EXISTS (SELECT 1 FROM channel_party channel_scope_party WHERE channel_scope_party.id="
                    + qualifier + ".party_id AND channel_scope_party.tenant_id=" + qualifier
                    + ".tenant_id AND channel_scope_party.deleted=0 AND " + partyVisibility("channel_scope_party") + ")";
        } else {
            String parentId = PARENTS.get(tableName).replace("{table}", qualifier);
            String visibility = businessGuard.visibility("channel_scope_op", false);
            if ("channel_opportunity_member".equals(tableName)) {
                visibility = visibility.replace("FROM channel_opportunity_member channel_scope_member",
                        "FROM (SELECT opportunity_id,tenant_id,deleted,user_id,access_level FROM channel_opportunity_member"
                                + " WHERE tenant_id=" + ChannelTenantContext.tenantId()
                                + " LIMIT 18446744073709551615) channel_scope_member");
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
        }
        try {
            return CCJSqlParserUtil.parseCondExpression(condition);
        } catch (Exception error) {
            throw new IllegalStateException("Cannot build channel data permission", error);
        }
    }

    /**
     * 参与主体可见性：维护负责人本人可见，或该主体参与了当前用户可见的商机。
     */
    private String partyVisibility(String alias) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        Long tenantId = ChannelTenantContext.tenantId();
        String visibility = businessGuard.visibility("party_scope_op", false);
        return "(" + alias + ".owner_user_id=" + userId
                + " OR EXISTS (SELECT 1 FROM channel_opportunity_party channel_scope_link"
                + " JOIN channel_opportunity party_scope_op ON party_scope_op.id=channel_scope_link.opportunity_id"
                + " AND party_scope_op.tenant_id=channel_scope_link.tenant_id"
                + " WHERE channel_scope_link.party_id=" + alias + ".id AND channel_scope_link.tenant_id=" + tenantId
                + " AND channel_scope_link.deleted=0 AND party_scope_op.deleted=0 AND " + visibility + "))";
    }

    private static String parent(String resource, String foreignKey, String opportunityColumn) {
        return "(SELECT channel_scope_parent." + opportunityColumn + " FROM channel_" + resource
                + " channel_scope_parent WHERE channel_scope_parent.id={table}." + foreignKey
                + " AND channel_scope_parent.tenant_id={table}.tenant_id AND channel_scope_parent.deleted=0)";
    }
}
