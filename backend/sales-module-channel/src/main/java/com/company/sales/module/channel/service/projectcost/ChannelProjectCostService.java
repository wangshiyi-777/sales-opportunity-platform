package com.company.sales.module.channel.service.projectcost;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostRespVO;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostSaveReqVO;
import com.company.sales.module.channel.controller.admin.projectcost.vo.ProjectCostSummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;

/**
 * 项目实际成本与真实毛利：人工（人天 × 单价）、外包、采购、差旅、其他。
 * 预计毛利 = 有效合同额 − 实际成本合计。
 */
@Service
public class ChannelProjectCostService {

    private static final Set<String> TYPES = Set.of("labor", "outsource", "purchase", "travel", "other");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<ProjectCostRespVO> list(Long opportunityId) {
        businessGuard.requirePermission("channel:finance:cost-accounting");
        StringBuilder sql = new StringBuilder("SELECT c.*, op.name AS opportunity_name FROM channel_project_cost c"
                + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND op.deleted=0 AND " + businessGuard.visibility("op", false));
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        if (!secret) {
            sql.append(" AND c.cost_type<>'labor'");
        }
        java.util.List<Object> args = new java.util.ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (opportunityId != null) {
            sql.append(" AND c.opportunity_id=?");
            args.add(opportunityId);
        }
        sql.append(" ORDER BY c.occurred_date DESC,c.id DESC");
        return jdbcTemplate.query(sql.toString(), (rs, index) -> {
            ProjectCostRespVO vo = new ProjectCostRespVO();
            vo.setId(rs.getLong("id"));
            vo.setOpportunityId(rs.getLong("opportunity_id"));
            vo.setOpportunityName(rs.getString("opportunity_name"));
            vo.setCostType(rs.getString("cost_type"));
            vo.setAmount(rs.getBigDecimal("amount"));
            if (secret) {
                vo.setManDays(rs.getBigDecimal("man_days"));
                vo.setUnitPrice(rs.getBigDecimal("unit_price"));
            }
            Date date = rs.getDate("occurred_date");
            vo.setOccurredDate(date == null ? null : date.toLocalDate());
            vo.setPayee(rs.getString("payee"));
            vo.setRemark(rs.getString("remark"));
            vo.setFileIds(rs.getString("file_ids"));
            vo.setCreator(rs.getString("creator"));
            Timestamp created = rs.getTimestamp("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }, args.toArray());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(ProjectCostSaveReqVO request) {
        businessGuard.requirePermission("channel:finance:cost-accounting");
        if (!TYPES.contains(request.getCostType())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if ("labor".equals(request.getCostType()) || request.getManDays() != null || request.getUnitPrice() != null) {
            businessGuard.requirePermission("channel:finance:secret");
        }
        businessGuard.lockOpportunity(request.getOpportunityId());
        businessGuard.attachments(request.getFileIds());
        BigDecimal amount = request.getAmount();
        if (amount == null && request.getManDays() != null && request.getUnitPrice() != null) {
            amount = request.getManDays().multiply(request.getUnitPrice());
        }
        if (amount == null || amount.signum() < 0) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "cost-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> exists = jdbcTemplate.queryForList("SELECT id FROM channel_project_cost WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        if (!exists.isEmpty()) {
            return exists.get(0);
        }
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_project_cost(opportunity_id,cost_type,amount,man_days,unit_price,occurred_date,payee,"
                        + "remark,file_ids,request_key,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), request.getCostType(), amount, request.getManDays(), request.getUnitPrice(),
                Date.valueOf(request.getOccurredDate() == null ? LocalDate.now() : request.getOccurredDate()),
                StrUtil.maxLength(StrUtil.trimToNull(request.getPayee()), 190),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), StrUtil.trimToNull(request.getFileIds()),
                key, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_project_cost WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        businessGuard.record(request.getOpportunityId(), "cost", id, "create", null, null, "登记实际成本");
        return id;
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        businessGuard.requirePermission("channel:finance:cost-accounting");
        var cost = jdbcTemplate.queryForList("SELECT opportunity_id,cost_type FROM channel_project_cost WHERE id=? AND tenant_id=? AND deleted=0",
                id, ChannelTenantContext.tenantId()).stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
        if ("labor".equals(cost.get("cost_type"))) {
            businessGuard.requirePermission("channel:finance:secret");
        }
        businessGuard.lockOpportunity(((Number) cost.get("opportunity_id")).longValue());
        int updated = jdbcTemplate.update("UPDATE channel_project_cost SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public ProjectCostSummaryRespVO summary(Long opportunityId) {
        businessGuard.requirePermission("channel:finance:cost-accounting");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();
        ProjectCostSummaryRespVO vo = new ProjectCostSummaryRespVO();
        vo.setOpportunityId(opportunityId);
        BigDecimal cost = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_project_cost"
                + " WHERE tenant_id=? AND deleted=0 AND opportunity_id=?"
                + (businessGuard.hasPermission("channel:finance:secret") ? "" : " AND cost_type<>'labor'"),
                BigDecimal.class, tenant, opportunityId);
        vo.setCostAmount(cost == null ? BigDecimal.ZERO : cost);
        String own = "c.opportunity_id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND " + SIGNED;
        BigDecimal contract = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c WHERE " + own,
                BigDecimal.class, opportunityId, tenant);
        BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(" + CONTRACT_RECEIVED + "),0) FROM channel_contract c WHERE " + own,
                BigDecimal.class, opportunityId, tenant);
        vo.setContractAmount(contract == null ? BigDecimal.ZERO : contract);
        vo.setReceivedAmount(received == null ? BigDecimal.ZERO : received);
        vo.setGrossProfit(vo.getContractAmount().subtract(vo.getCostAmount()));
        return vo;
    }
}
