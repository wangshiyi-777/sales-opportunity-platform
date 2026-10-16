package com.company.sales.module.channel.service.annualtarget;

import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetProgressRespVO;
import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetRespVO;
import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 年度目标：按年度、可选按用户与渠道设置签约/回款/追欠目标，并按实际数据算完成率。
 */
@Service
public class ChannelAnnualTargetService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private AdminUserApi adminUserApi;

    public List<AnnualTargetRespVO> list(Integer year) {
        businessGuard.requirePermission("channel:annual-target:query");
        StringBuilder sql = new StringBuilder("SELECT * FROM channel_annual_target WHERE tenant_id=? AND deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (year != null) {
            sql.append(" AND year=?");
            args.add(year);
        }
        sql.append(" ORDER BY year DESC, id DESC");
        List<AnnualTargetRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(target(row));
        }
        applyNames(result);
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(AnnualTargetSaveReqVO request) {
        businessGuard.requirePermission("channel:annual-target:query");
        validate(request);
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_annual_target(year,user_id,channel_party_id,sign_target,receipt_target,debt_target,"
                        + "creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?)",
                request.getYear(), request.getUserId(), request.getChannelPartyId(), request.getSignTarget(),
                request.getReceiptTarget(), request.getDebtTarget(), actor, actor, ChannelTenantContext.tenantId());
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(AnnualTargetSaveReqVO request) {
        businessGuard.requirePermission("channel:annual-target:query");
        if (request.getId() == null) {
            throw exception(INVALID_REFERENCE);
        }
        validate(request);
        int updated = jdbcTemplate.update("UPDATE channel_annual_target SET year=?,user_id=?,channel_party_id=?,sign_target=?,"
                        + "receipt_target=?,debt_target=?,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                request.getYear(), request.getUserId(), request.getChannelPartyId(), request.getSignTarget(),
                request.getReceiptTarget(), request.getDebtTarget(), businessGuard.actor().toString(),
                request.getId(), ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:annual-target:query");
        int updated = jdbcTemplate.update("UPDATE channel_annual_target SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private void validate(AnnualTargetSaveReqVO request) {
        if (request.getUserId() != null) {
            adminUserApi.validateUser(request.getUserId());
        }
        if (request.getChannelPartyId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getChannelPartyId(), ChannelTenantContext.tenantId());
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    /** 目标进度：目标与实际（签约、回款、追欠）及完成率 */
    public List<AnnualTargetProgressRespVO> progress(Integer year) {
        businessGuard.requirePermission("channel:annual-target:query");
        Long tenant = ChannelTenantContext.tenantId();
        int statYear = year == null ? LocalDate.now().getYear() : year;
        LocalDate start = LocalDate.of(statYear, 1, 1);
        LocalDate end = start.plusYears(1);

        List<AnnualTargetProgressRespVO> result = new ArrayList<>();
        for (AnnualTargetRespVO target : list(statYear)) {
            AnnualTargetProgressRespVO vo = new AnnualTargetProgressRespVO();
            vo.setId(target.getId());
            vo.setYear(target.getYear());
            vo.setUserId(target.getUserId());
            vo.setUserName(target.getUserName());
            vo.setChannelPartyId(target.getChannelPartyId());
            vo.setChannelName(target.getChannelName());
            vo.setSignTarget(target.getSignTarget());
            vo.setReceiptTarget(target.getReceiptTarget());
            vo.setDebtTarget(target.getDebtTarget());
            vo.setSignedAmount(signedAmount(tenant, start, end, target.getUserId(), target.getChannelPartyId()));
            vo.setReceivedAmount(receivedAmount(tenant, start, end, target.getUserId(), target.getChannelPartyId()));
            vo.setDebtRecoveredAmount(debtRecovered(tenant, start, end, target.getChannelPartyId()));
            vo.setSignRate(rate(vo.getSignedAmount(), target.getSignTarget()));
            vo.setReceiptRate(rate(vo.getReceivedAmount(), target.getReceiptTarget()));
            vo.setDebtRate(rate(vo.getDebtRecoveredAmount(), target.getDebtTarget()));
            result.add(vo);
        }
        return result;
    }

    private BigDecimal signedAmount(Long tenant, LocalDate start, LocalDate end, Long userId, Long channelPartyId) {
        StringBuilder sql = new StringBuilder("SELECT COALESCE(SUM(c.amount + COALESCE((SELECT SUM(adj.amount_delta)"
                + " FROM channel_contract_adjustment adj WHERE adj.contract_id=c.id AND adj.tenant_id=c.tenant_id"
                + " AND adj.deleted=0 AND adj.status='confirmed'),0)),0) AS amount"
                + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                + " AND c.signed_date>=? AND c.signed_date<?");
        List<Object> args = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (userId != null) {
            sql.append(" AND op.owner_user_id=?");
            args.add(userId);
        }
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        BigDecimal value = jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray());
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal receivedAmount(Long tenant, LocalDate start, LocalDate end, Long userId, Long channelPartyId) {
        StringBuilder sql = new StringBuilder("SELECT COALESCE(SUM(r.amount),0) AS amount FROM channel_receipt r"
                + " JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed' AND r.received_time>=? AND r.received_time<?");
        List<Object> args = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (userId != null) {
            sql.append(" AND op.owner_user_id=?");
            args.add(userId);
        }
        if (channelPartyId != null) {
            sql.append(" AND op.primary_channel_party_id=?");
            args.add(channelPartyId);
        }
        BigDecimal value = jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray());
        return value == null ? BigDecimal.ZERO : value;
    }

    private BigDecimal debtRecovered(Long tenant, LocalDate start, LocalDate end, Long channelPartyId) {
        StringBuilder sql = new StringBuilder("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment"
                + " WHERE tenant_id=? AND deleted=0 AND repaid_date>=? AND repaid_date<?");
        List<Object> args = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (channelPartyId != null) {
            sql.append(" AND channel_party_id=?");
            args.add(channelPartyId);
        }
        BigDecimal value = jdbcTemplate.queryForObject(sql.toString(), BigDecimal.class, args.toArray());
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal rate(BigDecimal actual, BigDecimal target) {
        if (target == null || target.signum() == 0) {
            return null;
        }
        return actual.multiply(BigDecimal.valueOf(100)).divide(target, 1, RoundingMode.HALF_UP);
    }

    private void applyNames(List<AnnualTargetRespVO> targets) {
        Map<Long, String> userNames = new LinkedHashMap<>();
        targets.stream().map(AnnualTargetRespVO::getUserId).filter(Objects::nonNull).forEach(id -> userNames.put(id, null));
        if (!userNames.isEmpty()) {
            adminUserApi.getUserMap(userNames.keySet()).forEach((id, user) -> userNames.put(id, user.getNickname()));
        }
        Map<Long, String> channelNames = new LinkedHashMap<>();
        targets.stream().map(AnnualTargetRespVO::getChannelPartyId).filter(Objects::nonNull).forEach(id -> channelNames.put(id, null));
        if (!channelNames.isEmpty()) {
            String placeholders = String.join(",", channelNames.keySet().stream().map(id -> "?").toList());
            List<Object> args = new ArrayList<>(channelNames.keySet());
            args.add(ChannelTenantContext.tenantId());
            for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id, name FROM channel_party WHERE id IN (" + placeholders
                    + ") AND tenant_id=? AND deleted=0", args.toArray())) {
                channelNames.put(((Number) row.get("id")).longValue(), (String) row.get("name"));
            }
        }
        targets.forEach(vo -> {
            vo.setUserName(vo.getUserId() == null ? "全公司" : userNames.get(vo.getUserId()));
            vo.setChannelName(vo.getChannelPartyId() == null ? "不限渠道" : channelNames.get(vo.getChannelPartyId()));
        });
    }

    private static AnnualTargetRespVO target(Map<String, Object> row) {
        AnnualTargetRespVO vo = new AnnualTargetRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setYear(((Number) row.get("year")).intValue());
        vo.setUserId(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue());
        vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
        vo.setSignTarget(decimal(row.get("sign_target")));
        vo.setReceiptTarget(decimal(row.get("receipt_target")));
        vo.setDebtTarget(decimal(row.get("debt_target")));
        return vo;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
