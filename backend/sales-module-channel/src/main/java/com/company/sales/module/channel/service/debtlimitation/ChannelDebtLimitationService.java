package com.company.sales.module.channel.service.debtlimitation;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debtlimitation.vo.DebtLimitationRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 诉讼时效参考：每个渠道的时效参考起点 = 欠款产生日、对账确认日、书面承诺日、催款/发函日、最近还款日中最近的一个；
 * 到期参考日 = 起点 + 3 年。少于 6 个月标记为临近。
 *
 * <p>说明：本条只做提醒，不构成法律意见。时效起算点、中断事由以律师意见为准。
 */
@Service
public class ChannelDebtLimitationService {

    private static final int LIMITATION_YEARS = 3;
    private static final int URGENT_MONTHS = 6;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public List<DebtLimitationRespVO> summary() {
        businessGuard.requirePermission("channel:debt-limitation:query");
        return summaryAsSystem();
    }

    /** 供提醒扫描（待办箱）使用，跳过登录权限校验；口径与页面相同 */
    public List<DebtLimitationRespVO> summaryAsSystem() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<Long, String> names = new LinkedHashMap<>();
        Map<Long, BigDecimal> owed = new LinkedHashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            Long key = project.getChannelPartyId() == null ? 0L : project.getChannelPartyId();
            names.putIfAbsent(key, project.getChannelName());
            BigDecimal gap = BigDecimal.ZERO;
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                gap = gap.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                gap = gap.add(project.getCollectionGap());
            }
            owed.merge(key, gap, BigDecimal::add);
        }
        List<DebtLimitationRespVO> result = new ArrayList<>();
        for (Map.Entry<Long, String> entry : names.entrySet()) {
            Long key = entry.getKey();
            Long partyId = key == 0L ? null : key;
            DebtLimitationRespVO vo = new DebtLimitationRespVO();
            vo.setChannelPartyId(partyId);
            vo.setChannelName(key == 0L ? "未指定渠道" : entry.getValue());
            vo.setOwedAmount(owed.getOrDefault(key, BigDecimal.ZERO));

            String opClause = partyId == null ? " AND op.primary_channel_party_id IS NULL" : " AND op.primary_channel_party_id=?";
            vo.setDebtSince(queryDate(tenant, partyId, "SELECT MIN(COALESCE(c.signed_date, op.closed_time)) FROM channel_opportunity op"
                    + " LEFT JOIN channel_contract c ON c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0"
                    + " AND c.kind='own' AND c.status IN ('signed','terminated')"
                    + " WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost' AND op.debt_exempt=0" + opClause));
            vo.setStatementConfirmed(queryDate(tenant, partyId, "SELECT MAX(s.confirmed_date) FROM channel_debt_statement s"
                    + " WHERE s.tenant_id=? AND s.deleted=0" + partyClause("s.channel_party_id", partyId)));
            vo.setWrittenPromise(queryDate(tenant, partyId, "SELECT MAX(p.made_date) FROM channel_debt_promise p"
                    + " WHERE p.tenant_id=? AND p.deleted=0 AND p.written=1" + partyClause("p.channel_party_id", partyId)));
            LocalDate claim = queryDate(tenant, partyId, "SELECT MAX(e.event_date) FROM channel_debt_claim_event e"
                    + " WHERE e.tenant_id=? AND e.deleted=0" + partyClause("e.channel_party_id", partyId));
            LocalDate log = queryDate(tenant, partyId, "SELECT MAX(l.log_date) FROM channel_collection_log l"
                    + " WHERE l.tenant_id=? AND l.deleted=0" + partyClause("l.channel_party_id", partyId));
            vo.setLastClaim(latestOf(claim, log));
            vo.setLastRepayment(queryDate(tenant, partyId, "SELECT MAX(r.repaid_date) FROM channel_debt_repayment r"
                    + " WHERE r.tenant_id=? AND r.deleted=0" + partyClause("r.channel_party_id", partyId)));

            LocalDate start = latestOf(vo.getDebtSince(), vo.getStatementConfirmed(), vo.getWrittenPromise(),
                    vo.getLastClaim(), vo.getLastRepayment());
            vo.setStartDate(start);
            if (start != null) {
                LocalDate due = start.plusYears(LIMITATION_YEARS);
                vo.setDueDate(due);
                // 按整月截断：只剩 2 个月零 20 天时，说「3 个月」会让人以为还宽裕
                long months = ChronoUnit.MONTHS.between(LocalDate.now(), due);
                long days = ChronoUnit.DAYS.between(LocalDate.now(), due);
                vo.setRemainingMonths((int) months);
                vo.setRemainingDays((int) days);
                // 不到 6 个月、或已经过了到期参考日，都算临近：过了还要写「6 个月」是最误导的一种说法
                vo.setUrgent(months < URGENT_MONTHS);
            }
            result.add(vo);
        }
        result.sort((a, b) -> {
            int ua = Boolean.TRUE.equals(a.getUrgent()) ? 0 : 1;
            int ub = Boolean.TRUE.equals(b.getUrgent()) ? 0 : 1;
            if (ua != ub) {
                return ua - ub;
            }
            return Integer.compare(a.getRemainingMonths() == null ? 9999 : a.getRemainingMonths(),
                    b.getRemainingMonths() == null ? 9999 : b.getRemainingMonths());
        });
        return result;
    }

    private static String partyClause(String column, Long partyId) {
        return partyId == null ? " AND " + column + " IS NULL" : " AND " + column + "=?";
    }

    private LocalDate queryDate(Long tenant, Long partyId, String sql) {
        List<Object> args = new ArrayList<>();
        args.add(tenant);
        if (partyId != null) {
            args.add(partyId);
        }
        return jdbcTemplate.query(sql, (rs, index) -> {
            java.sql.Date date = rs.getDate(1);
            return date == null ? null : date.toLocalDate();
        }, args.toArray()).stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
    }

    private static LocalDate latestOf(LocalDate... dates) {
        LocalDate latest = null;
        for (LocalDate date : dates) {
            if (date != null && (latest == null || date.isAfter(latest))) {
                latest = date;
            }
        }
        return latest;
    }
}
