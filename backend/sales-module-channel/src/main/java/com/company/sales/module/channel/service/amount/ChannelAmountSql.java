package com.company.sales.module.channel.service.amount;

/**
 * 渠道金额口径的 SQL 片段：看板、商机概览、移动端统一从这里取，避免各处各写一套。
 *
 * <p>口径约定：
 * <ul>
 *   <li>合同额 = 基础金额 + 已确认合同调整（有效金额），只统计已签署/已终止合同；</li>
 *   <li>本方合同 {@code kind='own'}，渠道/客户合同 {@code kind='upstream'}；</li>
 *   <li>应收 = 有效应收计划金额；已收 = 有效核销金额；未收 = 本方合同额 - 已收（不小于 0，含未排计划部分）；</li>
 *   <li>逾期 = 到期日早于今天、仍未核销完的计划余额；</li>
 *   <li>签署前合同金额可能未知（NULL），只计数，不当 0 合计。</li>
 * </ul>
 * 片段中的别名 {@code c} 指 channel_contract，{@code p} 指 channel_receivable_plan。
 */
public final class ChannelAmountSql {

    private ChannelAmountSql() {
    }

    /** 合同有效金额（基础金额 + 已确认调整），需配合别名 c */
    public static final String EFFECTIVE_AMOUNT = "(c.amount + COALESCE((SELECT SUM(adj.amount_delta) FROM channel_contract_adjustment adj"
            + " WHERE adj.contract_id=c.id AND adj.tenant_id=c.tenant_id AND adj.deleted=0 AND adj.status='confirmed'),0))";

    /** 已签署或已终止的合同才计入合同额 */
    public static final String SIGNED = "c.status IN ('signed','terminated')";

    /** 应收计划已核销金额，需配合别名 p */
    public static final String PLAN_ALLOCATED = "COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
            + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)";

    public static final String PLAN_DEDUCTED = "COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
            + " WHERE d.receivable_plan_id=p.id AND d.tenant_id=p.tenant_id AND d.deleted=0 AND d.status='approved'),0)";

    public static final String PLAN_SETTLED = "(" + PLAN_ALLOCATED + " + " + PLAN_DEDUCTED + ")";

    /** 应收计划净已开票金额，需配合别名 p。 */
    public static final String PLAN_INVOICED = "COALESCE((SELECT SUM(a.amount) FROM channel_invoice_allocation a"
            + " JOIN channel_invoice i ON i.id=a.invoice_id AND i.tenant_id=a.tenant_id AND i.deleted=0"
            + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'"
            + " AND i.status IN ('issued','red_offset')),0)";

    /** 合同净已开票金额，需配合别名 c。 */
    public static final String CONTRACT_INVOICED = "COALESCE((SELECT SUM(IF(i.status='red_offset',-i.amount,i.amount)) FROM channel_invoice i"
            + " WHERE i.contract_id=c.id AND i.tenant_id=c.tenant_id AND i.deleted=0 AND i.status IN ('issued','red_offset')),0)";

    public static final String CONTRACT_DEDUCTED = "COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
            + " WHERE d.contract_id=c.id AND d.tenant_id=c.tenant_id AND d.deleted=0 AND d.status='approved'),0)";

    /** 合同已收款（该合同各期应收计划的有效核销合计），需配合别名 c */
    public static final String CONTRACT_RECEIVED = "COALESCE((SELECT SUM(ra.amount) FROM channel_receipt_allocation ra"
            + " JOIN channel_receivable_plan rp ON rp.id=ra.receivable_plan_id AND rp.tenant_id=ra.tenant_id AND rp.deleted=0"
            + " WHERE rp.contract_id=c.id AND ra.tenant_id=c.tenant_id AND ra.deleted=0 AND ra.status='active'),0)";

    /** 成本价：商机填写的优先，未填取最新确认报价的我方成本，需配合别名 op */
    public static final String COST_PRICE = "COALESCE(op.cost_price, (SELECT q.our_cost_amount FROM channel_quote_version q"
            + " WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id AND q.deleted=0 AND q.status='confirmed'"
            + " ORDER BY q.version_no DESC LIMIT 1))";

    /** 约定价：商机填写的优先，未填取最新确认报价的给渠道结算价，需配合别名 op */
    public static final String AGREED_PRICE = "COALESCE(op.agreed_price, (SELECT q.channel_settlement_amount FROM channel_quote_version q"
            + " WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id AND q.deleted=0 AND q.status='confirmed'"
            + " ORDER BY q.version_no DESC LIMIT 1))";

    /** 逾期条件，需配合别名 p */
    public static final String PLAN_OVERDUE = "p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE AND p.amount > " + PLAN_SETTLED;
}
