package com.company.sales.module.channel.service.annualreview;

import com.company.sales.module.channel.controller.admin.annualreview.vo.AnnualReviewRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 年度合作复盘报告（第 51 条）：给电信的全年报告，作为下一年的谈判筹码。
 * 统计项目数、合同额、回款、欠款、平均压价、承诺兑现率、触线次数（合作底线规则存在时）。
 */
@Service
public class ChannelAnnualReviewService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public AnnualReviewRespVO report(Integer year, Long channelPartyId) {
        businessGuard.requirePermission("channel:annual-review:query");
        if (year == null || year < 2000 || year > 2100) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = LocalDate.of(year, 1, 1);
        LocalDate end = LocalDate.of(year + 1, 1, 1);

        AnnualReviewRespVO vo = new AnnualReviewRespVO();
        vo.setYear(year);
        vo.setChannelPartyId(channelPartyId);
        if (channelPartyId != null) {
            List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    String.class, channelPartyId, tenant);
            if (names.isEmpty()) {
                throw exception(INVALID_REFERENCE);
            }
            vo.setChannelName(names.get(0));
        }

        String channelOp = channelPartyId != null ? " AND op.primary_channel_party_id=?" : "";
        List<Object> baseArgs = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (channelPartyId != null) {
            baseArgs.add(channelPartyId);
        }

        Integer projectCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op"
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won' AND op.closed_time>=? AND op.closed_time<?" + channelOp,
                Integer.class, baseArgs.toArray());
        BigDecimal contract = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(" + ChannelAmountSql.EFFECTIVE_AMOUNT + "),0)"
                + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED
                + " AND c.signed_date>=? AND c.signed_date<?" + channelOp,
                BigDecimal.class, baseArgs.toArray());
        BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(r.amount),0) FROM channel_receipt r"
                + " JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id AND op.deleted=0"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND r.received_time>=? AND r.received_time<?" + channelOp,
                BigDecimal.class, baseArgs.toArray());

        vo.setProjectCount(projectCount == null ? 0 : projectCount);
        vo.setContractAmount(zero(contract));
        vo.setReceivedAmount(zero(received));

        List<DebtProjectRespVO> projects = new ArrayList<>();
        BigDecimal owed = BigDecimal.ZERO;
        BigDecimal cutSum = BigDecimal.ZERO;
        int cutCount = 0;
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            if (channelPartyId != null && !channelPartyId.equals(project.getChannelPartyId())) {
                continue;
            }
            projects.add(project);
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                owed = owed.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                owed = owed.add(project.getCollectionGap());
            }
            if (project.getCostPrice() != null && project.getCostPrice().signum() > 0 && project.getContractAmount() != null) {
                cutSum = cutSum.add(project.getCostPrice().subtract(project.getContractAmount())
                        .divide(project.getCostPrice(), 6, RoundingMode.HALF_UP));
                cutCount++;
            }
        }
        BigDecimal repaid = channelPartyId != null
                ? jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                        + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=?", BigDecimal.class, tenant, channelPartyId)
                : jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                        + " WHERE tenant_id=? AND deleted=0", BigDecimal.class, tenant);
        BigDecimal outstanding = owed.subtract(zero(repaid));
        vo.setOutstandingAmount(outstanding);
        vo.setAvgPriceCut(cutCount == 0 ? null : cutSum.divide(BigDecimal.valueOf(cutCount), 4, RoundingMode.HALF_UP));

        String promiseChannel = channelPartyId != null ? " AND channel_party_id=?" : "";
        List<Object> promiseArgs = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (channelPartyId != null) {
            promiseArgs.add(channelPartyId);
        }
        Integer promiseTotal = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_debt_promise"
                + " WHERE tenant_id=? AND deleted=0 AND status IN ('fulfilled','broken','partial')"
                + " AND made_date>=? AND made_date<?" + promiseChannel, Integer.class, promiseArgs.toArray());
        Integer promiseFulfilled = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_debt_promise"
                + " WHERE tenant_id=? AND deleted=0 AND status='fulfilled'"
                + " AND made_date>=? AND made_date<?" + promiseChannel, Integer.class, promiseArgs.toArray());
        int total = promiseTotal == null ? 0 : promiseTotal;
        int fulfilled = promiseFulfilled == null ? 0 : promiseFulfilled;
        vo.setPromiseTotal(total);
        vo.setPromiseFulfilled(fulfilled);
        vo.setPromiseFulfillRate(total == 0 ? null
                : BigDecimal.valueOf(fulfilled).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP));

        vo.setRuleBreachCount(ruleBreachCount(tenant, channelPartyId, projects, outstanding));
        vo.setReportText(reportText(vo));
        return vo;
    }

    /** 触线次数：合作底线规则存在时，统计各项目命中规则的总次数 */
    private int ruleBreachCount(Long tenant, Long channelPartyId, List<DebtProjectRespVO> projects, BigDecimal afterDebt) {
        Integer tableExists = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM information_schema.tables"
                + " WHERE table_schema=DATABASE() AND table_name='channel_party_rule'", Integer.class);
        if (tableExists == null || tableExists == 0) {
            return 0;
        }
        String condition = channelPartyId != null
                ? " AND (channel_party_id=? OR channel_party_id IS NULL)" : " AND channel_party_id IS NULL";
        List<Map<String, Object>> rules = channelPartyId != null
                ? jdbcTemplate.queryForList("SELECT rule_type, threshold FROM channel_party_rule WHERE tenant_id=? AND deleted=0"
                        + " AND enabled=1" + condition, tenant, channelPartyId)
                : jdbcTemplate.queryForList("SELECT rule_type, threshold FROM channel_party_rule WHERE tenant_id=? AND deleted=0"
                        + " AND enabled=1" + condition, tenant);
        int breaches = 0;
        for (DebtProjectRespVO project : projects) {
            BigDecimal cost = project.getCostPrice();
            BigDecimal agreed = project.getAgreedPrice();
            BigDecimal contract = project.getContractAmount();
            BigDecimal projectGap = BigDecimal.ZERO;
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                projectGap = projectGap.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                projectGap = projectGap.add(project.getCollectionGap());
            }
            for (Map<String, Object> rule : rules) {
                BigDecimal threshold = decimal(rule.get("threshold"));
                if (threshold == null) {
                    continue;
                }
                String type = (String) rule.get("rule_type");
                boolean breach = switch (type) {
                    case "agreed_cost_floor" -> cost != null && cost.signum() > 0 && agreed != null
                            && agreed.divide(cost, 6, RoundingMode.HALF_UP).compareTo(threshold) < 0;
                    case "contract_agreed_floor" -> agreed != null && agreed.signum() > 0 && contract != null
                            && contract.divide(agreed, 6, RoundingMode.HALF_UP).compareTo(threshold) < 0;
                    case "project_gap_cap" -> projectGap.compareTo(threshold) > 0;
                    case "party_debt_cap" -> afterDebt != null && afterDebt.compareTo(threshold) > 0;
                    default -> false;
                };
                if (breach) {
                    breaches++;
                }
            }
        }
        return breaches;
    }

    private static String reportText(AnnualReviewRespVO vo) {
        StringBuilder sb = new StringBuilder();
        sb.append("【年度合作复盘报告 ").append(vo.getYear()).append(" 年");
        if (vo.getChannelName() != null) {
            sb.append(" · ").append(vo.getChannelName());
        }
        sb.append("】\n");
        sb.append("1. 项目数：").append(vo.getProjectCount()).append(" 个\n");
        sb.append("2. 合同额：").append(zero(vo.getContractAmount()).toPlainString()).append(" 元\n");
        sb.append("3. 回款：").append(zero(vo.getReceivedAmount()).toPlainString()).append(" 元\n");
        sb.append("4. 欠款：").append(zero(vo.getOutstandingAmount()).toPlainString()).append(" 元\n");
        sb.append("5. 平均压价：").append(percent(vo.getAvgPriceCut())).append("\n");
        sb.append("6. 承诺兑现率：").append(percent(vo.getPromiseFulfillRate()))
                .append("（已兑现 ").append(vo.getPromiseFulfilled()).append(" / 共 ").append(vo.getPromiseTotal()).append("）\n");
        sb.append("7. 触线次数：").append(vo.getRuleBreachCount()).append(" 次\n");
        return sb.toString();
    }

    private static String percent(BigDecimal ratio) {
        return ratio == null ? "-" : ratio.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
