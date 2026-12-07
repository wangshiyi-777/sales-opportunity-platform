package com.company.sales.module.channel.service.project;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityInsightRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.controller.admin.project.vo.ProjectPeekRespVO;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 「项目」列表：一个商机就是一个项目，从线索一直到收完钱。
 *
 * <p>原来的商机、合同、交付项目、应收在这张表里合成一行，按阶段切成几个视图：
 * 在谈 / 已签待交付 / 交付中 / 待收款 / 已结清 / 丢单。
 * 金额口径统一走 {@link ChannelAmountSql}（本方合同 = 已签署有效金额；已收 = 有效核销）；
 * 「卡在哪」复用商机洞察（欠款 / 卡了几天 / 风险），没有欠款权限时自动降级为按阶段判断。
 *
 * <p>数据量是「几百个商机」级别，一次取回后在内存里分类、筛选、分页，避免为每种视图写一套 SQL。
 */
@Service
public class ChannelProjectBoardService {

    private static final List<String> ACTIVE_STAGES =
            List.of("new", "discovery", "proposal", "quotation", "negotiation");

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    /**
     * 四期（B-30）：看板一行一次 relation() 是 N+1。用线程内缓存把同一请求里
     * 同一个商机的计算摊掉（Tomcat 线程复用，所以每次 board() 结束时清空）。
     */
    private static final ThreadLocal<java.util.Map<String,
            com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation>> RELATIONS =
            ThreadLocal.withInitial(java.util.HashMap::new);
    /** 四期：本单关系判定（下发 relation / 许可位） */
    @Resource
    private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelOpportunityInsightService insightService;

    public ChannelProjectBoardRespVO board(ChannelProjectBoardReqVO request) {
        // 四期（B-30）：线程复用，进入时清一次，保证不串到上一次请求
        RELATIONS.remove();
        try {
            return doBoard(request);
        } finally {
            RELATIONS.remove();
        }
    }

    private ChannelProjectBoardRespVO doBoard(ChannelProjectBoardReqVO request) {
        businessGuard.requirePermission("channel:opportunity:query");
        List<ChannelProjectBoardRespVO.Row> rows = loadRows();
        enrichInsights(rows);
        rows.forEach(row -> {
            // 三期：按「这一单」的有效关系脱敏（一人多职防串单），比单纯看账号能力更严
            priceMasker.maskBoardRowFor(row, row.getOpportunityId());
            // 四期：下发单行许可位，前端据此精确控制按钮（不靠全局角色猜）
            fillPermissions(row);
            classify(row);
            if (!priceMasker.contract()) {
                row.setSignedContractCount(null);
                row.setPendingContractCount(null);
                row.getSegments().remove("collect");
            }
        });

        ChannelProjectBoardRespVO resp = new ChannelProjectBoardRespVO();
        resp.setCounts(counts(rows));

        List<ChannelProjectBoardRespVO.Row> filtered = rows.stream().filter(row -> match(row, request)).toList();
        resp.setTotal((long) filtered.size());
        resp.setRows(page(filtered, request));
        return resp;
    }

    // ---------------------------------------------------------------- 取数

    private List<ChannelProjectBoardRespVO.Row> loadRows() {
        String signedCount = "(SELECT COUNT(*) FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String pendingCount = "(SELECT COUNT(*) FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND c.status IN ('draft','pending_sign'))";
        String contractAmount = "(SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + " AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String upstreamAmount = "(SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + " AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='upstream' AND " + SIGNED + ")";
        String invoicedAmount = "(SELECT COALESCE(SUM(IF(i.status='red_offset',-i.amount,i.amount)),0) FROM channel_invoice i WHERE i.opportunity_id=op.id"
                + " AND i.tenant_id=op.tenant_id AND i.deleted=0 AND i.status IN ('issued','red_offset'))";
        String receivedAmount = "(SELECT SUM(" + CONTRACT_RECEIVED + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + " AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String planJoin = " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                + " WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                + " AND p.deleted=0 AND p.status='active'";
        String deductedAmount = "(SELECT COALESCE(SUM(" + CONTRACT_DEDUCTED + "),0) FROM channel_contract c WHERE c.opportunity_id=op.id"
                + " AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String plannedAmount = "(SELECT COALESCE(SUM(p.amount),0)" + planJoin + ")";
        String unreceivedPlan = "(SELECT COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0)" + planJoin + ")";
        String overdueAmount = "(SELECT COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0)" + planJoin + " AND " + PLAN_OVERDUE + ")";
        String lastProject = "(SELECT pr.%s FROM channel_project pr WHERE pr.opportunity_id=op.id AND pr.tenant_id=op.tenant_id"
                + " AND pr.deleted=0 ORDER BY pr.id DESC LIMIT 1)";
        String lastProjectId = "(SELECT pr.id FROM channel_project pr WHERE pr.opportunity_id=op.id AND pr.tenant_id=op.tenant_id"
                + " AND pr.deleted=0 ORDER BY pr.id DESC LIMIT 1)";
        // 当前里程碑：优先进行中的，没有就第一个未开始的
        String currentMilestone = "COALESCE("
                + "(SELECT a.name FROM channel_acceptance a WHERE a.project_id=" + lastProjectId
                + " AND a.tenant_id=op.tenant_id AND a.deleted=0 AND a.status='in_progress' ORDER BY a.sort_no,a.id LIMIT 1),"
                + "(SELECT a.name FROM channel_acceptance a WHERE a.project_id=" + lastProjectId
                + " AND a.tenant_id=op.tenant_id AND a.deleted=0 AND a.status='not_started' ORDER BY a.sort_no,a.id LIMIT 1))";
        // 当前里程碑超期天数：计划日期早于今天且未完成 = 今天 - 计划日期，否则为空
        String milestoneOverdueDays = "(SELECT CASE WHEN a.planned_date IS NOT NULL AND a.planned_date < CURRENT_DATE"
                + " THEN DATEDIFF(CURRENT_DATE, a.planned_date) ELSE NULL END FROM channel_acceptance a"
                + " WHERE a.project_id=" + lastProjectId + " AND a.tenant_id=op.tenant_id AND a.deleted=0"
                + " AND a.status IN ('not_started','in_progress')"
                + " ORDER BY (a.status='in_progress') DESC, a.sort_no, a.id LIMIT 1)";
        // 是否存在超期里程碑（筛选用）
        String overdueMilestoneCount = "(SELECT COUNT(*) FROM channel_acceptance a WHERE a.project_id=" + lastProjectId
                + " AND a.tenant_id=op.tenant_id AND a.deleted=0 AND a.status IN ('not_started','in_progress')"
                + " AND a.planned_date IS NOT NULL AND a.planned_date < CURRENT_DATE)";
        String customerName = "(SELECT p.name FROM channel_opportunity_party opp JOIN channel_party p"
                + " ON p.id=opp.party_id AND p.tenant_id=opp.tenant_id WHERE opp.opportunity_id=op.id AND opp.tenant_id=op.tenant_id"
                + " AND opp.deleted=0 AND opp.role='end_customer' ORDER BY opp.id LIMIT 1)";

        String sql = "SELECT op.id, op.lock_version, op.code, op.name, op.stage, op.owner_user_id, op.primary_channel_party_id,"
                + " op.next_action, op.next_follow_up_time, op.last_follow_up_time, op.customer_budget, op.expected_contract_amount,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " " + customerName + " AS customer_name,"
                + " " + COST_PRICE + " AS cost_price, " + AGREED_PRICE + " AS agreed_price,"
                + " " + signedCount + " AS signed_contract_count, " + pendingCount + " AS pending_contract_count,"
                + " " + contractAmount + " AS contract_amount, " + upstreamAmount + " AS upstream_amount,"
                + " " + invoicedAmount + " AS invoiced_amount, " + receivedAmount + " AS received_amount,"
                + " " + deductedAmount + " AS deducted_amount,"
                + " " + plannedAmount + " AS planned_amount, " + unreceivedPlan + " AS unreceived_plan, " + overdueAmount + " AS overdue_amount,"
                + " " + String.format(lastProject, "status") + " AS project_status,"
                + " " + String.format(lastProject, "dev_status_text") + " AS dev_status_text,"
                + " " + String.format(lastProject, "need_dev") + " AS need_dev,"
                + " " + currentMilestone + " AS current_milestone,"
                + " " + milestoneOverdueDays + " AS milestone_overdue_days,"
                + " " + overdueMilestoneCount + " AS overdue_milestone_count,"
                + " (SELECT COUNT(*) FROM channel_project pr WHERE pr.opportunity_id=op.id AND pr.tenant_id=op.tenant_id AND pr.deleted=0) AS project_count,"
                // 四期：交付项目负责人（不是商机销售负责人）。行内 canManageProject 要按它判，
                // 原来拿 op.owner_user_id 比对，真正的 PM 反而拿不到权限。
                + " " + String.format(lastProject, "owner_user_id") + " AS project_owner_user_id"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND " + businessGuard.visibility("op", false);

        Map<String, String> stageLabels = dictLabels("channel_opportunity_stage");
        Map<Long, String> owners = ownerNames();
        List<ChannelProjectBoardRespVO.Row> rows = new ArrayList<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            ChannelProjectBoardRespVO.Row row = new ChannelProjectBoardRespVO.Row();
            row.setOpportunityId(number(data.get("id")));
            // 行内推进阶段要带版本：用 0 会被乐观锁当脏读拒掉
            row.setLockVersion(integer(data.get("lock_version")));
            row.setCode((String) data.get("code"));
            row.setName((String) data.get("name"));
            row.setStage((String) data.get("stage"));
            row.setStageLabel(stageLabels.getOrDefault(row.getStage(), row.getStage()));
            row.setChannelPartyId(number(data.get("primary_channel_party_id")));
            row.setChannelName((String) data.get("channel_name"));
            row.setCustomerName((String) data.get("customer_name"));
            row.setOwnerName(owners.get(number(data.get("owner_user_id"))));
            row.setOwnerUserId(number(data.get("owner_user_id")));
            row.setProjectOwnerUserId(number(data.get("project_owner_user_id")));
            row.setNextAction((String) data.get("next_action"));
            row.setNextFollowUpTime(dateTime(data.get("next_follow_up_time")));
            row.setLastFollowUpTime(dateTime(data.get("last_follow_up_time")));
            row.setCustomerBudget(decimal(data.get("customer_budget")));
            row.setExpectedContractAmount(decimal(data.get("expected_contract_amount")));
            row.setCostPrice(decimal(data.get("cost_price")));
            row.setAgreedPrice(decimal(data.get("agreed_price")));
            row.setSignedContractCount(intValue(data.get("signed_contract_count")));
            row.setPendingContractCount(intValue(data.get("pending_contract_count")));
            row.setContractAmount(decimal(data.get("contract_amount")));
            row.setUpstreamAmount(decimal(data.get("upstream_amount")));
            row.setInvoicedAmount(decimal(data.get("invoiced_amount")));
            row.setReceivedAmount(decimal(data.get("received_amount")));
            row.setDeductedAmount(decimal(data.get("deducted_amount")));
            row.setOverdueAmount(decimal(data.get("overdue_amount")));
            BigDecimal planned = decimal(data.get("planned_amount"));
            if (row.getContractAmount() != null) {
                row.setUnplannedAmount(row.getContractAmount().subtract(planned == null ? BigDecimal.ZERO : planned));
            }
            row.setProjectStatus((String) data.get("project_status"));
            row.setDevStatusText((String) data.get("dev_status_text"));
            row.setNeedDev(bool(data.get("need_dev")));
            row.setProjectCount(intValue(data.get("project_count")));
            row.setCurrentMilestone((String) data.get("current_milestone"));
            row.setMilestoneOverdueDays(integer(data.get("milestone_overdue_days")));
            row.setOverdueMilestoneCount(intValue(data.get("overdue_milestone_count")));
            row.setMissing(missing(row));
            rows.add(row);
        }
        return rows;
    }

    /** 缺的价格 / 未签合同：迁移阶段最容易漏的地方，列表里单独筛 */
    private static String missing(ChannelProjectBoardRespVO.Row row) {
        List<String> items = new ArrayList<>();
        if (row.getCostPrice() == null) {
            items.add("成本价");
        }
        if (row.getAgreedPrice() == null) {
            items.add("约定价");
        }
        if (row.getContractAmount() == null || row.getContractAmount().signum() == 0) {
            items.add("本方合同未签");
        }
        return items.isEmpty() ? null : String.join("、", items);
    }

    /** 「卡在哪」：欠款 / 卡了几天 / 风险 / 研发停滞，没有欠款权限时留空 */
    private void enrichInsights(List<ChannelProjectBoardRespVO.Row> rows) {
        List<Long> ids = rows.stream().map(ChannelProjectBoardRespVO.Row::getOpportunityId).toList();
        Map<Long, OpportunityInsightRespVO> insights = new LinkedHashMap<>();
        try {
            for (OpportunityInsightRespVO item : insightService.insights(ids)) {
                insights.put(item.getOpportunityId(), item);
            }
        } catch (RuntimeException error) {
            return;
        }
        for (ChannelProjectBoardRespVO.Row row : rows) {
            OpportunityInsightRespVO item = insights.get(row.getOpportunityId());
            if (item == null) {
                continue;
            }
            row.setOwedAmount(item.getOwedAmount());
            row.setStuckDays(item.getStuckDays());
            row.setStuckType(item.getStuckType());
            row.setRiskLevel(item.getRiskLevel());
            row.setRiskReason(item.getRiskReason());
            row.setDevStaleDays(item.getDevStaleDays());
            row.setOpenBlockers(item.getOpenBlockers());
            row.setDevNeedRepo(item.getDevNeedRepo());
        }
    }

    // ---------------------------------------------------------------- 速览

    /**
     * 看板右侧速览：复用看板同一行（已按本单关系脱敏、已分类），再补最近跟进与未完成待办。
     *
     * <p>为什么复用 {@link #loadRows()} 而不是另写一套 SQL：金额口径（本方合同 = 已签有效额、
     * 已收 = 有效核销）只有一处，抽屉里看到的价格必须和列表那一格一模一样；
     * 关系判定同理，{@code DELIVERY_ONLY} 的人在抽屉里也看不到渠道名与价格。
     */
    public ProjectPeekRespVO peek(Long opportunityId) {
        if (opportunityId == null) {
            throw exception(INVALID_REFERENCE);
        }
        RELATIONS.remove();
        try {
            businessGuard.requirePermission("channel:opportunity:query");
            businessGuard.requireOpportunity(opportunityId, false);
            ChannelProjectBoardRespVO.Row row = loadRows().stream()
                    .filter(item -> opportunityId.equals(item.getOpportunityId()))
                    .findFirst()
                    .orElseThrow(() -> exception(BUSINESS_ACCESS_DENIED));
            priceMasker.maskBoardRowFor(row, opportunityId);
            fillPermissions(row);
            classify(row);

            ProjectPeekRespVO resp = new ProjectPeekRespVO();
            resp.setOpportunityId(row.getOpportunityId());
            resp.setName(row.getName());
            resp.setCode(row.getCode());
            resp.setStageLabel(row.getStageLabel());
            resp.setSegments(new LinkedHashMap<>(row.getSegments()));
            resp.setCurrentMilestone(row.getCurrentMilestone());
            resp.setMilestoneOverdueDays(row.getMilestoneOverdueDays());
            // 金额只用脱敏后的这一行：脱了就是 null，前端据此显示「不可见」而不是 0
            resp.setContractAmount(row.getContractAmount());
            resp.setInvoicedAmount(row.getInvoicedAmount());
            resp.setReceivedAmount(row.getReceivedAmount());
            resp.setOwedAmount(row.getOwedAmount());
            resp.setOverdueAmount(row.getOverdueAmount());
            loadMilestones(resp);
            boolean canSeeCommercial = (row.getCanWriteCommercial() != null && row.getCanWriteCommercial())
                    || row.getContractAmount() != null || row.getOwedAmount() != null;
            if (canSeeCommercial) {
                resp.setFollowUps(loadFollowUps(opportunityId));
            }
            resp.setTasks(loadTasks(opportunityId, row.getName()));
            return resp;
        } finally {
            RELATIONS.remove();
        }
    }

    /** 里程碑进度：只看最近一个交付项目的验收节点 */
    private void loadMilestones(ProjectPeekRespVO resp) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT a.status FROM channel_acceptance a WHERE a.tenant_id=? AND a.deleted=0 AND a.project_id=("
                        + "SELECT pr.id FROM channel_project pr WHERE pr.opportunity_id=? AND pr.tenant_id=? AND pr.deleted=0"
                        + " ORDER BY pr.id DESC LIMIT 1)",
                ChannelTenantContext.tenantId(), resp.getOpportunityId(), ChannelTenantContext.tenantId());
        resp.setMilestoneTotal(rows.size());
        resp.setMilestoneDone((int) rows.stream()
                .filter(item -> "passed".equals(item.get("status")) || "failed".equals(item.get("status")))
                .count());
    }

    /** 最近 3 条跟进：正文里若带渠道名，抽屉会再做一轮脱敏，这里先取原样 */
    private List<ProjectPeekRespVO.FollowUp> loadFollowUps(Long opportunityId) {
        Map<Long, String> owners = ownerNames();
        List<ProjectPeekRespVO.FollowUp> items = new ArrayList<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, author_user_id, occurred_time, method, content, next_action, next_follow_up_time"
                        + " FROM channel_follow_up WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                        + " ORDER BY occurred_time DESC, id DESC LIMIT 3",
                opportunityId, ChannelTenantContext.tenantId())) {
            ProjectPeekRespVO.FollowUp item = new ProjectPeekRespVO.FollowUp();
            item.setId(number(data.get("id")));
            item.setAuthorName(owners.get(number(data.get("author_user_id"))));
            item.setOccurredTime(dateTime(data.get("occurred_time")));
            item.setMethod((String) data.get("method"));
            // 跟进正文里常写着「跟电信王经理对过价」：非商务关系要连槽位里的渠道名一起抹掉
            String content = (String) data.get("content");
            if (!commercialRelation(opportunityId)) {
                content = maskChannelName(content, channelNameOf(opportunityId));
            }
            item.setContent(content);
            item.setNextAction((String) data.get("next_action"));
            item.setNextFollowUpTime(dateTime(data.get("next_follow_up_time")));
            items.add(item);
        }
        return items;
    }

    private boolean commercialRelation(Long opportunityId) {
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        return accessContext.relation(opportunityId, userId)
                == com.company.sales.module.channel.service.permission.ChannelAccessContext.Relation.COMMERCIAL;
    }

    /** 渠道名原文只在本服务内使用（抹跟进正文），不随速览下发 */
    private String channelNameOf(Long opportunityId) {
        List<String> names = jdbcTemplate.queryForList(
                "SELECT p.name FROM channel_opportunity op JOIN channel_party p ON p.id=op.primary_channel_party_id"
                        + " AND p.tenant_id=op.tenant_id AND p.deleted=0 WHERE op.id=? AND op.tenant_id=? AND op.deleted=0",
                String.class, opportunityId, ChannelTenantContext.tenantId());
        return names.isEmpty() ? null : names.get(0);
    }

    /** 把正文里的渠道方名称换成「渠道方」，其余原样保留（与手机端同一口径） */
    static String maskChannelName(String text, String channelName) {
        if (text == null || channelName == null || channelName.isBlank() || text.isEmpty()) {
            return text;
        }
        return text.replace(channelName, "渠道方");
    }

    /** 未完成待办：我管得到的交付事项 + 派给我的风险待办，按截止日排，最多 6 条 */
    private List<ProjectPeekRespVO.Task> loadTasks(Long opportunityId, String opportunityName) {
        Long tenant = ChannelTenantContext.tenantId();
        Map<Long, String> owners = ownerNames();
        List<ProjectPeekRespVO.Task> items = new ArrayList<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, title, status, due_date, assignee_user_id FROM channel_delivery_item"
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status <> 'closed'"
                        + " ORDER BY (due_date IS NULL), due_date, id LIMIT 4",
                opportunityId, tenant)) {
            ProjectPeekRespVO.Task task = new ProjectPeekRespVO.Task();
            task.setId(number(data.get("id")));
            task.setTitle((String) data.get("title"));
            task.setKind("delivery_item");
            task.setStatus((String) data.get("status"));
            task.setOwnerName(owners.get(number(data.get("assignee_user_id"))));
            TaskDates.apply(task, data.get("due_date"));
            items.add(task);
        }
        for (Map<String, Object> data : jdbcTemplate.queryForList(
                "SELECT id, title, status, due_time FROM channel_task WHERE opportunity_id=? AND tenant_id=?"
                        + " AND deleted=0 AND status IN ('pending','processing')"
                        + " ORDER BY (due_time IS NULL), due_time, id LIMIT 3",
                opportunityId, tenant)) {
            ProjectPeekRespVO.Task task = new ProjectPeekRespVO.Task();
            task.setId(number(data.get("id")));
            task.setTitle((String) data.get("title"));
            task.setKind("risk");
            task.setStatus((String) data.get("status"));
            TaskDates.apply(task, data.get("due_time"));
            items.add(task);
        }
        items.sort(java.util.Comparator.comparing(ProjectPeekRespVO.Task::getDueDate,
                java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())));
        return items.size() > 6 ? new ArrayList<>(items.subList(0, 6)) : items;
    }

    /** 把 date / datetime 统一成 LocalDateTime，并算出逾期天数（前端直接显示，不再各算各的） */
    private static final class TaskDates {
        private TaskDates() {
        }

        static void apply(ProjectPeekRespVO.Task task, Object value) {
            java.time.LocalDateTime due = null;
            if (value instanceof java.time.LocalDate date) {
                due = date.atStartOfDay();
            } else if (value instanceof java.sql.Date date) {
                due = date.toLocalDate().atStartOfDay();
            } else {
                due = dateTime(value);
            }
            task.setDueDate(due);
            if (due != null && due.toLocalDate().isBefore(java.time.LocalDate.now())) {
                task.setOverdueDays((int) java.time.temporal.ChronoUnit.DAYS.between(
                        due.toLocalDate(), java.time.LocalDate.now()));
            }
        }
    }

    // ---------------------------------------------------------------- 分类与阶段条

    /** 归属视图 + 阶段条四格状态 */
    /**
     * 四期：算本行的关系与许可位。
     *
     * @see com.company.sales.module.channel.service.permission.ChannelAccessContext
     */
    private void fillPermissions(ChannelProjectBoardRespVO.Row row) {
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        // 四期（B-30）：relation() 内部有 2~3 条 SQL，原来每行都调一次（N+1）。
        // 同一请求里同一商机只会算一次，这里用请求内缓存摊掉。
        var relation = RELATIONS.get().computeIfAbsent(
                (userId == null ? 0L : userId) + ":" + row.getOpportunityId(),
                key -> accessContext.relation(row.getOpportunityId(), userId));
        row.setRelation(relation.name());
        boolean commercial = relation == com.company.sales.module.channel.service.permission
                .ChannelAccessContext.Relation.COMMERCIAL;
        boolean secret = priceMasker.secret();
        row.setCanWriteCommercial(commercial && (secret || priceMasker.presales()));
        // 四期修复：能管交付看的是「交付项目负责人」(project_owner_user_id)，
        // 不是商机销售负责人 (owner_user_id)。原来比错了人，真正的 PM 反而没权限。
        // 还没立项时，允许有立项权的商机负责人发起立项。
        boolean projectOwner = userId != null && row.getProjectOwnerUserId() != null
                && userId.equals(row.getProjectOwnerUserId());
        boolean noProject = row.getProjectCount() == null || row.getProjectCount() == 0;
        boolean canStartProject = noProject && userId != null && row.getOwnerUserId() != null
                && userId.equals(row.getOwnerUserId())
                && businessGuard.hasPermission("channel:project:create");
        row.setCanManageProject(secret || projectOwner || canStartProject);
    }

    private void classify(ChannelProjectBoardRespVO.Row row) {
        boolean signed = intValue(row.getSignedContractCount()) > 0;
        BigDecimal contract = zero(row.getContractAmount());
        BigDecimal received = zero(row.getReceivedAmount());
        boolean settled = contract.signum() > 0 && received.add(zero(row.getDeductedAmount())).compareTo(contract) >= 0;
        String status = row.getProjectStatus();
        boolean stuck = isStuck(row);

        String tab;
        if ("lost".equals(row.getStage())) {
            tab = "lost";
        } else if (!signed) {
            // 四期 §4.1：未签本方合同再拆两类——
            //   talking：还在跑的活线索（活跃阶段、无项目、无待签合同草稿）
            //   pending_contract：上游已定 / 已建交付项目 / 已有待签合同草稿（历史未补签老单）
            boolean upstreamWon = "won".equals(row.getStage());
            boolean hasProject = intValue(row.getProjectCount()) > 0;
            boolean hasPendingContract = intValue(row.getPendingContractCount()) > 0;
            tab = (upstreamWon || hasProject || hasPendingContract) ? "pending_contract" : "talking";
        } else if (settled) {
            tab = "settled";
        } else if ("delivering".equals(status) || "accepting".equals(status)) {
            tab = "delivering";
        } else if ("accepted".equals(status) || "closed".equals(status) || received.signum() > 0) {
            tab = "collecting";
        } else {
            tab = "signed";
        }
        row.setTab(tab);

        Map<String, String> segments = new LinkedHashMap<>();
        segments.put("talk", signed || "won".equals(row.getStage()) ? "done" : ("lost".equals(row.getStage()) ? "todo" : "doing"));
        if (signed) {
            segments.put("sign", "done");
        } else if (intValue(row.getPendingContractCount()) > 0) {
            segments.put("sign", "doing");
        } else if ("won".equals(row.getStage())) {
            segments.put("sign", "stuck");
        } else {
            segments.put("sign", "todo");
        }
        segments.put("deliver", deliverSegment(status, stuck));
        if (settled) {
            segments.put("collect", "done");
        } else if (zero(row.getOverdueAmount()).signum() > 0) {
            segments.put("collect", "stuck");
        } else if (received.signum() > 0) {
            segments.put("collect", "doing");
        } else {
            segments.put("collect", "todo");
        }
        row.setSegments(segments);
    }

    private static String deliverSegment(String status, boolean stuck) {
        if (status == null) {
            return "todo";
        }
        return switch (status) {
            case "accepted", "closed" -> "done";
            case "delivering", "accepting" -> stuck ? "stuck" : "doing";
            case "planned" -> "doing";
            default -> "todo";
        };
    }

    private static boolean isStuck(ChannelProjectBoardRespVO.Row row) {
        if ("high".equals(row.getRiskLevel())) {
            return true;
        }
        if (row.getStuckDays() != null && row.getStuckDays() >= 30) {
            return true;
        }
        return row.getDevStaleDays() != null && row.getDevStaleDays() >= 14;
    }

    // ---------------------------------------------------------------- 筛选与分页

    private Map<String, Integer> counts(List<ChannelProjectBoardRespVO.Row> rows) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("all", 0);
        for (String tab : List.of("talking", "signed", "delivering", "collecting", "settled", "lost")) {
            counts.put(tab, 0);
        }
        counts.put("overdue", 0);
        // 作战预设的实时条数（与 match() 同一口径，否则胶囊上的数字和点开后的行数对不上）
        counts.put("stale", 0);
        counts.put("big", 0);
        for (ChannelProjectBoardRespVO.Row row : rows) {
            if (!"lost".equals(row.getTab())) {
                counts.merge("all", 1, Integer::sum);
            }
            counts.merge(row.getTab(), 1, Integer::sum);
            if (zero(row.getOverdueAmount()).signum() > 0) {
                counts.merge("overdue", 1, Integer::sum);
            }
            if (staleFollow(row)) {
                counts.merge("stale", 1, Integer::sum);
            }
            if (bigDeal(row)) {
                counts.merge("big", 1, Integer::sum);
            }
        }
        return counts;
    }

    private boolean match(ChannelProjectBoardRespVO.Row row, ChannelProjectBoardReqVO request) {
        String tab = StrUtil.blankToDefault(request.getTab(), "all");
        if (!"all".equals(tab) && !tab.equals(row.getTab())) {
            return false;
        }
        if (request.getChannelPartyId() != null && !request.getChannelPartyId().equals(row.getChannelPartyId())) {
            return false;
        }
        if ("follow-today".equals(request.getFlag())
                && (!priceMasker.presales() || !"talking".equals(row.getTab()) || row.getNextFollowUpTime() == null
                    || row.getNextFollowUpTime().toLocalDate().isAfter(java.time.LocalDate.now()))) {
            return false;
        }
        if ("stuck".equals(request.getFlag())) {
            if (!isStuck(row) && zero(row.getOverdueAmount()).signum() == 0) {
                return false;
            }
        }
        if ("missing-price".equals(request.getFlag()) && (!priceMasker.secret() || StrUtil.isBlank(row.getMissing()))) {
            return false;
        }
        if ("stale-follow".equals(request.getFlag()) && !staleFollow(row)) {
            return false;
        }
        if ("big-deal".equals(request.getFlag()) && !bigDeal(row)) {
            return false;
        }
        if (Boolean.TRUE.equals(request.getMine())) {
            Long me = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
            if (me == null || !me.equals(row.getOwnerUserId())) {
                return false;
            }
        }
        if (Boolean.TRUE.equals(request.getOverdueOnly()) && zero(row.getOverdueAmount()).signum() <= 0) {
            return false;
        }
        if (Boolean.TRUE.equals(request.getMilestoneOverdue()) && intValue(row.getOverdueMilestoneCount()) == 0) {
            return false;
        }
        String keyword = StrUtil.trim(request.getKeyword());
        if (StrUtil.isBlank(keyword)) {
            return true;
        }
        return contains(row.getName(), keyword) || contains(row.getCode(), keyword)
                || contains(row.getChannelName(), keyword) || contains(row.getCustomerName(), keyword);
    }

    /**
     * 超 14 天没跟进：没填过跟进日与赢单日时按建单日算。
     * 已结清与丢单不算——这两类本来就不用跟进。
     */
    private static boolean staleFollow(ChannelProjectBoardRespVO.Row row) {
        if ("settled".equals(row.getTab()) || "lost".equals(row.getTab())) {
            return false;
        }
        java.time.LocalDateTime last = row.getLastFollowUpTime();
        if (last == null) {
            return false;
        }
        return java.time.Duration.between(last, java.time.LocalDateTime.now()).toDays() >= 14;
    }

    /** 大额重点单：本方合同额 ≥ 50 万，或（未签时）预计额 ≥ 50 万；与看板金额口径一致 */
    private static boolean bigDeal(ChannelProjectBoardRespVO.Row row) {
        BigDecimal amount = row.getContractAmount() != null && row.getContractAmount().signum() > 0
                ? row.getContractAmount()
                : (row.getAgreedPrice() != null ? row.getAgreedPrice() : row.getExpectedContractAmount());
        return amount != null && amount.compareTo(new BigDecimal("500000")) >= 0;
    }

    private static boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    private static <T> List<T> page(List<T> rows, ChannelProjectBoardReqVO request) {
        int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
        int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 20 : request.getPageSize();
        int from = (pageNo - 1) * pageSize;
        if (from >= rows.size()) {
            return List.of();
        }
        return new ArrayList<>(rows.subList(from, Math.min(rows.size(), from + pageSize)));
    }

    // ---------------------------------------------------------------- 小工具

    private Map<String, String> dictLabels(String dictType) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT value, label FROM system_dict_data WHERE dict_type=? AND deleted=0", dictType)) {
            labels.put((String) row.get("value"), (String) row.get("label"));
        }
        return labels;
    }

    private Map<Long, String> ownerNames() {
        Map<Long, String> names = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, nickname FROM system_users WHERE deleted=0")) {
            names.put(number(row.get("id")), (String) row.get("nickname"));
        }
        return names;
    }

    private static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static Integer intValue(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static Integer integer(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static Boolean bool(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        return "1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value));
    }

    private static java.time.LocalDateTime dateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.time.LocalDateTime time) {
            return time;
        }
        return null;
    }
}
