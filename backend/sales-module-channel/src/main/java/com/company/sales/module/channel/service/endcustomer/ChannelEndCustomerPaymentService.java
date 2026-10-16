package com.company.sales.module.channel.service.endcustomer;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.endcustomer.vo.EndCustomerPaymentRespVO;
import com.company.sales.module.channel.controller.admin.endcustomer.vo.EndCustomerPaymentSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 最终客户回款追踪：记录最终客户已付款，用于判断「客户已付但我们未收全」的重点项目。
 */
@Service
public class ChannelEndCustomerPaymentService {

    private static final Set<String> SOURCES = Set.of("telecom", "public", "customer");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<EndCustomerPaymentRespVO> list(Long opportunityId) {
        businessGuard.requirePermission("channel:debt:query");
        StringBuilder sql = new StringBuilder("SELECT e.*, op.name AS opportunity_name FROM channel_end_customer_payment e"
                + " LEFT JOIN channel_opportunity op ON op.id=e.opportunity_id AND op.tenant_id=e.tenant_id"
                + " WHERE e.tenant_id=? AND e.deleted=0");
        java.util.List<Object> args = new java.util.ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (opportunityId != null) {
            sql.append(" AND e.opportunity_id=?");
            args.add(opportunityId);
        }
        sql.append(" ORDER BY e.pay_date DESC,e.id DESC");
        return jdbcTemplate.query(sql.toString(), (rs, index) -> {
            EndCustomerPaymentRespVO vo = new EndCustomerPaymentRespVO();
            vo.setId(rs.getLong("id"));
            vo.setOpportunityId(rs.getLong("opportunity_id"));
            vo.setOpportunityName(rs.getString("opportunity_name"));
            Date date = rs.getDate("pay_date");
            vo.setPayDate(date == null ? null : date.toLocalDate());
            vo.setAmount(rs.getBigDecimal("amount"));
            vo.setSource(rs.getString("source"));
            vo.setRemark(rs.getString("remark"));
            vo.setFileIds(rs.getString("file_ids"));
            vo.setCreator(rs.getString("creator"));
            Timestamp created = rs.getTimestamp("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }, args.toArray());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(EndCustomerPaymentSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        if (!SOURCES.contains(request.getSource())) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.amount(request.getAmount(), true);
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        Long tenant = ChannelTenantContext.tenantId();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "ecp-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> exists = jdbcTemplate.queryForList("SELECT id FROM channel_end_customer_payment WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        if (!exists.isEmpty()) {
            return exists.get(0);
        }
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_end_customer_payment(opportunity_id,pay_date,amount,source,remark,file_ids,"
                        + "request_key,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), Date.valueOf(request.getPayDate()), request.getAmount(), request.getSource(),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), StrUtil.trimToNull(request.getFileIds()),
                key, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_end_customer_payment WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        businessGuard.record(request.getOpportunityId(), "end_customer_payment", id, "create", null, null, "登记最终客户回款");
        return id;
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:debt:create");
        int updated = jdbcTemplate.update("UPDATE channel_end_customer_payment SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }
}
