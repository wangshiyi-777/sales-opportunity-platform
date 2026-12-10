package com.company.sales.module.channel.service.mobile;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 移动端查询：首页（我的待办/今日跟进/金额）、商机列表与详情。
 *
 * <p>全部只读，按当前用户的商机可见范围过滤；时间字段统一转成毫秒时间戳，便于 H5 直接格式化。
 */
@Service
public class ChannelMobileQueryService {

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    /** 三期：项目级关系判定（跨单脱敏用） */
    @Resource
    private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;
    /** 四期：60 天以上静态缺漏拆分（与 PC 同源） */
    @Resource
    private com.company.sales.module.channel.service.reminder.ChannelStaleRiskSplitter staleSplitter;
    @Resource
    private ChannelAmountService amountService;
    @Resource
    private ChannelReminderService reminderService;

    /**
     * 十二期修复：侧栏角标计数。
     *
     * <p>前端（AppleShellSidebar）会请求 `/channel/mobile/nav-counts` 拿三个角标数字，
     * 但后端一直没有这个接口，导致每次进页面都报「请求地址不存在」。
     * 这里按现有口径统计：工作台 = 我的未完成待办；项目 = 我名下未关闭交付事项 + 临期里程碑；
     * 财务 = 待处理的财务指令 + 待我拍板的平账扣减（没有权限的项返回 0，不报错）。
     */
    public Map<String, Object> navCounts() {
        businessGuard.requirePermission("channel:task:query");
        Long actor = businessGuard.actor();
        Map<String, Object> counts = new LinkedHashMap<>();
        long dashboard = 0;
        long project = 0;
        long finance = 0;

        // 工作台：与首页「今天要做的」同一口径（去掉 60 天以上的静态缺漏）
        try {
            var split = staleSplitter.split(reminderService.risksForDashboard());
            dashboard = split.recent().stream()
                    .filter(risk -> risk.getOwnerUserId() == null || actor.equals(risk.getOwnerUserId()))
                    .count();
        } catch (RuntimeException error) {
            dashboard = 0;
        }

        // 项目：我名下未关闭的交付事项
        try {
            Integer items = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_delivery_item WHERE tenant_id=? AND deleted=0"
                            + " AND assignee_user_id=? AND status<>'closed'",
                    Integer.class, tenant(), actor);
            project = items == null ? 0 : items;
        } catch (RuntimeException error) {
            project = 0;
        }

        // 财务：待处理指令 + 待拍板扣减（各自没有权限时跳过）
        if (businessGuard.hasPermission("channel:finance:instruction:handle")) {
            try {
                Integer instructions = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM channel_finance_instruction WHERE tenant_id=? AND deleted=0 AND status='pending'",
                        Integer.class, tenant());
                finance += instructions == null ? 0 : instructions;
            } catch (RuntimeException ignored) {
                // 统计失败不影响其它角标
            }
        }
        if (businessGuard.hasPermission("channel:finance:secret")) {
            try {
                Integer deductions = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM channel_receivable_deduction WHERE tenant_id=? AND deleted=0"
                                + " AND status='pending_approval'",
                        Integer.class, tenant());
                finance += deductions == null ? 0 : deductions;
            } catch (RuntimeException ignored) {
                // 同上
            }
        }

        counts.put("dashboard", dashboard);
        counts.put("project", project);
        counts.put("finance", finance);
        return counts;
    }

    public Map<String, Object> home() {
        businessGuard.requirePermission("channel:task:query");
        Long actor = businessGuard.actor();
        Long tenant = tenant();
        String vis = businessGuard.visibility("op", false);
        Map<String, Object> home = new LinkedHashMap<>();
        // 待办：与桌面看板用同一份风险清单（ChannelReminderService.risksForDashboard），
        // 不再读已落库的 channel_task，否则手机（读落库待办）和桌面（读实时风险）条数会对不上。
        // 四期 §6.1：手机端首页与 PC 同源降噪——60 天以上的静态缺漏拆出去
        var riskSplit = staleSplitter.split(reminderService.risksForDashboard());
        List<ChannelRiskRespVO> risks = riskSplit.recent();
        // 四期：与 PC 同口径——只给总控 / 商务，纯财务不显示历史老账条
        boolean showStale = businessGuard.hasPermission("channel:finance:secret")
                || businessGuard.hasPermission("channel:finance:presales");
        home.put("staleRiskCount", showStale ? riskSplit.stale().size() : 0);
        Map<Long, String> names = opportunityNames(risks, tenant);
        List<Map<String, Object>> tasks = new ArrayList<>();
        long overdue = 0;
        LocalDateTime now = LocalDateTime.now();
        for (ChannelRiskRespVO risk : risks) {
            Map<String, Object> task = new LinkedHashMap<>();
            task.put("id", risk.getTargetId() != null ? risk.getTargetId()
                    : (risk.getOpportunityId() != null ? risk.getOpportunityId() : 0L));
            task.put("opportunityId", risk.getOpportunityId());
            task.put("opportunityName", risk.getOpportunityId() == null ? null : names.get(risk.getOpportunityId()));
            task.put("kind", risk.getKind());
            task.put("title", risk.getTitle());
            task.put("content", null);
            task.put("dueTime", risk.getDueTime() == null ? null : Timestamp.valueOf(risk.getDueTime()).getTime());
            task.put("status", "pending");
            // 手机端原地完成/顺延时要把指纹原样回传（后端用它定位该条风险）
            task.put("fingerprint", com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService.fingerprint(risk));
            // 四期（M-1）：渠道级待办（还款承诺 / 诉讼时效）没有商机，要靠渠道编号定位；
            // 原来这里写死 null，H5 端一提交就变成 opportunityId=null 且无渠道，接口报 400。
            task.put("channelPartyId", risk.getChannelPartyId());
            // 收款类待办带出本方合同号，手机端可直接「复制催办话术」
            task.put("contractId", risk.getContractId());
            task.put("amount", risk.getAmount());
            // 和 PC 待办同一口径：这单晾了几天、上次是怎么联系的，手机上也能一眼看到
            task.put("daysSinceProgress", risk.getDaysSinceProgress());
            task.put("lastTouchSummary", risk.getLastTouchSummary());
            tasks.add(task);
            if (risk.getDueTime() != null && risk.getDueTime().isBefore(now)) {
                overdue++;
            }
        }
        home.put("tasks", tasks);
        // 首页「逾期」卡片 = 过期待办数（与待办同一份数据，不再是另一个口径的金额）
        home.put("overdueCount", overdue);
        home.put("followUps", rows(jdbcTemplate.queryForList("SELECT op.id, op.name, op.stage, op.next_follow_up_time, op.next_action,"
                + " op.last_follow_up_time FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.owner_user_id=?"
                + " AND op.stage IN ('new','discovery','proposal','quotation','negotiation') AND op.next_follow_up_time IS NOT NULL"
                + " AND op.next_follow_up_time < ? AND " + vis + " ORDER BY op.next_follow_up_time LIMIT 30",
                tenant, actor, LocalDate.now().plusDays(1).atStartOfDay())));
        ChannelAmountSummaryVO amounts = amountService.summarize(null, actor);
        home.put("amounts", priceMasker.mask(amounts));
        // 八期手机端：经营总览卡片优先读可见汇总金额（避免老板自己名下无商机时误显 0 元）
        home.put("visibleAmounts", priceMasker.mask(amountService.summarize(null, null)));
        home.put("canViewPrivateLedger", priceMasker.secret() && businessGuard.hasPermission("channel:debt:query"));
        return home;
    }

    /** 风险里出现的商机名，一次查出来，避免逐条查 */
    private Map<Long, String> opportunityNames(List<ChannelRiskRespVO> risks, Long tenant) {
        List<Long> ids = risks.stream().map(ChannelRiskRespVO::getOpportunityId).filter(Objects::nonNull).distinct().toList();
        Map<Long, String> names = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return names;
        }
        String placeholders = String.join(",", ids.stream().map(id -> "?").toList());
        List<Object> args = new ArrayList<>(ids);
        args.add(tenant);
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id,name FROM channel_opportunity WHERE id IN (" + placeholders + ") AND tenant_id=? AND deleted=0",
                args.toArray())) {
            names.put(((Number) row.get("id")).longValue(), (String) row.get("name"));
        }
        return names;
    }

    /**
     * 八期 B-02：PC 左栏 6 大主入口的轻量实时计数（打开页面时拉一次，不轮询）。
     *
     * <p>只回「当前人在这几个入口到底压着多少活」：工作台 = 本人待办风险条数；
     * 项目 = 本人可见的在跟商机数；财务 = 财务指令处理权限才给待处理条数，
     * 没权限直接 0（不拿别人的活当自己的数字，也不泄露私账）。
     * 任一入口都为 0 时前端自动不显示角标 —— 减法原则。
     */
    public Map<String, Object> navCounts() {
        businessGuard.requirePermission("channel:task:query");
        Long actor = businessGuard.actor();
        Long tenant = tenant();
        Map<String, Object> counts = new LinkedHashMap<>();

        long todo = 0;
        try {
            todo = reminderService.risksForDashboard().size();
        } catch (RuntimeException ignored) {
            // 风险汇总偶发失败不影响侧栏数字，降级为不显示
        }
        counts.put("dashboard", todo);

        long projects = 0;
        try {
            Integer p = jdbcTemplate.queryForObject(
                    "SELECT COUNT(1) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                            + " AND op.stage NOT IN ('won','lost') AND " + businessGuard.visibility("op", false),
                    Integer.class, tenant);
            projects = p == null ? 0 : p;
        } catch (RuntimeException ignored) {
            // 同上看不到就不显示
        }
        counts.put("project", projects);

        long finance = 0;
        boolean canHandleInstruction = businessGuard.hasPermission("channel:finance:instruction:handle");
        if (canHandleInstruction) {
            try {
                // 与「待我拍板」池同一个口径：只看 status='pending'，已办结/驳回的不算压活
                Integer f = jdbcTemplate.queryForObject(
                        "SELECT COUNT(1) FROM channel_finance_instruction fi WHERE fi.tenant_id=? AND fi.deleted=0"
                                + " AND fi.status='pending'",
                        Integer.class, tenant);
                finance = f == null ? 0 : f;
            } catch (RuntimeException ignored) {
                // 指令表不可用时不给假数字
            }
        }
        counts.put("finance", finance);
        counts.put("inbox", 0L);
        return counts;
    }

    public List<Map<String, Object>> opportunities(String keyword, Boolean mine, Integer limit) {
        businessGuard.requirePermission("channel:opportunity:query");
        StringBuilder sql = new StringBuilder("SELECT op.id, op.code, op.name, op.stage, op.owner_user_id, op.last_follow_up_time,"
                + " op.next_follow_up_time, op.next_action, op.customer_budget, op.update_time, party.name AS channel_name"
                + " FROM channel_opportunity op"
                + " LEFT JOIN channel_party party ON party.id=op.primary_channel_party_id AND party.tenant_id=op.tenant_id AND party.deleted=0"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND " + businessGuard.visibility("op", false));
        List<Object> args = new ArrayList<>();
        args.add(tenant());
        if (StrUtil.isNotBlank(keyword)) {
            sql.append(" AND (op.name LIKE ? OR op.code LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (Boolean.TRUE.equals(mine)) {
            sql.append(" AND op.owner_user_id=?");
            args.add(businessGuard.actor());
        }
        int size = limit == null ? 30 : Math.max(1, Math.min(limit, 100));
        sql.append(" ORDER BY op.stage IN ('won','lost'), op.update_time DESC LIMIT ").append(size);
        List<Map<String, Object>> result = rows(jdbcTemplate.queryForList(sql.toString(), args.toArray()));
        Long actor = businessGuard.actor();
        boolean hasPresales = businessGuard.hasPermission("channel:finance:presales");
        for (Map<String, Object> item : result) {
            Long oppId = item.get("id") instanceof Number num ? num.longValue() : null;
            boolean commercial = hasPresales && oppId != null
                    && accessContext.relation(oppId, actor) == com.company.sales.module.channel.service.permission
                    .ChannelAccessContext.Relation.COMMERCIAL;
            if (!commercial) {
                item.remove("channelName");
                item.remove("customerBudget");
                item.remove("nextAction");
                item.remove("nextFollowUpTime");
            }
        }
        return result;
    }

    public Map<String, Object> opportunity(Long id) {
        businessGuard.requirePermission("channel:opportunity:query");
        businessGuard.requireOpportunity(id, false);
        Long tenant = tenant();
        Map<String, Object> detail = new LinkedHashMap<>();
        var opportunityRow = row(jdbcTemplate.queryForMap("SELECT op.id, op.code, op.name, op.stage, op.owner_user_id, op.source,"
                + " op.customer_budget, op.awarded_amount, op.expected_sign_date, op.last_follow_up_time, op.next_follow_up_time,"
                + " op.next_action, op.lock_version, party.name AS channel_name, party.name AS raw_channel_name"
                + " FROM channel_opportunity op"
                + " LEFT JOIN channel_party party ON party.id=op.primary_channel_party_id AND party.tenant_id=op.tenant_id AND party.deleted=0"
                + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", id, tenant));
        // 渠道名原文只在服务端用（抹掉跟进正文与联系人里的渠道方名称），不下发
        Object rawChannelName = opportunityRow.remove("rawChannelName");
        // 三期：按「这一单」的关系脱敏——非商务关系不给渠道名与售前下一步
        var relation = accessContext.relation(id, businessGuard.actor());
        boolean commercial = relation == com.company.sales.module.channel.service.permission
                .ChannelAccessContext.Relation.COMMERCIAL && businessGuard.hasPermission("channel:finance:presales");
        if (!commercial) {
            opportunityRow.remove("channelName");
            opportunityRow.remove("nextAction");
            opportunityRow.remove("nextFollowUpTime");
            opportunityRow.remove("customerBudget");
            opportunityRow.remove("awardedAmount");
        }
        detail.put("opportunity", opportunityRow);
        // 前端据此控制「记跟进 / 通知财务」等按钮的显隐
        detail.put("canEditCommercial", commercial);
        detail.put("amounts", priceMasker.maskFor(amountService.opportunitySummary(id), id));
        detail.put("followUps", rows(jdbcTemplate.queryForList("SELECT id, occurred_time, method, content, next_action, author_user_id"
                + " FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=? AND deleted=0 ORDER BY occurred_time DESC LIMIT 10", id, tenant)));
        // 详情页的待办改用「实时风险清单」里属于这条商机的那些（与首页同源，带 fingerprint 才能原地完成/顺延）
        List<Map<String, Object>> detailTasks = new ArrayList<>();
        for (ChannelRiskRespVO risk : reminderService.risksForDashboard()) {
            if (!Objects.equals(risk.getOpportunityId(), id)
                    || !reminderService.canReadRiskKind(risk.getKind())) {
                continue;
            }
            Map<String, Object> task = new LinkedHashMap<>();
            task.put("id", risk.getTargetId() != null ? risk.getTargetId() : id);
            task.put("opportunityId", id);
            task.put("kind", risk.getKind());
            task.put("title", risk.getTitle());
            task.put("content", null);
            task.put("dueTime", risk.getDueTime() == null ? null : Timestamp.valueOf(risk.getDueTime()).getTime());
            task.put("status", "pending");
            task.put("lockVersion", null);
            task.put("fingerprint", com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService.fingerprint(risk));
            detailTasks.add(task);
        }
        // 商机详情里的待办也一样能一键催办：带出本方合同号，和首页待办同一口径。
        // 点「催办」调的是回款台账接口，没有台账权限的人不给按钮，免得点了报无权限。
        if (!detailTasks.isEmpty() && businessGuard.hasPermission("channel:receivable-plan:query")) {
            Long contractId = firstSignedOwnContractId(id, tenant);
            if (contractId != null) {
                for (Map<String, Object> task : detailTasks) {
                    String kind = String.valueOf(task.get("kind"));
                    if ("overdue_receivable".equals(kind) || "invoiced_not_received".equals(kind)) {
                        task.put("contractId", contractId);
                    }
                }
            }
        }
        detail.put("tasks", detailTasks);
        detail.put("pendingRequirementCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_requirement WHERE opportunity_id=?"
                + " AND tenant_id=? AND deleted=0 AND status='pending'", Long.class, id, tenant));
        // 三期：详情直接下发「本商机关联项目下所有未通过的里程碑」，供手机端传验收单下拉选择
        detail.put("milestones", jdbcTemplate.queryForList(
                "SELECT a.id, a.name, a.planned_date plannedDate, a.status, p.id projectId, p.name projectName"
                        + " FROM channel_acceptance a JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id"
                        + " WHERE p.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND a.deleted=0 AND a.status<>'passed'"
                        + " ORDER BY a.sort_no, a.id", id, tenant));
        detail.put("contacts", rows(jdbcTemplate.queryForList("SELECT contact.id, contact.name, party.name AS party_name, link.role"
                + " FROM channel_opportunity_party link JOIN channel_party party ON party.id=link.party_id AND party.tenant_id=link.tenant_id"
                + " AND party.deleted=0 JOIN channel_party_contact contact ON contact.party_id=party.id AND contact.tenant_id=party.tenant_id"
                + " AND contact.deleted=0 WHERE link.opportunity_id=? AND link.tenant_id=? AND link.deleted=0 ORDER BY contact.id LIMIT 30", id, tenant)));
        if (!businessGuard.hasPermission("channel:follow-up:query")) {
            detail.put("followUps", List.of());
        }
        if (!businessGuard.hasPermission("channel:party-contact:query")) {
            detail.put("contacts", List.of());
        }
        // 四期（P-7）：只读协作（商务兼实施看同事的单）只看交付，不该从跟进正文和联系人里把渠道名读回来。
        // 渠道名那一栏已经抹掉了，跟进正文里常写着「跟电信王经理对过价」、联系人那栏带着渠道方名称——
        // 不一起抹，等于留了一扇后门。客户联系方式能力（实施/PM）保留跟进的现场说法，只去掉渠道方名称。
        if (!commercial) {
            String channelName = rawChannelName == null ? null : String.valueOf(rawChannelName);
            if (channelName != null && !channelName.isBlank()) {
                Object followUps = detail.get("followUps");
                if (followUps instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> followUp) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> row = (Map<String, Object>) followUp;
                            row.computeIfPresent("content", (key, text) -> maskChannelName(String.valueOf(text), channelName));
                        }
                    }
                }
                Object contacts = detail.get("contacts");
                if (contacts instanceof List<?> list) {
                    for (Object item : list) {
                        if (item instanceof Map<?, ?> contact) {
                            @SuppressWarnings("unchecked")
                            Map<String, Object> row = (Map<String, Object>) contact;
                            row.computeIfPresent("partyName", (key, text) -> maskChannelName(String.valueOf(text), channelName));
                        }
                    }
                }
            }
            // 联系人里本来就带着渠道方名称（「电信 · 王经理」）：没写明客户选择权的账号，整块不给
            if (!businessGuard.hasPermission("channel:customer-contact:view")) {
                detail.put("contacts", List.of());
            }
        }
        return detail;
    }

    /** 把正文里的渠道方名称换成「渠道方」，其余原样保留（不删句、不改意思） */
    static String maskChannelName(String text, String channelName) {
        if (text == null || channelName == null || channelName.isBlank() || text.isEmpty()) {
            return text;
        }
        return text.replace(channelName, "渠道方");
    }

    /** 列名转驼峰、时间转毫秒，方便前端直接使用 */
    private List<Map<String, Object>> rows(List<Map<String, Object>> rows) {
        return rows.stream().map(this::row).toList();
    }

    private Map<String, Object> row(Map<String, Object> source) {
        Map<String, Object> target = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            Object converted = value;
            if (value instanceof java.sql.Timestamp timestamp) {
                converted = timestamp.getTime();
            } else if (value instanceof java.time.LocalDateTime time) {
                converted = java.sql.Timestamp.valueOf(time).getTime();
            } else if (value instanceof java.sql.Date date) {
                converted = date.toLocalDate().toString();
            } else if (value instanceof LocalDate date) {
                converted = date.toString();
            }
            target.put(StrUtil.toCamelCase(key.toLowerCase()), converted);
        });
        priceMasker.maskOpportunityMap(target);
        return target;
    }

    /** 该商机最新一份已签本方合同；没有返回 null */
    private Long firstSignedOwnContractId(Long opportunityId, Long tenant) {
        return jdbcTemplate.query("SELECT id FROM channel_contract WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                        + " AND kind='own' AND status='signed' AND signed_date IS NOT NULL ORDER BY signed_date DESC, id DESC LIMIT 1",
                (rs, i) -> rs.getLong(1), opportunityId, tenant).stream().findFirst().orElse(null);
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
