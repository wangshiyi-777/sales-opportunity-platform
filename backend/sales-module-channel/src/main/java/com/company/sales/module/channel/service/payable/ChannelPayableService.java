package com.company.sales.module.channel.service.payable;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableRespVO;
import com.company.sales.module.channel.controller.admin.payable.vo.PayableSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 背靠背应付：外包/供应商应付款，与对应项目收款关联，回款后提醒付款。
 */
@Service
public class ChannelPayableService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<PayableRespVO> list(String status) {
        businessGuard.requirePermission("channel:payable:query");
        StringBuilder sql = new StringBuilder("SELECT p.*, op.name AS opportunity_name, c.name AS contract_name FROM channel_payable p"
                + " JOIN channel_opportunity op ON op.id=p.opportunity_id AND op.tenant_id=p.tenant_id"
                + " LEFT JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                + " WHERE p.tenant_id=? AND p.deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (status != null && !status.isBlank()) {
            sql.append(" AND p.status=?");
            args.add(status);
        }
        sql.append(" ORDER BY p.status='paid', p.due_date IS NULL, p.due_date, p.id DESC");
        List<PayableRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(payable(row));
        }
        fillReceived(result);
        return result;
    }

    /** 回款已到：关联商机已确认回款 >= 应付金额的待付记录 */
    public List<PayableRespVO> due() {
        businessGuard.requirePermission("channel:payable:query");
        List<PayableRespVO> result = new ArrayList<>();
        for (PayableRespVO payable : list(null)) {
            if ("open".equals(payable.getStatus()) && Boolean.TRUE.equals(payable.getCovered())) {
                result.add(payable);
            }
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(PayableSaveReqVO request) {
        businessGuard.requirePermission("channel:payable:query");
        validate(request, null);
        String actor = businessGuard.actor().toString();
        String status = normalizeStatus(request.getStatus());
        jdbcTemplate.update("INSERT INTO channel_payable(opportunity_id,contract_id,payee,amount,due_date,status,paid_date,remark,"
                        + "creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), request.getContractId(), StrUtil.maxLength(request.getPayee().trim(), 190),
                request.getAmount(), toDate(request.getDueDate()), status, toDate(paidDate(request, status)),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), actor, actor, ChannelTenantContext.tenantId());
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(PayableSaveReqVO request) {
        businessGuard.requirePermission("channel:payable:query");
        if (request.getId() == null) {
            throw exception(INVALID_REFERENCE);
        }
        validate(request, request.getId());
        String status = normalizeStatus(request.getStatus());
        int updated = jdbcTemplate.update("UPDATE channel_payable SET opportunity_id=?,contract_id=?,payee=?,amount=?,due_date=?,"
                        + "status=?,paid_date=?,remark=?,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                request.getOpportunityId(), request.getContractId(), StrUtil.maxLength(request.getPayee().trim(), 190),
                request.getAmount(), toDate(request.getDueDate()), status, toDate(paidDate(request, status)),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), businessGuard.actor().toString(),
                request.getId(), ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:payable:query");
        int updated = jdbcTemplate.update("UPDATE channel_payable SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private void validate(PayableSaveReqVO request, Long id) {
        if (request.getAmount() == null || request.getAmount().signum() < 0) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "应付金额不能为负");
        }
        businessGuard.requireOpportunity(request.getOpportunityId(), false);
        if (request.getContractId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_contract WHERE id=? AND opportunity_id=?"
                            + " AND tenant_id=? AND deleted=0",
                    Integer.class, request.getContractId(), request.getOpportunityId(), ChannelTenantContext.tenantId());
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "open";
        }
        if (!List.of("open", "paid").contains(status)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "状态只能是待付或已付");
        }
        return status;
    }

    private static LocalDate paidDate(PayableSaveReqVO request, String status) {
        if (!"paid".equals(status)) {
            return null;
        }
        return request.getPaidDate() == null ? LocalDate.now() : request.getPaidDate();
    }

    private void fillReceived(List<PayableRespVO> payables) {
        Map<Long, BigDecimal> received = new LinkedHashMap<>();
        for (PayableRespVO payable : payables) {
            received.computeIfAbsent(payable.getOpportunityId(), id -> jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(amount),0) FROM channel_receipt WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                            + " AND status='confirmed'", BigDecimal.class, id, ChannelTenantContext.tenantId()));
        }
        for (PayableRespVO payable : payables) {
            BigDecimal amount = received.getOrDefault(payable.getOpportunityId(), BigDecimal.ZERO);
            payable.setReceivedAmount(amount);
            payable.setCovered(amount.compareTo(payable.getAmount()) >= 0);
        }
    }

    private static PayableRespVO payable(Map<String, Object> row) {
        PayableRespVO vo = new PayableRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        vo.setContractId(row.get("contract_id") == null ? null : ((Number) row.get("contract_id")).longValue());
        vo.setContractName((String) row.get("contract_name"));
        vo.setPayee((String) row.get("payee"));
        vo.setAmount(decimal(row.get("amount")));
        vo.setDueDate(toLocalDate(row.get("due_date")));
        vo.setStatus((String) row.get("status"));
        vo.setPaidDate(toLocalDate(row.get("paid_date")));
        vo.setRemark((String) row.get("remark"));
        return vo;
    }

    private static Date toDate(LocalDate date) {
        return date == null ? null : Date.valueOf(date);
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDate local) {
            return local;
        }
        return null;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
