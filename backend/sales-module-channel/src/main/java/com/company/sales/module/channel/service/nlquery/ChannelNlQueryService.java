package com.company.sales.module.channel.service.nlquery;

import com.company.sales.module.channel.controller.admin.nlquery.vo.NlQueryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 一句话问数据：只读问答。
 *
 * <p>不解析自由 SQL，也不让大模型直接查库。问题只按关键词命中白名单里的固定意图，
 * 每个意图对应一段写死的 SQL，并把这段 SQL 一并返回，做到「口径透明、可核对」。
 * 目前支持：欠款、合同、回款、承诺。
 */
@Service
public class ChannelNlQueryService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public NlQueryRespVO ask(String question) {
        businessGuard.requirePermission("channel:nl-query:ask");
        NlQueryRespVO vo = new NlQueryRespVO();
        vo.setSupportedIntents(options());
        String intent = resolve(question);
        vo.setMatchedIntent(intent);
        if (intent == null) {
            vo.setAnswer("我只认识「欠款、合同、回款、承诺」这几类问题，请换一种说法，例如「现在欠款多少」。");
            return vo;
        }
        vo.setIntentLabel(label(intent));
        Long tenant = ChannelTenantContext.tenantId();
        switch (intent) {
            case "debt" -> answerDebt(vo, tenant);
            case "contract" -> answerContract(vo, tenant);
            case "receipt" -> answerReceipt(vo, tenant);
            case "promise" -> answerPromise(vo, tenant);
            default -> vo.setAnswer("暂不支持该问题。");
        }
        return vo;
    }

    private void answerDebt(NlQueryRespVO vo, Long tenant) {
        String sql = "SELECT COALESCE(p.name,'未指定渠道') AS 渠道,"
                + " SUM(t.cost_gap) AS 开发成本差额, SUM(t.collection_gap) AS 实际收款差额,"
                + " COALESCE((SELECT SUM(r.amount) FROM channel_debt_repayment r WHERE r.tenant_id=t.tenant_id"
                + "   AND r.channel_party_id <=> t.channel_party_id AND r.deleted=0),0) AS 已还"
                + " FROM (SELECT op.tenant_id, op.primary_channel_party_id AS channel_party_id,"
                + "   GREATEST(COALESCE(op.cost_price,0)-COALESCE(op.agreed_price,0),0) AS cost_gap,"
                + "   GREATEST(COALESCE(op.agreed_price,0)-COALESCE((SELECT SUM(c.amount) FROM channel_contract c"
                + "     WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own'"
                + "     AND c.status IN ('signed','terminated')),0),0) AS collection_gap"
                + "   FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won' AND op.debt_exempt=0) t"
                + " LEFT JOIN channel_party p ON p.id=t.channel_party_id AND p.tenant_id=t.tenant_id"
                + " GROUP BY t.tenant_id, t.channel_party_id, p.name"
                + " ORDER BY SUM(t.cost_gap)+SUM(t.collection_gap) DESC";
        vo.setSql(sql);
        List<Map<String, Object>> rows = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, tenant)) {
            Map<String, Object> item = new LinkedHashMap<>(row);
            BigDecimal costGap = decimal(row.get("开发成本差额"));
            BigDecimal collectionGap = decimal(row.get("实际收款差额"));
            BigDecimal repaid = decimal(row.get("已还"));
            BigDecimal outstanding = costGap.add(collectionGap).subtract(repaid);
            item.put("尚欠", outstanding);
            rows.add(item);
            total = total.add(outstanding);
        }
        vo.setRows(rows);
        vo.setAnswer("按开发成本差额 + 实际收款差额 − 已还 的口径，当前尚欠合计 " + money(total) + " 元，按渠道明细见下表。");
    }

    private void answerContract(NlQueryRespVO vo, Long tenant) {
        String sql = "SELECT CASE c.kind WHEN 'own' THEN '本方合同' ELSE '上游客户/渠道合同' END AS 合同类型,"
                + " c.status AS 状态, COUNT(*) AS 数量, COALESCE(SUM(c.amount),0) AS 金额"
                + " FROM channel_contract c WHERE c.tenant_id=? AND c.deleted=0 GROUP BY c.kind, c.status ORDER BY 金额 DESC";
        vo.setSql(sql);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, tenant);
        vo.setRows(rows);
        long count = 0;
        BigDecimal amount = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            count += ((Number) row.get("数量")).longValue();
            amount = amount.add(decimal(row.get("金额")));
        }
        vo.setAnswer("系统内共有 " + count + " 份合同，金额合计 " + money(amount) + " 元，按类型与状态分布见下表。");
    }

    private void answerReceipt(NlQueryRespVO vo, Long tenant) {
        String sql = "SELECT DATE_FORMAT(r.received_time,'%Y-%m') AS 月份, COUNT(*) AS 笔数, COALESCE(SUM(r.amount),0) AS 金额"
                + " FROM channel_receipt r WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                + " GROUP BY DATE_FORMAT(r.received_time,'%Y-%m') ORDER BY 月份 DESC LIMIT 24";
        vo.setSql(sql);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, tenant);
        vo.setRows(rows);
        BigDecimal amount = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            amount = amount.add(decimal(row.get("金额")));
        }
        vo.setAnswer("已确认到账按月份汇总，最近 24 个月的金额合计 " + money(amount) + " 元，明细见下表。");
    }

    private void answerPromise(NlQueryRespVO vo, Long tenant) {
        String sql = "SELECT COALESCE(p.name,'未指定渠道') AS 渠道, pr.contact_name AS 承诺人, pr.amount AS 承诺金额,"
                + " pr.fulfilled_amount AS 已兑现, pr.amount-pr.fulfilled_amount AS 未兑现, pr.promised_date AS 承诺日期, pr.status AS 状态"
                + " FROM channel_debt_promise pr LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial') ORDER BY pr.promised_date";
        vo.setSql(sql);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, tenant);
        vo.setRows(rows);
        BigDecimal outstanding = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            outstanding = outstanding.add(decimal(row.get("未兑现")));
        }
        vo.setAnswer("当前有 " + rows.size() + " 条未兑现的还款承诺，未兑现金额合计 " + money(outstanding) + " 元，明细见下表。");
    }

    private String resolve(String question) {
        String text = question == null ? "" : question;
        if (containsAny(text, "欠款", "还欠", "欠", "应收差额")) {
            return "debt";
        }
        if (containsAny(text, "合同", "签约")) {
            return "contract";
        }
        if (containsAny(text, "回款", "收款", "到账", "已收")) {
            return "receipt";
        }
        if (containsAny(text, "承诺", "答应", "兑现")) {
            return "promise";
        }
        return null;
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String label(String intent) {
        return switch (intent) {
            case "debt" -> "欠款";
            case "contract" -> "合同";
            case "receipt" -> "回款";
            case "promise" -> "承诺";
            default -> intent;
        };
    }

    private static List<NlQueryRespVO.IntentOption> options() {
        List<NlQueryRespVO.IntentOption> options = new ArrayList<>();
        options.add(option("debt", "欠款", "现在欠款多少"));
        options.add(option("contract", "合同", "一共签了多少合同"));
        options.add(option("receipt", "回款", "最近回款情况"));
        options.add(option("promise", "承诺", "还有哪些承诺没兑现"));
        return options;
    }

    private static NlQueryRespVO.IntentOption option(String key, String label, String example) {
        NlQueryRespVO.IntentOption option = new NlQueryRespVO.IntentOption();
        option.setKey(key);
        option.setLabel(label);
        option.setExample(example);
        return option;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private static String money(BigDecimal value) {
        return value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }
}
