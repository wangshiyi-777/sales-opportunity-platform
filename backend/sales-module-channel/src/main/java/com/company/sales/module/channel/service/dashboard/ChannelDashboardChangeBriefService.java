package com.company.sales.module.channel.service.dashboard;

import com.company.sales.module.channel.controller.admin.dashboard.vo.DashboardChangeBriefRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 工作台「晨会三分钟变化条」：近 7 天发生了什么。
 *
 * <p>四个问题，四个数：
 *  ① 这周新签了哪些合同（本方合同、按签署日）；
 *  ② 这周到了哪些款（已确认到账）；
 *  ③ 这周哪些期次刚变成逾期（到期日落在窗口内、还没收清）；
 *  ④ 这周丢了哪些单（商机阶段变 lost）。
 *
 * <p>边界：所有查询都带租户与 {@link ChannelBusinessGuard#visibility}；金额只在有合同查看能力时返回，
 * 纯交付 / 研发只会看到条数与单位名称，避免从增量里把价格读回来。
 */
@Service
public class ChannelDashboardChangeBriefService {

    private static final int DETAIL_LIMIT = 6;
    private static final int WINDOW_DAYS = 7;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public DashboardChangeBriefRespVO brief() {
        businessGuard.requirePermission("channel:dashboard:query");
        LocalDate to = LocalDate.now();
        LocalDate from = to.minusDays(WINDOW_DAYS - 1);
        Long tenant = ChannelTenantContext.tenantId();
        boolean showAmount = businessGuard.hasPermission("channel:finance:contract");
        String scope = businessGuard.visibility("op", false);

        DashboardChangeBriefRespVO vo = new DashboardChangeBriefRespVO();
        vo.setFrom(from);
        vo.setTo(to);

        // ① 新签约
        signed(vo, tenant, scope, from, to, showAmount);
        // ② 新到账
        received(vo, tenant, scope, from, to, showAmount);
        // ③ 新逾期
        overdue(vo, tenant, scope, from, to, showAmount);
        // ④ 新丢单
        lost(vo, tenant, scope, from, to);
        return vo;
    }

    private void signed(DashboardChangeBriefRespVO vo, Long tenant, String scope,
                        LocalDate from, LocalDate to, boolean showAmount) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT c.id, c.name, c.opportunity_id, op.name AS opp_name, c.amount, c.signed_date"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " AND op.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own'"
                        + " AND " + SIGNED + " AND c.signed_date BETWEEN ? AND ? AND (" + scope + ")"
                        + " ORDER BY c.signed_date DESC, c.id DESC LIMIT " + DETAIL_LIMIT,
                tenant, Date.valueOf(from), Date.valueOf(to));
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " AND op.deleted=b'0' WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                        + " AND c.signed_date BETWEEN ? AND ? AND (" + scope + ")",
                Integer.class, tenant, Date.valueOf(from), Date.valueOf(to));
        if (count == null || count == 0) {
            return;
        }
        DashboardChangeBriefRespVO.Item item = item("signed", "新签约", count, "/channel/project?tab=signed");
        for (Map<String, Object> row : rows) {
            DashboardChangeBriefRespVO.Row detail = new DashboardChangeBriefRespVO.Row();
            detail.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            detail.setTitle(string(row.get("opp_name")));
            detail.setSub(string(row.get("name")));
            detail.setAmount(showAmount ? decimal(row.get("amount")) : null);
            detail.setDate(string(row.get("signed_date")));
            item.getRows().add(detail);
        }
        if (showAmount) {
            item.setAmount(decimalOrZero(jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c JOIN channel_opportunity op"
                            + " ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=b'0'"
                            + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                            + " AND c.signed_date BETWEEN ? AND ? AND (" + scope + ")",
                    BigDecimal.class, tenant, Date.valueOf(from), Date.valueOf(to))));
        }
        vo.getItems().add(item);
    }

    private void received(DashboardChangeBriefRespVO vo, Long tenant, String scope,
                          LocalDate from, LocalDate to, boolean showAmount) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT r.id, r.code, r.opportunity_id, op.name AS opp_name, r.amount, r.received_time"
                        + " FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id"
                        + " AND op.deleted=b'0' WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                        + " AND DATE(r.received_time) BETWEEN ? AND ? AND (" + scope + ")"
                        + " ORDER BY r.received_time DESC, r.id DESC LIMIT " + DETAIL_LIMIT,
                tenant, Date.valueOf(from), Date.valueOf(to));
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id"
                        + " AND op.deleted=b'0' WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                        + " AND DATE(r.received_time) BETWEEN ? AND ? AND (" + scope + ")",
                Integer.class, tenant, Date.valueOf(from), Date.valueOf(to));
        if (count == null || count == 0) {
            return;
        }
        DashboardChangeBriefRespVO.Item item = item("received", "新到账", count, "/channel/receivable-ledger");
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> row : rows) {
            DashboardChangeBriefRespVO.Row detail = new DashboardChangeBriefRespVO.Row();
            detail.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            detail.setTitle(string(row.get("opp_name")));
            detail.setSub("到账 " + string(row.get("code")));
            detail.setAmount(showAmount ? decimal(row.get("amount")) : null);
            detail.setDate(string(row.get("received_time")));
            item.getRows().add(detail);
            if (showAmount) {
                BigDecimal amount = decimal(row.get("amount"));
                if (amount != null) {
                    total = total.add(amount);
                }
            }
        }
        item.setAmount(showAmount ? total : null);
        vo.getItems().add(item);
    }

    private void overdue(DashboardChangeBriefRespVO vo, Long tenant, String scope,
                         LocalDate from, LocalDate to, boolean showAmount) {
        String from1 = "SELECT p.id, p.contract_id, p.name, p.amount, p.due_date, c.opportunity_id, op.name AS opp_name"
                + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED
                + " JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=b'0'"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.status='active' AND " + PLAN_OVERDUE
                + " AND p.due_date BETWEEN ? AND ? AND (" + scope + ")";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(from1
                + " ORDER BY p.due_date DESC, p.id DESC LIMIT " + DETAIL_LIMIT,
                tenant, Date.valueOf(from), Date.valueOf(to));
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM (" + from1 + ") t",
                Integer.class, tenant, Date.valueOf(from), Date.valueOf(to));
        if (count == null || count == 0) {
            return;
        }
        DashboardChangeBriefRespVO.Item item = item("overdue", "新逾期", count, "/channel/receivable-ledger?focus=overdue");
        for (Map<String, Object> row : rows) {
            DashboardChangeBriefRespVO.Row detail = new DashboardChangeBriefRespVO.Row();
            detail.setOpportunityId(row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
            detail.setTitle(string(row.get("opp_name")));
            detail.setSub(string(row.get("name")));
            detail.setAmount(showAmount ? decimal(row.get("amount")) : null);
            detail.setDate(string(row.get("due_date")));
            item.getRows().add(detail);
        }
        vo.getItems().add(item);
    }

    private void lost(DashboardChangeBriefRespVO vo, Long tenant, String scope, LocalDate from, LocalDate to) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT op.id, op.name, op.update_time FROM channel_opportunity op"
                        + " WHERE op.tenant_id=? AND op.deleted=b'0' AND op.stage='lost'"
                        + " AND DATE(op.update_time) BETWEEN ? AND ? AND (" + scope + ")"
                        + " ORDER BY op.update_time DESC, op.id DESC LIMIT " + DETAIL_LIMIT,
                tenant, Date.valueOf(from), Date.valueOf(to));
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=b'0' AND op.stage='lost'"
                        + " AND DATE(op.update_time) BETWEEN ? AND ? AND (" + scope + ")",
                Integer.class, tenant, Date.valueOf(from), Date.valueOf(to));
        if (count == null || count == 0) {
            return;
        }
        DashboardChangeBriefRespVO.Item item = item("lost", "新丢单", count, "/channel/project?tab=lost");
        for (Map<String, Object> row : rows) {
            DashboardChangeBriefRespVO.Row detail = new DashboardChangeBriefRespVO.Row();
            detail.setOpportunityId(row.get("id") == null ? null : ((Number) row.get("id")).longValue());
            detail.setTitle(string(row.get("name")));
            detail.setSub("阶段已改为丢单");
            detail.setDate(string(row.get("update_time")));
            item.getRows().add(detail);
        }
        vo.getItems().add(item);
    }

    private static DashboardChangeBriefRespVO.Item item(String kind, String label, Integer count, String route) {
        DashboardChangeBriefRespVO.Item item = new DashboardChangeBriefRespVO.Item();
        item.setKind(kind);
        item.setLabel(label);
        item.setCount(count);
        item.setRoute(route);
        return item;
    }

    private static String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
    }

    private static BigDecimal decimalOrZero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
