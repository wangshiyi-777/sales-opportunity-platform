package com.company.sales.module.channel.service.finance;

import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 财务单证（到账 / 应收计划 / 核销 / 合同调整）读取的门槛与单据关系校验（F-12）。
 *
 * <p>这四类查询原来只挂各自的 :query 权限、且不做关系脱敏，商务兼实施 / 纯交付角色
 * 也能读到同事单的金额。这里统一：
 * <ol>
 *   <li>要求 {@code channel:finance:contract}（财务经办门槛；总控、财务、以及**同时兼任合同经办**的商务等都会持有此码）；</li>
 *   <li>按「这一单」的关系拒绝纯交付协助（DELIVERY_ONLY）读取，避免跨单串信息。</li>
 * </ol>
 */
@Component
public class ChannelFinanceReadGuard {

    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelAccessContext accessContext;
    @Resource
    private JdbcTemplate jdbcTemplate;

    /**
     * 在「只看商务或纯财务」视图下执行分页/导出查询：让数据库按同一谓词算 total（P1#3）。
     * 关系过滤下推 SQL，消除内存裁剪导致的分页错位与 N 次 relation 查询。
     */
    public <T> T withFinanceReadScope(java.util.function.Supplier<T> action) {
        return businessGuard.withFinanceReadScope(action);
    }

    /**
     * 列表/导出逐行可读：本行商机关系不是 DELIVERY_ONLY（纯交付协助不得读财务单金额）。
     * opportunityId 为空（孤儿行）时按不可读处理，宁可少给也不串单。
     */
    public boolean isRowReadable(Long opportunityId) {
        if (opportunityId == null) {
            return false;
        }
        return accessContext.relation(opportunityId, businessGuard.actor())
                != ChannelAccessContext.Relation.DELIVERY_ONLY;
    }

    /**
     * 批量判定「这些合同是否可读」（所属商机关系非 DELIVERY_ONLY）。
     * 一次解析 contractId→opportunityId，并对去重后的商机逐个判关系（同一商机只算一次），
     * 避免列表每行各打一遍关系 SQL。
     *
     * @return 可读合同编号集合
     */
    public java.util.Set<Long> readableContractIds(java.util.Collection<Long> contractIds) {
        if (contractIds == null || contractIds.isEmpty()) {
            return java.util.Set.of();
        }
        java.util.List<Long> distinct = contractIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return java.util.Set.of();
        }
        String in = distinct.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        java.util.List<java.util.Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, opportunity_id FROM channel_contract WHERE tenant_id=? AND deleted=0 AND id IN (" + in + ")",
                ChannelTenantContext.tenantId());
        java.util.Map<Long, Long> contractToOpp = new java.util.HashMap<>();
        java.util.Set<Long> opportunities = new java.util.HashSet<>();
        for (java.util.Map<String, Object> row : rows) {
            Long contractId = ((Number) row.get("id")).longValue();
            Long oppId = row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue();
            contractToOpp.put(contractId, oppId);
            if (oppId != null) {
                opportunities.add(oppId);
            }
        }
        java.util.Map<Long, Boolean> readableOpp = new java.util.HashMap<>();
        for (Long oppId : opportunities) {
            readableOpp.put(oppId, isRowReadable(oppId));
        }
        java.util.Set<Long> result = new java.util.HashSet<>();
        contractToOpp.forEach((contractId, oppId) -> {
            if (oppId != null && Boolean.TRUE.equals(readableOpp.get(oppId))) {
                result.add(contractId);
            }
        });
        return result;
    }

    /** 批量判定「这些到账是否可读」（所属商机关系非 DELIVERY_ONLY）。 */
    public java.util.Set<Long> readableReceiptIds(java.util.Collection<Long> receiptIds) {
        if (receiptIds == null || receiptIds.isEmpty()) {
            return java.util.Set.of();
        }
        java.util.List<Long> distinct = receiptIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (distinct.isEmpty()) {
            return java.util.Set.of();
        }
        String in = distinct.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        java.util.List<java.util.Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, opportunity_id FROM channel_receipt WHERE tenant_id=? AND deleted=0 AND id IN (" + in + ")",
                ChannelTenantContext.tenantId());
        java.util.Map<Long, Long> receiptToOpp = new java.util.HashMap<>();
        java.util.Set<Long> opportunities = new java.util.HashSet<>();
        for (java.util.Map<String, Object> row : rows) {
            Long receiptId = ((Number) row.get("id")).longValue();
            Long oppId = row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue();
            receiptToOpp.put(receiptId, oppId);
            if (oppId != null) {
                opportunities.add(oppId);
            }
        }
        java.util.Map<Long, Boolean> readableOpp = new java.util.HashMap<>();
        for (Long oppId : opportunities) {
            readableOpp.put(oppId, isRowReadable(oppId));
        }
        java.util.Set<Long> result = new java.util.HashSet<>();
        receiptToOpp.forEach((receiptId, oppId) -> {
            if (oppId != null && Boolean.TRUE.equals(readableOpp.get(oppId))) {
                result.add(receiptId);
            }
        });
        return result;
    }

    /** 查询门槛：合同经办能力 + 对相关商机不是纯交付协助。oppId 为空时只校验能力门槛。 */
    public void requireRead(Long opportunityId) {
        businessGuard.requirePermission("channel:finance:contract");
        if (opportunityId == null) {
            return;
        }
        if (accessContext.relation(opportunityId, businessGuard.actor())
                == ChannelAccessContext.Relation.DELIVERY_ONLY) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    /** 按合同编号取所属商机并校验读权限（合同不存在则按未找到处理）。 */
    public Long requireReadByContract(Long contractId) {
        if (contractId == null) {
            throw exception(INVALID_REFERENCE);
        }
        Long opportunityId = jdbcTemplate.queryForList(
                "SELECT opportunity_id FROM channel_contract WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, contractId, ChannelTenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> exception(INVALID_REFERENCE));
        requireRead(opportunityId);
        return opportunityId;
    }

    /** 按「渠道到账」编号取所属商机并校验读权限（到账不存在则按未找到处理）。 */
    public Long requireReadByReceipt(Long receiptId) {
        if (receiptId == null) {
            throw exception(INVALID_REFERENCE);
        }
        Long opportunityId = jdbcTemplate.queryForList(
                "SELECT opportunity_id FROM channel_receipt WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, receiptId, ChannelTenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> exception(INVALID_REFERENCE));
        requireRead(opportunityId);
        return opportunityId;
    }

    /** 按「应收计划」编号取所属商机并校验读权限（计划不存在则按未找到处理）。 */
    public Long requireReadByPlan(Long planId) {
        if (planId == null) {
            throw exception(INVALID_REFERENCE);
        }
        Long opportunityId = jdbcTemplate.queryForList(
                "SELECT c.opportunity_id FROM channel_receivable_plan p"
                        + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                        + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0",
                Long.class, planId, ChannelTenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> exception(INVALID_REFERENCE));
        requireRead(opportunityId);
        return opportunityId;
    }
}
