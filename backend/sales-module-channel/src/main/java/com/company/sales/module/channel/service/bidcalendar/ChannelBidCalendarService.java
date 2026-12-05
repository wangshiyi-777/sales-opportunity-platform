package com.company.sales.module.channel.service.bidcalendar;

import com.company.sales.module.channel.controller.admin.bidcalendar.vo.BidCalendarEventRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 招投标日历（第 48 条）：聚合既有业务表中的关键节点。
 *
 * <ul>
 *   <li>商机预计签约日 {@code channel_opportunity.expected_sign_date}</li>
 *   <li>应收计划到期日 {@code channel_receivable_plan.due_date}</li>
 *   <li>还款承诺到期日 {@code channel_debt_promise.promised_date}</li>
 *   <li>本方合同签署日 {@code channel_contract.signed_date}</li>
 * </ul>
 */
@Service
public class ChannelBidCalendarService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<BidCalendarEventRespVO> events(LocalDate from, LocalDate to) {
        businessGuard.requirePermission("channel:debt:query");
        if (from == null || to == null || from.isAfter(to)) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        String sql = "SELECT d.event_date, d.event_type, d.title, d.ref_id FROM ("
                + " SELECT op.expected_sign_date AS event_date, 'opportunity_sign' AS event_type, op.name AS title, op.id AS ref_id"
                + "   FROM channel_opportunity op"
                + "   WHERE op.tenant_id=? AND op.deleted=0 AND op.expected_sign_date IS NOT NULL"
                // 原生 SQL 必须自己带可见性：以前只按租户，别人负责的商机签约日期也会出现在我的日历里
                + "     AND " + businessGuard.visibility("op", false)
                + " UNION ALL"
                + " SELECT plan.due_date, 'receivable_due', plan.name, plan.id"
                + "   FROM channel_receivable_plan plan"
                + "   JOIN channel_contract c ON c.id=plan.contract_id AND c.tenant_id=plan.tenant_id AND c.deleted=0"
                + "     AND c.kind='own' AND c.status IN ('signed','terminated')"
                + "   JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + "   WHERE plan.tenant_id=? AND plan.deleted=0 AND plan.status='active' AND plan.due_date IS NOT NULL"
                + "     AND " + businessGuard.visibility("op", false)
                + " UNION ALL"
                + " SELECT pr.promised_date, 'promise_due',"
                + "   TRIM(CONCAT(COALESCE(p.name,''), ' ', COALESCE(pr.contact_name,''))) AS title, pr.id"
                + "   FROM channel_debt_promise pr"
                + "   LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + "   WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial') AND pr.promised_date IS NOT NULL"
                + " UNION ALL"
                + " SELECT c.signed_date, 'contract_signed', c.name, c.id"
                + "   FROM channel_contract c"
                + "   JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + "   WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                + "     AND c.signed_date IS NOT NULL"
                + "     AND " + businessGuard.visibility("op", false)
                + " ) d WHERE d.event_date BETWEEN ? AND ? ORDER BY d.event_date, d.event_type, d.ref_id";
        return jdbcTemplate.query(sql, (rs, index) -> {
            BidCalendarEventRespVO vo = new BidCalendarEventRespVO();
            Date date = rs.getDate("event_date");
            vo.setDate(date == null ? null : date.toLocalDate());
            vo.setType(rs.getString("event_type"));
            vo.setTitle(rs.getString("title"));
            vo.setRefId(rs.getLong("ref_id"));
            return vo;
        }, tenant, tenant, tenant, tenant, Date.valueOf(from), Date.valueOf(to));
    }
}
