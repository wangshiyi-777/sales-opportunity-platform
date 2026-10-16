package com.company.sales.module.channel.service.yearsnapshot;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.yearsnapshot.vo.YearSnapshotRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 年度结账快照（第 12 条）：每年年末冻结当年合同、回款、欠款口径，历史口径不再变。
 * 冻结时按年末日期口径汇总并写入 {@code channel_year_snapshot}，同一租户同一年度唯一。
 */
@Service
public class ChannelYearSnapshotService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    public YearSnapshotRespVO get(Integer year) {
        businessGuard.requirePermission("channel:year-snapshot:query");
        validate(year);
        return load(year);
    }

    public List<YearSnapshotRespVO> list() {
        businessGuard.requirePermission("channel:year-snapshot:query");
        List<YearSnapshotRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT * FROM channel_year_snapshot"
                + " WHERE tenant_id=? AND deleted=0 ORDER BY year DESC", ChannelTenantContext.tenantId())) {
            result.add(map(row));
        }
        return result;
    }

    /** 冻结指定年度：按年末口径计算并落库，可重复执行（同年度覆盖） */
    @Transactional(rollbackFor = Exception.class)
    public YearSnapshotRespVO freeze(Integer year) {
        businessGuard.requirePermission("channel:year-snapshot:freeze");
        validate(year);
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate yearEnd = LocalDate.of(year, 12, 31);
        LocalDate nextStart = LocalDate.of(year + 1, 1, 1);

        BigDecimal contract = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(" + ChannelAmountSql.EFFECTIVE_AMOUNT + "),0)"
                + " FROM channel_contract c WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + ChannelAmountSql.SIGNED
                + " AND c.signed_date<=?", BigDecimal.class, tenant, Date.valueOf(yearEnd));
        BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt"
                + " WHERE tenant_id=? AND deleted=0 AND status='confirmed' AND received_time<?",
                BigDecimal.class, tenant, Date.valueOf(nextStart));

        BigDecimal owed = BigDecimal.ZERO;
        int projectCount = 0;
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
                owed = owed.add(project.getCostGap());
            }
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
                owed = owed.add(project.getCollectionGap());
            }
            projectCount++;
        }
        BigDecimal repaid = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0 AND repaid_date<=?", BigDecimal.class, tenant, Date.valueOf(yearEnd));
        BigDecimal outstanding = owed.subtract(zero(repaid));
        BigDecimal unpaid = zero(contract).subtract(zero(received)).max(BigDecimal.ZERO);

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("projectCount", projectCount);
        detail.put("owedAmount", owed);
        detail.put("repaidAmount", zero(repaid));
        detail.put("generatedAt", LocalDateTime.now().toString());
        String snapshot = JsonUtils.toJsonString(detail);

        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_year_snapshot(year,contract_amount,received_amount,outstanding_amount,unpaid_amount,"
                        + "snapshot,freeze_time,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,NOW(),?,?,?)"
                        + " ON DUPLICATE KEY UPDATE contract_amount=VALUES(contract_amount),received_amount=VALUES(received_amount),"
                        + "outstanding_amount=VALUES(outstanding_amount),unpaid_amount=VALUES(unpaid_amount),snapshot=VALUES(snapshot),"
                        + "freeze_time=NOW(),updater=VALUES(updater),deleted=0",
                year, zero(contract), zero(received), outstanding, unpaid, snapshot, actor, actor, tenant);
        return load(year);
    }

    private YearSnapshotRespVO load(Integer year) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM channel_year_snapshot"
                + " WHERE tenant_id=? AND deleted=0 AND year=?", ChannelTenantContext.tenantId(), year);
        return rows.isEmpty() ? null : map(rows.get(0));
    }

    private static YearSnapshotRespVO map(Map<String, Object> row) {
        YearSnapshotRespVO vo = new YearSnapshotRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setYear(((Number) row.get("year")).intValue());
        vo.setContractAmount(decimal(row.get("contract_amount")));
        vo.setReceivedAmount(decimal(row.get("received_amount")));
        vo.setOutstandingAmount(decimal(row.get("outstanding_amount")));
        vo.setUnpaidAmount(decimal(row.get("unpaid_amount")));
        vo.setSnapshot((String) row.get("snapshot"));
        vo.setFreezeTime(localDateTime(row.get("freeze_time")));
        vo.setCreator((String) row.get("creator"));
        vo.setCreateTime(localDateTime(row.get("create_time")));
        vo.setUpdateTime(localDateTime(row.get("update_time")));
        return vo;
    }

    private static void validate(Integer year) {
        if (year == null || year < 2000 || year > 2100) {
            throw exception(INVALID_CONFIGURATION);
        }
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

    private static LocalDateTime localDateTime(Object value) {
        if (value instanceof LocalDateTime local) {
            return local;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return null;
    }
}
