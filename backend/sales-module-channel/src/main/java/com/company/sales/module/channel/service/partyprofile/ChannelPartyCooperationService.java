package com.company.sales.module.channel.service.partyprofile;

import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyCooperationBodyVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;


/**
 * 渠道「历史合作体质」：选渠道 / 看项目时那一秒要的几条客观事实。
 *
 * <p>与 {@link ChannelPartyProfileService} 的区别：那边是每晚快照的完整画像（要欠款权限），
 * 这边是带货的轻查询——商务在新建商机选渠道时也能拿到，只算三件事，不快照。
 *
 * <p>边界：欠款额只在 {@code channel:debt:query} 下由服务端计算并返回，没权限的账号拿到的字段就是 null。
 */
@Service
public class ChannelPartyCooperationService {

    /** 少于这许多样本就不说「平均」——3 单算出来的平均天数只会误导人 */
    private static final int MIN_SAMPLE = 2;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public PartyCooperationBodyVO body(Long channelPartyId) {
        businessGuard.requirePermission("channel:party:query");
        PartyCooperationBodyVO vo = new PartyCooperationBodyVO();
        vo.setChannelPartyId(channelPartyId);
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> parties = jdbcTemplate.queryForList(
                "SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0", channelPartyId, tenant);
        vo.setChannelName(parties.isEmpty() ? null : (String) parties.getFirst().get("name"));

        // 合作过几单：这个渠道下有已签本方合同的商机数（按商机去重）
        Integer deals = jdbcTemplate.queryForObject(
                "SELECT COUNT(DISTINCT op.id) FROM channel_opportunity op JOIN channel_contract c"
                        + " ON c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own'"
                        + " AND c.status IN ('signed','terminated')"
                        + " WHERE op.tenant_id=? AND op.deleted=0 AND op.primary_channel_party_id=?",
                Integer.class, tenant, channelPartyId);
        vo.setDealCount(deals == null ? 0 : deals);

        // 赢单后平均几天补签：上游合同签署日 → 本方合同签署日（同日签的算 0 天）
        Map<String, Object> sign = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS n, AVG(DATEDIFF(own.signed_date, up.signed_date)) AS avg_days FROM channel_contract own"
                        + " JOIN channel_opportunity op ON op.id=own.opportunity_id AND op.tenant_id=own.tenant_id AND op.deleted=0"
                        + " LEFT JOIN channel_contract up ON up.opportunity_id=op.id AND up.tenant_id=op.tenant_id"
                        + " AND up.deleted=0 AND up.kind='upstream' AND up.status IN ('signed','terminated')"
                        + " WHERE own.tenant_id=? AND own.deleted=0 AND own.kind='own' AND own.status IN ('signed','terminated')"
                        + " AND op.primary_channel_party_id=? AND up.signed_date IS NOT NULL", tenant, channelPartyId);
        long signCount = number(sign.get("n")).longValue();
        vo.setSignSampleCount((int) signCount);
        vo.setAvgSignDelayDays(signCount >= MIN_SAMPLE ? round1(sign.get("avg_days")) : null);

        // 开票后平均几天回款：每张有效发票从开票日到「最后一笔有效核销」的间隔
        // R2-10：无开票日的导入发票（原表未记录）不参与「开票后回款快慢」统计，直接用开票日，不再拿创建日兜底
        String invoiceDate = "i.issued_date";
        Map<String, Object> collect = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS n, AVG(DATEDIFF(a.last_time, " + invoiceDate + ")) AS avg_days FROM ("
                        + "  SELECT receipt_id, MAX(allocated_time) AS last_time FROM channel_receipt_allocation"
                        + "  WHERE tenant_id=? AND deleted=0 AND status='active' GROUP BY receipt_id"
                        + ") a JOIN channel_receipt r ON r.id=a.receipt_id AND r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                        + " JOIN channel_opportunity op2 ON op2.id=r.opportunity_id AND op2.tenant_id=r.tenant_id AND op2.deleted=0"
                        + " AND op2.primary_channel_party_id=?"
                        + " JOIN channel_invoice i ON i.opportunity_id=op2.id AND i.tenant_id=op2.tenant_id AND i.deleted=0"
                        + " AND i.status='issued' AND i.issued_date IS NOT NULL",
                tenant, tenant, channelPartyId);
        long collectCount = number(collect.get("n")).longValue();
        vo.setCollectSampleCount((int) collectCount);
        vo.setAvgCollectDays(collectCount >= MIN_SAMPLE ? round1(collect.get("avg_days")) : null);

        // 当前还欠：只有欠款权限才在服务端算，没权限字段就是 null
        if (businessGuard.hasPermission("channel:debt:query")) {
            List<BigDecimal> owed = jdbcTemplate.queryForList(
                    "SELECT COALESCE(SUM(GREATEST(0, p.amount - COALESCE((SELECT SUM(al.amount) FROM channel_receipt_allocation al"
                            + " JOIN channel_receipt re ON re.id=al.receipt_id AND re.tenant_id=al.tenant_id AND re.deleted=0 AND re.status='confirmed'"
                            + " WHERE al.receivable_plan_id=p.id AND al.tenant_id=p.tenant_id AND al.deleted=0 AND al.status='active'), 0)"
                            + " - COALESCE((SELECT SUM(d.amount) FROM channel_receivable_deduction d"
                            + "   WHERE d.receivable_plan_id=p.id AND d.tenant_id=p.tenant_id AND d.deleted=0 AND d.status='approved'), 0))), 0)"
                            + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                            + " AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                            + " JOIN channel_opportunity op3 ON op3.id=c.opportunity_id AND op3.tenant_id=c.tenant_id AND op3.deleted=0"
                            + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND op3.primary_channel_party_id=?",
                    BigDecimal.class, tenant, channelPartyId);
            if (!owed.isEmpty()) {
                vo.setCurrentDebt(owed.getFirst());
            }
        }
        return vo;
    }

    private static BigDecimal round1(Object value) {
        if (value == null) {
            return null;
        }
        BigDecimal decimal = value instanceof BigDecimal d ? d : new BigDecimal(String.valueOf(value));
        // 负数（先签本方后补上游）按 0 天记，不给「-3 天补签」这种没人看得懂的结论
        return decimal.max(BigDecimal.ZERO).setScale(1, RoundingMode.HALF_UP);
    }

    private static Number number(Object value) {
        return value == null ? 0 : (Number) value;
    }
}
