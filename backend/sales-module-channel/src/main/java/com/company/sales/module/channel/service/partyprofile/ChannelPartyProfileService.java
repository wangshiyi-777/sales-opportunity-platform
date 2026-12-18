package com.company.sales.module.channel.service.partyprofile;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyProfileRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 渠道画像：项目数、合同额、平均压价、当前欠款、承诺兑现率、最近还款日。
 * 每晚由 {@code ChannelPartyProfileJob} 计算并按日留存快照；查询时实时计算并回写当天快照。
 */
@Service
public class ChannelPartyProfileService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public PartyProfileRespVO get(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        // R6-14：画像含当前欠款，读取的是 projectsAsSystem() 全量，与欠款页一致要 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        PartyProfileRespVO vo = compute(channelPartyId);
        save(vo);
        return vo;
    }

    /** 系统任务入口：为每个有项目的渠道计算并保存当天快照 */
    public int recompute() {
        Map<Long, String> names = new LinkedHashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            names.putIfAbsent(channelKey(project.getChannelPartyId()), project.getChannelName());
        }
        int count = 0;
        for (Long key : names.keySet()) {
            PartyProfileRespVO vo = compute(key);
            save(vo);
            count++;
        }
        return count;
    }

    /** 列出所有渠道画像（实时计算并回写当天快照） */
    public List<PartyProfileRespVO> list() {
        businessGuard.requirePermission("channel:debt:query");
        // R6-14：同上，含全量欠款，必须 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        Map<Long, String> names = new LinkedHashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            names.putIfAbsent(channelKey(project.getChannelPartyId()), project.getChannelName());
        }
        List<PartyProfileRespVO> result = new ArrayList<>();
        for (Long key : names.keySet()) {
            PartyProfileRespVO vo = compute(key);
            save(vo);
            result.add(vo);
        }
        result.sort((a, b) -> zero(b.getCurrentDebt()).compareTo(zero(a.getCurrentDebt())));
        return result;
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private PartyProfileRespVO compute(Long channelPartyId) {
        List<DebtProjectRespVO> projects = debtService.projectsAsSystem().stream()
                .filter(project -> channelKey(project.getChannelPartyId()).equals(channelKey(channelPartyId)))
                .toList();
        PartyProfileRespVO vo = new PartyProfileRespVO();
        vo.setChannelPartyId(channelPartyId);
        vo.setStatDate(java.time.LocalDate.now());
        vo.setMonths(12);
        vo.setProjectCount(projects.size());
        if (channelPartyId != null) {
            List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    String.class, channelPartyId, ChannelTenantContext.tenantId());
            vo.setChannelName(names.isEmpty() ? null : names.get(0));
        }

        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal owed = BigDecimal.ZERO;
        BigDecimal cutSum = BigDecimal.ZERO;
        int cutCount = 0;
        for (DebtProjectRespVO project : projects) {
            if (project.getContractAmount() != null) {
                contract = contract.add(project.getContractAmount());
            }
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
        vo.setContractAmount(contract);
        vo.setCurrentDebt(owed);
        vo.setAvgPriceCut(cutCount == 0 ? null : cutSum.divide(BigDecimal.valueOf(cutCount), 4, RoundingMode.HALF_UP));
        vo.setAvgCollectionDays(null);

        Long tenant = ChannelTenantContext.tenantId();
        if (channelPartyId != null) {
            vo.setLastRepaymentDate(jdbcTemplate.query("SELECT MAX(repaid_date) FROM channel_debt_repayment"
                            + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=?",
                    (rs, i) -> {
                        Date date = rs.getDate(1);
                        return date == null ? null : date.toLocalDate();
                    }, tenant, channelPartyId).stream().filter(java.util.Objects::nonNull).findFirst().orElse(null));
            // 兑现率的分母要包含「部分兑现」：过去只把 fulfilled / broken / partial 里 fulfilled 算成兑现，
            // partial（还了一部分）永远算不兑现，兑现率被系统性压低。这里与「还款承诺」页同一口径：
            // 已兑现 + 部分兑现记为兑现，未兑现 / 已到期仍在挂的不记为兑现。
            Integer due = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_debt_promise WHERE tenant_id=? AND deleted=0"
                    + " AND channel_party_id=? AND status IN ('fulfilled','broken','partial','open')"
                    + " AND (status<>'open' OR promised_date<=CURRENT_DATE)", Integer.class, tenant, channelPartyId);
            Integer fulfilled = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_debt_promise WHERE tenant_id=? AND deleted=0"
                    + " AND channel_party_id=? AND status IN ('fulfilled','partial')", Integer.class, tenant, channelPartyId);
            if (due != null && due > 0) {
                vo.setPromiseFulfillRate(BigDecimal.valueOf(Math.min(fulfilled == null ? 0 : fulfilled, due))
                        .divide(BigDecimal.valueOf(due), 4, RoundingMode.HALF_UP));
            }
            vo.setPromiseSampleCount(due == null ? 0 : due);
        }
        return vo;
    }

    private void save(PartyProfileRespVO vo) {
        if (vo.getChannelPartyId() == null) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        String actor = "system";
        jdbcTemplate.update("INSERT INTO channel_party_profile(channel_party_id,stat_date,months,project_count,contract_amount,"
                        + "avg_price_cut,avg_collection_days,current_debt,promise_fulfill_rate,last_repayment_date,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE project_count=VALUES(project_count),contract_amount=VALUES(contract_amount),"
                        + "avg_price_cut=VALUES(avg_price_cut),avg_collection_days=VALUES(avg_collection_days),current_debt=VALUES(current_debt),"
                        + "promise_fulfill_rate=VALUES(promise_fulfill_rate),last_repayment_date=VALUES(last_repayment_date),updater=VALUES(updater)",
                vo.getChannelPartyId(), Date.valueOf(vo.getStatDate()), vo.getMonths(), vo.getProjectCount(), vo.getContractAmount(),
                vo.getAvgPriceCut(), vo.getAvgCollectionDays(), vo.getCurrentDebt(), vo.getPromiseFulfillRate(),
                vo.getLastRepaymentDate() == null ? null : Date.valueOf(vo.getLastRepaymentDate()), actor, actor, tenant);
    }

    private static Long channelKey(Long channelPartyId) {
        return channelPartyId == null ? 0L : channelPartyId;
    }
}
