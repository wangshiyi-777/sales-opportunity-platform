package com.company.sales.module.channel.service.monthlyreview;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.monthlyreview.vo.MonthlyReviewRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 月度复盘（第 41 条）：按月汇总签约数/额、回款额、还款额与欠款变化、风险要点。
 * 生成时把结构化结果（snapshot json）与正文一起保存到 {@code channel_monthly_review}。
 */
@Service
public class ChannelMonthlyReviewService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    /** 查看：已保存则返回快照，否则实时计算 */
    public MonthlyReviewRespVO get(String month) {
        businessGuard.requirePermission("channel:debt:query");
        YearMonth ym = parse(month);
        Map<String, Object> row = savedRow(ym);
        if (row != null) {
            String snapshot = row.get("snapshot") == null ? null : row.get("snapshot").toString();
            MonthlyReviewRespVO vo = snapshot == null ? null : JsonUtils.parseObject(snapshot, MonthlyReviewRespVO.class);
            if (vo == null) {
                vo = compute(ym);
            }
            vo.setSaved(true);
            Timestamp created = row.get("create_time") instanceof java.time.LocalDateTime ldt ? Timestamp.valueOf(ldt) : (Timestamp) row.get("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }
        return compute(ym);
    }

    /** 生成并保存月度复盘 */
    @Transactional(rollbackFor = Exception.class)
    public MonthlyReviewRespVO generate(String month) {
        businessGuard.requirePermission("channel:debt:create");
        YearMonth ym = parse(month);
        MonthlyReviewRespVO vo = compute(ym);
        vo.setSaved(true);
        String snapshot = JsonUtils.toJsonString(vo);
        jdbcTemplate.update("INSERT INTO channel_monthly_review(`month`,content,snapshot,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE content=VALUES(content),snapshot=VALUES(snapshot),updater=VALUES(updater)",
                ym.toString(), vo.getContent(), snapshot, businessGuard.actor().toString(), businessGuard.actor().toString(),
                ChannelTenantContext.tenantId());
        return vo;
    }

    private MonthlyReviewRespVO compute(YearMonth ym) {
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = ym.atDay(1);
        LocalDate end = ym.plusMonths(1).atDay(1);
        Integer signedCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE tenant_id=? AND deleted=0"
                        + " AND kind='own' AND status IN ('signed','terminated') AND signed_date>=? AND signed_date<?",
                Integer.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal signedAmount = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_contract WHERE tenant_id=? AND deleted=0"
                        + " AND kind='own' AND status IN ('signed','terminated') AND signed_date>=? AND signed_date<?",
                BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt WHERE tenant_id=? AND deleted=0"
                        + " AND status='confirmed' AND received_time>=? AND received_time<?",
                BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal repayment = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0"
                        + " AND repaid_date>=? AND repaid_date<?",
                BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
        BigDecimal owed = BigDecimal.ZERO;
        List<DebtProjectRespVO> projects = debtService.projectsAsSystem();
        for (DebtProjectRespVO project : projects) {
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                owed = owed.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                owed = owed.add(project.getCollectionGap());
            }
        }
        BigDecimal repaidTotal = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0", BigDecimal.class, tenant);
        BigDecimal debtCurrent = owed.subtract(repaidTotal == null ? BigDecimal.ZERO : repaidTotal);

        MonthlyReviewRespVO vo = new MonthlyReviewRespVO();
        vo.setMonth(ym.toString());
        vo.setSignedCount(signedCount == null ? 0 : signedCount);
        vo.setSignedAmount(zero(signedAmount));
        vo.setReceivedAmount(zero(received));
        vo.setRepaymentAmount(zero(repayment));
        vo.setDebtCurrent(debtCurrent);
        vo.setDebtChange(previousDebtChange(ym, debtCurrent));
        vo.setRisks(topRisks(projects));
        vo.setContent(text(vo));
        vo.setSaved(false);
        return vo;
    }

    private BigDecimal previousDebtChange(YearMonth ym, BigDecimal current) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT snapshot FROM channel_monthly_review"
                + " WHERE tenant_id=? AND deleted=0 AND `month`<? ORDER BY `month` DESC LIMIT 1",
                ChannelTenantContext.tenantId(), ym.toString());
        if (rows.isEmpty() || rows.get(0).get("snapshot") == null) {
            return null;
        }
        MonthlyReviewRespVO prev = JsonUtils.parseObject(rows.get(0).get("snapshot").toString(), MonthlyReviewRespVO.class);
        if (prev == null || prev.getDebtCurrent() == null) {
            return null;
        }
        return current.subtract(prev.getDebtCurrent());
    }

    private static List<String> topRisks(List<DebtProjectRespVO> projects) {
        List<String> risks = new ArrayList<>();
        projects.stream()
                .sorted(Comparator.comparing((DebtProjectRespVO p) -> gap(p)).reversed())
                .limit(5)
                .forEach(p -> {
                    BigDecimal gap = gap(p);
                    if (gap.signum() > 0) {
                        risks.add(p.getOpportunityName() + "（" + (p.getChannelName() == null ? "未指定渠道" : p.getChannelName())
                                + "）欠款 " + gap.toPlainString() + " 元");
                    }
                });
        if (risks.isEmpty()) {
            risks.add("本月无重点欠款风险");
        }
        return risks;
    }

    private static BigDecimal gap(DebtProjectRespVO project) {
        BigDecimal cost = project.getCostGap() != null && project.getCostGap().signum() > 0 ? project.getCostGap() : BigDecimal.ZERO;
        BigDecimal collection = project.getCollectionGap() != null && project.getCollectionGap().signum() > 0 ? project.getCollectionGap() : BigDecimal.ZERO;
        return cost.add(collection);
    }

    private static String text(MonthlyReviewRespVO vo) {
        StringBuilder sb = new StringBuilder();
        sb.append("【月度复盘 ").append(vo.getMonth()).append("】\n");
        sb.append("1. 签约：").append(vo.getSignedCount()).append(" 份，").append(vo.getSignedAmount().toPlainString()).append(" 元\n");
        sb.append("2. 回款：").append(vo.getReceivedAmount().toPlainString()).append(" 元；电信还款 ")
                .append(vo.getRepaymentAmount().toPlainString()).append(" 元\n");
        sb.append("3. 欠款：当前 ").append(vo.getDebtCurrent().toPlainString()).append(" 元");
        if (vo.getDebtChange() != null) {
            sb.append("（较上次复盘 ").append(vo.getDebtChange().signum() >= 0 ? "+" : "")
                    .append(vo.getDebtChange().toPlainString()).append(" 元）");
        }
        sb.append("\n4. 风险：");
        for (int i = 0; i < vo.getRisks().size(); i++) {
            if (i > 0) {
                sb.append("；");
            }
            sb.append(vo.getRisks().get(i));
        }
        return sb.toString();
    }

    private Map<String, Object> savedRow(YearMonth ym) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM channel_monthly_review"
                + " WHERE tenant_id=? AND deleted=0 AND `month`=?", ChannelTenantContext.tenantId(), ym.toString());
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static YearMonth parse(String month) {
        try {
            return YearMonth.parse(month, DateTimeFormatter.ofPattern("yyyy-MM"));
        } catch (Exception error) {
            throw exception(INVALID_CONFIGURATION);
        }
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
