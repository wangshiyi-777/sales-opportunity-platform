package com.company.sales.module.channel.service.pipeline;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.common.ChannelRowUtils;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 业务链路查询：用固定口径回答「哪些项目卡在哪一步」。
 *
 * <p>供页面与对话助手共用：助手只负责选择查询类型和筛选条件，不生成 SQL，口径与数据权限都由这里保证。
 * 所有查询都按当前用户的商机可见范围过滤；金额为已签署有效金额（基础额 + 已确认调整）。
 */
@Service
public class ChannelPipelineQueryService {

    public static final String UNSIGNED_CONTRACT = "unsigned_contract";
    public static final String SIGNED_NOT_INVOICED = "signed_not_invoiced";
    public static final String INVOICED_NOT_RECEIVED = "invoiced_not_received";
    public static final String OVERDUE_RECEIVABLE = "overdue_receivable";
    public static final String STALE_OPPORTUNITY = "stale_opportunity";
    public static final String PENDING_SIGN = "pending_sign";
    public static final String UNPLANNED_RECEIVABLE = "unplanned_receivable";
    public static final String WON_NOT_SIGNED = "won_not_signed";
    public static final String SIGNED_NOT_RECEIVED = "signed_not_received";

    /** 合同/回款口径的查询类型（金额只涉及合同与回款，不涉及售前/底账） */
    private static final java.util.Set<String> CONTRACT_AMOUNT_TYPES = java.util.Set.of(
            SIGNED_NOT_INVOICED, INVOICED_NOT_RECEIVED, OVERDUE_RECEIVABLE, PENDING_SIGN,
            UNPLANNED_RECEIVABLE, SIGNED_NOT_RECEIVED);

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private PipelineMasker pipelineMasker;

    /** R6-04：limit 统一上限 500，既避免一次拉爆内存，也约束 AI 工具（默认 50）不把全量塞给模型。 */
    private static final int MAX_LIMIT = 500;

    public ChannelPipelineRespVO query(ChannelPipelineReqVO request) {
        businessGuard.requirePermission("channel:opportunity:query");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        String scope = scope(request, args);
        int limit = request.getLimit() == null ? 100 : Math.max(1, Math.min(request.getLimit(), MAX_LIMIT));
        ChannelPipelineRespVO resp = new ChannelPipelineRespVO();
        resp.setType(request.getType());
        String sql;
        String amountKey;
        Map<String, String> columns = new LinkedHashMap<>();
        switch (request.getType()) {
            case UNSIGNED_CONTRACT -> {
                resp.setTitle("尚未签署本方合同的商机");
                resp.setDefinition("阶段为报价、招标/谈判或已赢单，但还没有已签署（或已终止）的本方合同");
                resp.setAmountLabel("确认报价结算额");
                amountKey = "quoteAmount";
                columns.put("opportunityName", "商机");
                columns.put("stage", "阶段");
                columns.put("quoteAmount", "确认报价结算额");
                columns.put("pendingContractCount", "草稿/待签合同");
                columns.put("lastFollowUpTime", "最后跟进");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.stage, op.owner_user_id, op.last_follow_up_time,"
                        + " (SELECT q.channel_settlement_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                        + "   AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1) AS quote_amount,"
                        + " (SELECT COUNT(*) FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0"
                        + "   AND c.kind='own' AND c.status IN ('draft','pending_sign')) AS pending_contract_count"
                        + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage IN ('quotation','negotiation','won')"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                        + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")" + scope
                        + " ORDER BY op.stage='won' DESC, op.update_time DESC LIMIT " + limit;
            }
            case SIGNED_NOT_INVOICED -> {
                resp.setTitle("已签合同但未开完票");
                resp.setDefinition("本方合同已签署，有效合同额 > 已开具发票金额（待开票、作废不计）");
                resp.setAmountLabel("未开票金额");
                amountKey = "uninvoicedAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("contractAmount", "合同额");
                columns.put("invoicedAmount", "已开票");
                columns.put("uninvoicedAmount", "未开票");
                columns.put("dueUninvoicedCount", "已到期未开票期数");
                columns.put("signedDate", "签署日期");
                sql = "SELECT * FROM (SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id,"
                        + " c.name AS contract_name, c.signed_date, " + EFFECTIVE_AMOUNT + " AS contract_amount, " + CONTRACT_INVOICED + " AS invoiced_amount,"
                        + " " + EFFECTIVE_AMOUNT + " - " + CONTRACT_INVOICED + " AS uninvoiced_amount,"
                        + " (SELECT COUNT(*) FROM channel_receivable_plan p WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id AND p.deleted=0"
                        + "   AND p.status='active' AND p.due_date IS NOT NULL AND p.due_date<=CURRENT_DATE AND " + PLAN_INVOICED + " < p.amount) AS due_uninvoiced_count"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " WHERE op.tenant_id=? AND c.deleted=0 AND op.deleted=0 AND c.kind='own' AND " + SIGNED + channelScope(request, args) + scope
                        + ") t WHERE t.uninvoiced_amount > 0 ORDER BY t.due_uninvoiced_count DESC, t.uninvoiced_amount DESC LIMIT " + limit;
            }
            case INVOICED_NOT_RECEIVED -> {
                resp.setTitle("已开票但未收款");
                resp.setDefinition("按应收计划逐期计算：已开具发票金额 - 已核销到账金额 > 0，再按合同汇总");
                resp.setAmountLabel("开票未收金额");
                amountKey = "outstandingAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("invoicedAmount", "已开票");
                columns.put("receivedAmount", "已收款");
                columns.put("outstandingAmount", "开票未收");
                columns.put("firstIssuedDate", "最早开票日期");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id, c.name AS contract_name,"
                        + " SUM(x.invoiced) AS invoiced_amount, SUM(x.received) AS received_amount,"
                        + " SUM(GREATEST(x.invoiced - x.received, 0)) AS outstanding_amount, MIN(x.first_issued) AS first_issued_date"
                        + " FROM (SELECT p.id, p.contract_id, p.tenant_id, " + PLAN_INVOICED + " AS invoiced, " + PLAN_ALLOCATED + " AS received,"
                        + "   (SELECT MIN(i.issued_date) FROM channel_invoice i WHERE i.receivable_plan_id=p.id AND i.tenant_id=p.tenant_id"
                        + "    AND i.deleted=0 AND i.status='issued') AS first_issued"
                        + "   FROM channel_receivable_plan p WHERE p.deleted=0 AND p.status='active') x"
                        + " JOIN channel_contract c ON c.id=x.contract_id AND c.tenant_id=x.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE op.tenant_id=?" + channelScope(request, args) + scope
                        + " GROUP BY op.id, op.name, op.owner_user_id, c.id, c.name HAVING outstanding_amount > 0"
                        + " ORDER BY first_issued_date, outstanding_amount DESC LIMIT " + limit;
            }
            case OVERDUE_RECEIVABLE -> {
                resp.setTitle("逾期未收款");
                resp.setDefinition("应收计划到期日早于今天，且仍未核销完；只统计已签署的本方合同");
                resp.setAmountLabel("逾期金额");
                amountKey = "overdueAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("planName", "应收期次");
                columns.put("dueDate", "到期日");
                columns.put("overdueAmount", "逾期金额");
                columns.put("invoicedAmount", "该期已开票");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id, c.name AS contract_name,"
                        + " p.id AS plan_id, p.name AS plan_name, p.due_date, p.amount - " + PLAN_ALLOCATED + " AS overdue_amount, "
                        + PLAN_INVOICED + " AS invoiced_amount"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE op.tenant_id=? AND p.deleted=0 AND p.status='active' AND " + SIGNED + " AND " + PLAN_OVERDUE
                        + channelScope(request, args) + scope + " ORDER BY p.due_date LIMIT " + limit;
            }
            case STALE_OPPORTUNITY -> {
                int days = request.getDays() == null ? 14 : request.getDays();
                resp.setTitle("超过 " + days + " 天未跟进的商机");
                resp.setDefinition("活跃阶段（未赢单/丢单），最后跟进时间（没有跟进则按创建时间）早于 " + days + " 天前");
                resp.setAmountLabel("客户预算");
                amountKey = "customerBudget";
                columns.put("opportunityName", "商机");
                columns.put("stage", "阶段");
                columns.put("lastFollowUpTime", "最后跟进");
                columns.put("nextAction", "下一步");
                columns.put("customerBudget", "客户预算");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.stage, op.owner_user_id, op.last_follow_up_time,"
                        + " op.next_action, op.customer_budget FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                        + " AND op.stage IN ('new','discovery','proposal','quotation','negotiation')"
                        + " AND COALESCE(op.last_follow_up_time, op.create_time) < DATE_SUB(NOW(), INTERVAL " + days + " DAY)" + scope
                        + " ORDER BY COALESCE(op.last_follow_up_time, op.create_time) LIMIT " + limit;
            }
            case PENDING_SIGN -> {
                resp.setTitle("待签署的本方合同");
                resp.setDefinition("本方合同处于草稿或待签署状态");
                resp.setAmountLabel("合同金额（已填部分）");
                amountKey = "contractAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("status", "状态");
                columns.put("contractAmount", "金额");
                columns.put("signDueDate", "计划签署日");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id, c.name AS contract_name,"
                        + " c.status, c.amount AS contract_amount, c.sign_due_date FROM channel_contract c"
                        + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE op.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('draft','pending_sign')"
                        + channelScope(request, args) + scope + " ORDER BY c.sign_due_date IS NULL, c.sign_due_date LIMIT " + limit;
            }
            case UNPLANNED_RECEIVABLE -> {
                resp.setTitle("已签合同未排满应收计划");
                resp.setDefinition("本方合同有效合同额 > 有效应收计划合计");
                resp.setAmountLabel("未排计划金额");
                amountKey = "unplannedAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("contractAmount", "合同额");
                columns.put("plannedAmount", "已排计划");
                columns.put("unplannedAmount", "未排计划");
                String planned = "COALESCE((SELECT SUM(p.amount) FROM channel_receivable_plan p WHERE p.contract_id=c.id AND p.tenant_id=c.tenant_id"
                        + " AND p.deleted=0 AND p.status='active'),0)";
                sql = "SELECT * FROM (SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id,"
                        + " c.name AS contract_name, " + EFFECTIVE_AMOUNT + " AS contract_amount, " + planned + " AS planned_amount,"
                        + " " + EFFECTIVE_AMOUNT + " - " + planned + " AS unplanned_amount"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE op.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED + channelScope(request, args) + scope
                        + ") t WHERE t.unplanned_amount > 0 ORDER BY t.unplanned_amount DESC LIMIT " + limit;
            }
            case WON_NOT_SIGNED -> {
                resp.setTitle("电信已签（赢单）但还没跟我们签合同");
                resp.setDefinition("商机已赢单，但还没有已签署（或已终止）的本方合同；金额为约定价（未填取确认报价的给渠道结算价）");
                resp.setAmountLabel("约定价");
                amountKey = "agreedPrice";
                columns.put("opportunityName", "商机");
                columns.put("agreedPrice", "约定价");
                columns.put("pendingContractCount", "草稿/待签合同");
                columns.put("closedTime", "赢单时间");
                columns.put("nextAction", "下一步");
                sql = "SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, op.closed_time, op.next_action,"
                        + " " + AGREED_PRICE + " AS agreed_price,"
                        + " (SELECT COUNT(*) FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0"
                        + "   AND c.kind='own' AND c.status IN ('draft','pending_sign')) AS pending_contract_count"
                        + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won'"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                        + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")" + scope
                        + " ORDER BY op.closed_time IS NULL, op.closed_time LIMIT " + limit;
            }
            case SIGNED_NOT_RECEIVED -> {
                resp.setTitle("已签合同但还没收完款");
                resp.setDefinition("本方合同已签署，有效合同额 > 已核销到账金额");
                resp.setAmountLabel("未收金额");
                amountKey = "unreceivedAmount";
                columns.put("opportunityName", "商机");
                columns.put("contractName", "合同");
                columns.put("contractAmount", "合同额");
                columns.put("receivedAmount", "已收");
                columns.put("unreceivedAmount", "未收");
                columns.put("signedDate", "签署日期");
                sql = "SELECT * FROM (SELECT op.id AS opportunity_id, op.name AS opportunity_name, op.owner_user_id, c.id AS contract_id,"
                        + " c.name AS contract_name, c.signed_date, " + EFFECTIVE_AMOUNT + " AS contract_amount, " + CONTRACT_RECEIVED + " AS received_amount,"
                        + " " + EFFECTIVE_AMOUNT + " - " + CONTRACT_RECEIVED + " AS unreceived_amount"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " WHERE op.tenant_id=? AND c.deleted=0 AND op.deleted=0 AND c.kind='own' AND " + SIGNED + channelScope(request, args) + scope
                        + ") t WHERE t.unreceived_amount > 0 ORDER BY t.signed_date IS NULL, t.signed_date, t.unreceived_amount DESC LIMIT " + limit;
            }
            default -> throw exception(INVALID_CONFIGURATION);
        }
        List<Map<String, Object>> rows = ChannelRowUtils.rows(jdbcTemplate.queryForList(sql, args.toArray()));
        // F-02：按「这一单」的关系逐行脱敏——纯交付/零金额角色拿不到任何金额，
        // 财务只留合同与回款，商务按账号能力保留（无边账/售前权限则各自抹掉）。
        boolean contractIncluded = CONTRACT_AMOUNT_TYPES.contains(request.getType());
        Long userId = businessGuard.actorOrSystem();
        rows.forEach(row -> pipelineMasker.mask(row, userId, contractIncluded));
        resp.setRows(rows);
        resp.setColumns(columns);
        resp.setCount(rows.size());
        // 合计只累加脱敏后仍存在的金额：被抹掉的行贡献 0，避免用合计反推别人单子的金额
        resp.setTotalAmount(rows.stream().map(row -> row.get(amountKey)).filter(BigDecimal.class::isInstance)
                .map(BigDecimal.class::cast).reduce(BigDecimal.ZERO, BigDecimal::add));
        return resp;
    }

    /**
     * 公共筛选：数据可见范围、负责人、关键字。参数顺序与 SQL 中占位符一致（租户之后依次追加）。
     */
    private String scope(ChannelPipelineReqVO request, List<Object> args) {
        StringBuilder scope = new StringBuilder(" AND ").append(businessGuard.visibility("op", false));
        Long owner = Boolean.TRUE.equals(request.getMine()) ? businessGuard.actor() : request.getOwnerUserId();
        if (owner != null) {
            scope.append(" AND op.owner_user_id=").append(owner.longValue());
        }
        if (StrUtil.isNotBlank(request.getKeyword())) {
            scope.append(" AND op.name LIKE ?");
            args.add("%" + request.getKeyword().trim() + "%");
        }
        if (request.getChannelPartyId() != null && !List.of(SIGNED_NOT_INVOICED, INVOICED_NOT_RECEIVED, OVERDUE_RECEIVABLE,
                PENDING_SIGN, UNPLANNED_RECEIVABLE, SIGNED_NOT_RECEIVED).contains(request.getType())) {
            scope.append(" AND op.primary_channel_party_id=").append(request.getChannelPartyId().longValue());
        }
        return scope.toString();
    }

    /** 合同类查询的渠道筛选：合同结算渠道优先，未指定时看商机主渠道 */
    private String channelScope(ChannelPipelineReqVO request, List<Object> args) {
        if (request.getChannelPartyId() == null) {
            return "";
        }
        return " AND COALESCE(c.settlement_channel_party_id, op.primary_channel_party_id)=" + request.getChannelPartyId().longValue();
    }
}
