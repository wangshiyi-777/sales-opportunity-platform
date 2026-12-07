package com.company.sales.module.channel.service.datacheck;

import com.company.sales.module.channel.controller.admin.datacheck.vo.DataCheckSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;

/**
 * 数据自检：统计系统内商机/合同/到账/承诺的数量，并标记价格缺失等需要补录的项目，
 * 用于推动把 Excel 里的口径迁到系统、让系统成为唯一数据来源。
 */
@Service
public class ChannelDataCheckService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public DataCheckSummaryRespVO summary() {
        businessGuard.requirePermission("channel:data-check:query");
        Long tenant = ChannelTenantContext.tenantId();
        DataCheckSummaryRespVO vo = new DataCheckSummaryRespVO();
        vo.setAsOfDate(LocalDate.now());
        vo.setOpportunityCount(count("channel_opportunity", tenant));
        vo.setContractCount(count("channel_contract", tenant));
        vo.setReceiptCount(count("channel_receipt", tenant));
        vo.setPromiseCount(count("channel_debt_promise", tenant));
        vo.setCollectionLogCount(count("channel_collection_log", tenant));

        // 计入欠款范围（已赢单或已签本方合同、未丢单）的项目，价格/合同是否齐全
        String scope = " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost'"
                + " AND (op.stage='won' OR EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')))";
        long missingCost = scalar("SELECT COUNT(*)" + scope + " AND op.cost_price IS NULL"
                + " AND NOT EXISTS (SELECT 1 FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + "   AND q.deleted=0 AND q.status='confirmed' AND q.our_cost_amount IS NOT NULL)", tenant);
        long missingAgreed = scalar("SELECT COUNT(*)" + scope + " AND op.agreed_price IS NULL"
                + " AND NOT EXISTS (SELECT 1 FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + "   AND q.deleted=0 AND q.status='confirmed' AND q.channel_settlement_amount IS NOT NULL)", tenant);
        long wonWithoutContract = scalar("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND op.stage='won' AND op.debt_exempt=0 AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated'))", tenant);
        long opportunityWithoutFollowUp = scalar("SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0"
                + " AND op.stage NOT IN ('won','lost') AND NOT EXISTS (SELECT 1 FROM channel_follow_up f WHERE f.opportunity_id=op.id"
                + "   AND f.tenant_id=op.tenant_id AND f.deleted=0)", tenant);

        // E-36：金额类卡片只在有欠款权限时算——没权限的人连「这几单值多少钱」都不该看到
        boolean showAmount = businessGuard.hasPermission("channel:debt:query");
        vo.getChecks().add(check("missingCost", "缺成本价的项目", missingCost, "补录成本价或确认报价的我方成本，欠款才算得准",
                showAmount ? amountOf(scope + " AND op.cost_price IS NULL"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                        + "   AND q.deleted=0 AND q.status='confirmed' AND q.our_cost_amount IS NOT NULL)", tenant) : null));
        vo.getChecks().add(check("missingAgreed", "缺约定价的项目", missingAgreed, "补录约定价或确认报价的给渠道结算价，欠款才算得准",
                showAmount ? amountOf(scope + " AND op.agreed_price IS NULL"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                        + "   AND q.deleted=0 AND q.status='confirmed' AND q.channel_settlement_amount IS NOT NULL)", tenant) : null));
        vo.getChecks().add(check("wonWithoutContract", "赢单但未签本方合同", wonWithoutContract, "补签合同或标记「不计欠款」，避免漏记"));
        vo.getChecks().add(check("noFollowUp", "跟进中但无跟进记录", opportunityWithoutFollowUp, "补一次跟进，数据留痕后才不必再维护 Excel"));
        return vo;
    }

    private DataCheckSummaryRespVO.CheckItem check(String key, String label, long count, String hint) {
        return check(key, label, count, hint, null);
    }

    private DataCheckSummaryRespVO.CheckItem check(String key, String label, long count, String hint, java.math.BigDecimal amount) {
        DataCheckSummaryRespVO.CheckItem item = new DataCheckSummaryRespVO.CheckItem();
        item.setKey(key);
        item.setLabel(label);
        item.setCount(count);
        item.setLevel(count == 0 ? "ok" : "warn");
        item.setHint(hint);
        item.setAmount(amount);
        return item;
    }

    /** 这批项目涉及的金额（成本价或约定价已有值才计入；没有就为 0） */
    private java.math.BigDecimal amountOf(String fromWhere, Long tenant) {
        String sum = fromWhere.contains("op.cost_price IS NULL")
                ? "SELECT COALESCE(SUM(op.agreed_price),0)" + fromWhere
                : "SELECT COALESCE(SUM(op.cost_price),0)" + fromWhere;
        java.math.BigDecimal value = jdbcTemplate.queryForObject(sum, java.math.BigDecimal.class, tenant);
        return value == null ? java.math.BigDecimal.ZERO : value;
    }

    private long count(String table, Long tenant) {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id=? AND deleted=0", Long.class, tenant);
        return value == null ? 0 : value;
    }

    private long scalar(String sql, Long tenant) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, tenant);
        return value == null ? 0 : value;
    }
}
