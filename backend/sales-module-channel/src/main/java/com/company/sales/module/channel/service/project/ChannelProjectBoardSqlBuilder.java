package com.company.sales.module.channel.service.project;

import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * {@link ChannelProjectBoardService} 的看板行 SQL 片段拼装：单行投影与各派生表 LEFT JOIN。
 * 抽取出来仅为让主类瘦身；SQL 文本与关联口径完全不变。
 */
public final class ChannelProjectBoardSqlBuilder {

    private ChannelProjectBoardSqlBuilder() {
    }

    /**
     * 单行关联字段的 SQL 片段（供按 id 列表取一页时用，out 别名指 channel_opportunity）。
     * 注意：派生聚合子查询。聚合类字段都走「先按 opportunity_id 分组合计、再 LEFT JOIN」的派生表，
     * 避免 ONLY_FULL_GROUP_BY 下与外层列混用报错；不再为每行重复拼 lastProjectId（R5-08）。
     */
    public static String rowProjections() {
        return "op.id, op.lock_version, op.code, op.name, op.stage, op.owner_user_id, op.primary_channel_party_id,"
                + " op.next_action, op.next_follow_up_time, op.last_follow_up_time, op.customer_budget, op.expected_contract_amount,"
                + " chn.name AS channel_name, cus.name AS customer_name,"
                + " " + COST_PRICE + " AS cost_price, " + AGREED_PRICE + " AS agreed_price,"
                + " ct.signed_cnt AS signed_contract_count, ct.pending_cnt AS pending_contract_count,"
                + " ct.contract_amt AS contract_amount, ct.received_amt AS received_amount,"
                + " ct.upstream_amt AS upstream_amount,"
                // P1-5：无记录时派生表聚合为 NULL，外层 COALESCE 回 0；与「已签/未签合同的 NULL 与 0 语义」保持一致
                + " COALESCE(inv.invoiced_amt,0) AS invoiced_amount, COALESCE(ded.deducted_amt,0) AS deducted_amount,"
                + " COALESCE(rp.planned_amt,0) AS planned_amount, COALESCE(rp.unreceived_plan,0) AS unreceived_plan,"
                + " COALESCE(rp.overdue_amt,0) AS overdue_amount,"
                + " prj.project_status, prj.dev_status_text, prj.need_dev, prj.project_owner_user_id, prj.project_count,"
                + " COALESCE(ms.in_progress_name, ms.not_started_name) AS current_milestone,"
                + " ms.overdue_days AS milestone_overdue_days, ms.overdue_cnt AS overdue_milestone_count";
    }

    /**
     * 把 {@code Collection<Long>} 转成可内联的逗号 id 串；空集合返回空串。
     *
     * <p>入口只收 {@code Long}，编译期就排除了「调用方把任意文本拼进 SQL」的可能。
     */
    private static String idList(java.util.Collection<Long> opportunityIds) {
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            return "";
        }
        return opportunityIds.stream().filter(java.util.Objects::nonNull).map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
    }

    /**
     * id 下推谓词。
     *
     * <p>{@code idList} 由 {@link #idList(java.util.Collection)} 从 {@code Collection<Long>} 构造，
     * 类型安全、不含用户输入，因此可内联；内联后主查询只剩租户 1 个占位符，
     * 避免 8 处派生表各自绑参时的参数错位风险。
     * 空串（无 id）时返回空谓词，杜绝 {@code IN ()} 语法错误。
     */
    private static String idFilter(String column, String idList) {
        return idList == null || idList.isBlank() ? "" : " AND " + column + " IN (" + idList + ")";
    }

    /** 派生表：合同聚合（本方已签/待签、本方额、已收、上游额） */
    static String joinContract(String idList) {
        return " LEFT JOIN (SELECT c.opportunity_id AS oid, c.tenant_id AS tid,"
                + " SUM(c.kind='own' AND " + SIGNED + ") AS signed_cnt,"
                + " SUM(c.kind='own' AND c.status IN ('draft','pending_sign')) AS pending_cnt,"
                + " SUM(CASE WHEN c.kind='own' AND " + SIGNED + " THEN " + EFFECTIVE_AMOUNT + " END) AS contract_amt,"
                // P2-3：与 HEAD 逐行子查询同口径——没有已签本方合同时聚合为 NULL（不是 0），
                // 让「未签单 / 纯上游单」在前端显示为空而不是假的 0 元已收。
                + " SUM(CASE WHEN c.kind='own' AND " + SIGNED + " THEN " + CONTRACT_RECEIVED + " END) AS received_amt,"
                + " SUM(CASE WHEN c.kind='upstream' AND " + SIGNED + " THEN " + EFFECTIVE_AMOUNT + " END) AS upstream_amt"
                + " FROM channel_contract c WHERE c.deleted=0 AND " + ChannelTenantContext.tenantScope("c")
                + idFilter("c.opportunity_id", idList)
                + " GROUP BY c.opportunity_id, c.tenant_id) ct"
                + " ON ct.oid=op.id AND ct.tid=op.tenant_id";
    }

    /** 派生表：本方合同核销扣减合计 */
    static String joinDeducted(String idList) {
        return " LEFT JOIN (SELECT c.opportunity_id AS oid, c.tenant_id AS tid,"
                + " SUM(" + CONTRACT_DEDUCTED + ") AS deducted_amt FROM channel_contract c"
                + " WHERE c.deleted=0 AND " + ChannelTenantContext.tenantScope("c")
                + " AND c.kind='own' AND " + SIGNED + idFilter("c.opportunity_id", idList)
                + " GROUP BY c.opportunity_id, c.tenant_id) ded"
                + " ON ded.oid=op.id AND ded.tid=op.tenant_id";
    }

    /** 派生表：开票净额 */
    static String joinInvoice(String idList) {
        return " LEFT JOIN (SELECT i.opportunity_id AS oid, i.tenant_id AS tid,"
                + " COALESCE(SUM(IF(i.status='red_offset',-i.amount,i.amount)),0) AS invoiced_amt FROM channel_invoice i"
                + " WHERE i.deleted=0 AND " + ChannelTenantContext.tenantScope("i")
                + " AND i.status IN ('issued','red_offset')" + idFilter("i.opportunity_id", idList)
                + " GROUP BY i.opportunity_id, i.tenant_id) inv"
                + " ON inv.oid=op.id AND inv.tid=op.tenant_id";
    }

    /** 派生表：应收计划合计（计划额、未收、逾期） */
    static String joinPlan(String idList) {
        return " LEFT JOIN (SELECT c.opportunity_id AS oid, c.tenant_id AS tid,"
                + " COALESCE(SUM(p.amount),0) AS planned_amt,"
                + " COALESCE(SUM(p.amount - " + PLAN_SETTLED + "),0) AS unreceived_plan,"
                + " COALESCE(SUM(CASE WHEN p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE AND p.amount > " + PLAN_SETTLED
                + " THEN p.amount - " + PLAN_SETTLED + " ELSE 0 END),0) AS overdue_amt"
                + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                + " WHERE c.deleted=0 AND " + ChannelTenantContext.tenantScope("c")
                + " AND c.kind='own' AND " + SIGNED + " AND p.deleted=0 AND p.status='active'"
                + idFilter("c.opportunity_id", idList)
                + " GROUP BY c.opportunity_id, c.tenant_id) rp ON rp.oid=op.id AND rp.tid=op.tenant_id";
    }

    /** 派生表：按商机取最近一个交付项目（lastProjectId 只算一次）；随后的里程碑/项目聚合再 LEFT JOIN 它 */
    static String lastProjectDerived(String idList) {
        return " SELECT pr.opportunity_id AS oid, pr.tenant_id AS tid, MAX(pr.id) AS pid"
                + " FROM channel_project pr WHERE pr.deleted=0 AND " + ChannelTenantContext.tenantScope("pr")
                + idFilter("pr.opportunity_id", idList)
                + " GROUP BY pr.opportunity_id, pr.tenant_id";
    }

    /** 派生表：最近交付项目的元数据 + 每个商机的项目总数（分组合计，避免窗口函数在 join 后恒为 1）。 */
    static String joinProject(String idList) {
        return " LEFT JOIN (SELECT lp.oid AS oid, lp.tid AS tid, pr.status AS project_status,"
                + " pr.dev_status_text AS dev_status_text, pr.need_dev AS need_dev, pr.owner_user_id AS project_owner_user_id,"
                + " cnt.project_count AS project_count"
                + " FROM (" + lastProjectDerived(idList) + ") lp"
                + " JOIN channel_project pr ON pr.id=lp.pid"
                + " JOIN (SELECT pj.opportunity_id AS oid, pj.tenant_id AS tid, COUNT(*) AS project_count"
                + "   FROM channel_project pj WHERE pj.deleted=0 AND " + ChannelTenantContext.tenantScope("pj")
                + idFilter("pj.opportunity_id", idList)
                + "   GROUP BY pj.opportunity_id, pj.tenant_id) cnt"
                + "   ON cnt.oid=lp.oid AND cnt.tid=lp.tid) prj ON prj.oid=op.id AND prj.tid=op.tenant_id";
    }

    /** 派生表：里程碑（当前里程碑名称/超期天数、超期里程碑数量），以最近项目为基准 */
    static String joinMilestone(String idList) {
        return " LEFT JOIN (SELECT lp.oid AS oid, lp.tid AS tid,"
                + " (SELECT a.name FROM channel_acceptance a WHERE a.project_id=lp.pid AND a.tenant_id=lp.tid AND a.deleted=0"
                + "  AND a.status='in_progress' ORDER BY a.sort_no,a.id LIMIT 1) AS in_progress_name,"
                + " (SELECT a.name FROM channel_acceptance a WHERE a.project_id=lp.pid AND a.tenant_id=lp.tid AND a.deleted=0"
                + "  AND a.status='not_started' ORDER BY a.sort_no,a.id LIMIT 1) AS not_started_name,"
                + " (SELECT CASE WHEN a.planned_date IS NOT NULL AND a.planned_date < CURRENT_DATE THEN DATEDIFF(CURRENT_DATE, a.planned_date)"
                + "  ELSE NULL END FROM channel_acceptance a WHERE a.project_id=lp.pid AND a.tenant_id=lp.tid AND a.deleted=0"
                + "  AND a.status IN ('not_started','in_progress') ORDER BY (a.status='in_progress') DESC, a.sort_no, a.id LIMIT 1) AS overdue_days,"
                + " (SELECT COUNT(*) FROM channel_acceptance a WHERE a.project_id=lp.pid AND a.tenant_id=lp.tid AND a.deleted=0"
                + "  AND a.status IN ('not_started','in_progress') AND a.planned_date IS NOT NULL AND a.planned_date < CURRENT_DATE) AS overdue_cnt"
                + " FROM (" + lastProjectDerived(idList) + ") lp) ms ON ms.oid=op.id AND ms.tid=op.tenant_id";
    }

    /** 派生表：主渠道名 / 最终客户名 */
    static String joinNames(String idList) {
        return " LEFT JOIN channel_party chn ON chn.id=op.primary_channel_party_id AND chn.tenant_id=op.tenant_id"
                + " AND chn.deleted=0"
                + " LEFT JOIN (SELECT opp.opportunity_id AS oid, opp.tenant_id AS tid, MIN(opp.id) AS first_id"
                + "  FROM channel_opportunity_party opp WHERE opp.deleted=0 AND opp.role='end_customer'"
                + "  AND " + ChannelTenantContext.tenantScope("opp")
                + idFilter("opp.opportunity_id", idList)
                + "  GROUP BY opp.opportunity_id, opp.tenant_id) cus0 ON cus0.oid=op.id AND cus0.tid=op.tenant_id"
                + " LEFT JOIN channel_opportunity_party opp ON opp.id=cus0.first_id"
                + " LEFT JOIN channel_party cus ON cus.id=opp.party_id AND cus.tenant_id=opp.tenant_id";
    }

    /** full join：所有看板行需要的关联都用这一组 LEFT JOIN 挂上（无 id 下推，等价对照用）。 */
    public static String boardJoins() {
        return joinContract(null) + joinDeducted(null) + joinInvoice(null) + joinPlan(null) + joinProject(null)
                + joinMilestone(null) + " " + joinNames(null);
    }

    /**
     * full join（id 下推版）：把所有派生表都限制在本页 id 集合内，避免每次为整表做全量聚合。
     *
     * <p>入参是 {@code Collection<Long>} 而不是拼好的字符串：id 只可能来自
     * {@code SELECT op.id} 的 {@code List<Long>}，在方法内部再转成逗号串，杜绝调用方把任意文本拼进 SQL。
     * 空集合时退化为 {@link #boardJoins()} 的全量口径。
     */
    public static String boardJoins(java.util.Collection<Long> opportunityIds) {
        String idList = idList(opportunityIds);
        return joinContract(idList) + joinDeducted(idList) + joinInvoice(idList) + joinPlan(idList)
                + joinProject(idList) + joinMilestone(idList) + " " + joinNames(idList);
    }
}
