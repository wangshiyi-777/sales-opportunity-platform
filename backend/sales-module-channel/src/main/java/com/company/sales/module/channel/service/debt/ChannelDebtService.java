package com.company.sales.module.channel.service.debt;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.*;

/**
 * 电信欠款：按项目三价算两项差额，加上电信还款，得出还欠多少。
 *
 * <ul>
 *   <li>成本价：商机上填写的优先，未填取最新确认报价的「我方成本」；</li>
 *   <li>约定价：商机上填写的优先，未填取最新确认报价的「给渠道结算价」；</li>
 *   <li>合同价：已签署（含已终止）本方合同的有效金额合计；</li>
 *   <li>开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价；</li>
 *   <li>正数计入欠款，负数单独列出、不与正数抵扣；电信还款只冲减欠款总额，不分摊到项目。</li>
 * </ul>
 * 计入范围：已赢单或已有已签本方合同的项目（丢单、仍在跟进的不计）。
 */
@Service
public class ChannelDebtService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<DebtProjectRespVO> projects() {
        businessGuard.requirePermission("channel:debt:query");
        String signedContract = "EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + " AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ")";
        String quoteCost = "(SELECT q.our_cost_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String quoteAgreed = "(SELECT q.channel_settlement_amount FROM channel_quote_version q WHERE q.opportunity_id=op.id AND q.tenant_id=op.tenant_id"
                + " AND q.deleted=0 AND q.status='confirmed' ORDER BY q.version_no DESC LIMIT 1)";
        String sql = "SELECT op.id, op.name, op.stage, op.lock_version, op.cost_price, op.agreed_price, op.primary_channel_party_id,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " " + quoteCost + " AS quote_cost, " + quoteAgreed + " AS quote_agreed,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " (SELECT SUM(" + CONTRACT_RECEIVED + ") FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS received_amount"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost'"
                + " AND (op.stage='won' OR " + signedContract + ") AND " + businessGuard.visibility("op", false)
                + " ORDER BY op.closed_time IS NULL, op.closed_time DESC, op.id DESC";
        List<DebtProjectRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId())) {
            result.add(project(row));
        }
        return result;
    }

    static DebtProjectRespVO project(Map<String, Object> row) {
        DebtProjectRespVO vo = new DebtProjectRespVO();
        vo.setOpportunityId(((Number) row.get("id")).longValue());
        vo.setOpportunityName((String) row.get("name"));
        vo.setStage((String) row.get("stage"));
        vo.setChannelPartyId(row.get("primary_channel_party_id") == null ? null : ((Number) row.get("primary_channel_party_id")).longValue());
        vo.setChannelName((String) row.get("channel_name"));
        vo.setLockVersion(row.get("lock_version") == null ? null : ((Number) row.get("lock_version")).intValue());
        BigDecimal cost = decimal(row.get("cost_price"));
        vo.setCostPriceSource(cost != null ? "opportunity" : null);
        if (cost == null && decimal(row.get("quote_cost")) != null) {
            cost = decimal(row.get("quote_cost"));
            vo.setCostPriceSource("quote");
        }
        BigDecimal agreed = decimal(row.get("agreed_price"));
        vo.setAgreedPriceSource(agreed != null ? "opportunity" : null);
        if (agreed == null && decimal(row.get("quote_agreed")) != null) {
            agreed = decimal(row.get("quote_agreed"));
            vo.setAgreedPriceSource("quote");
        }
        BigDecimal contract = decimal(row.get("contract_amount"));
        vo.setCostPrice(cost);
        vo.setAgreedPrice(agreed);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(decimal(row.get("received_amount")));
        vo.setCostGap(cost != null && agreed != null ? cost.subtract(agreed) : null);
        vo.setCollectionGap(agreed != null && contract != null ? agreed.subtract(contract) : null);
        List<String> missing = new ArrayList<>();
        if (cost == null) {
            missing.add("成本价");
        }
        if (agreed == null) {
            missing.add("约定价");
        }
        if (contract == null) {
            missing.add("本方合同未签");
        }
        vo.setMissing(missing.isEmpty() ? null : String.join("、", missing));
        return vo;
    }

    public DebtSummaryRespVO summary() {
        return summarize(projects(), repaidAmount());
    }

    /**
     * 单个渠道的欠款：只算主渠道为它的项目，减去登记到它名下的还款。
     *
     * @param channelPartyId 渠道主体编号；0 表示未指定渠道
     */
    public DebtSummaryRespVO summary(Long channelPartyId) {
        if (channelPartyId == null) {
            return summary();
        }
        return byChannel().stream().filter(item -> channelPartyId.equals(item.getChannelPartyId())).findFirst()
                .orElseGet(() -> {
                    DebtSummaryRespVO empty = summarize(List.of(), BigDecimal.ZERO);
                    empty.setChannelPartyId(channelPartyId);
                    return empty;
                });
    }

    public List<DebtProjectRespVO> projects(Long channelPartyId) {
        List<DebtProjectRespVO> all = projects();
        if (channelPartyId == null) {
            return all;
        }
        return all.stream().filter(project -> channelPartyId.equals(channelKey(project.getChannelPartyId()))).toList();
    }

    /** 按渠道汇总：项目按主渠道归属，还款按登记的渠道冲减；未指定渠道的单独一行（编号 0） */
    public List<DebtSummaryRespVO> byChannel() {
        List<DebtProjectRespVO> all = projects();
        Map<Long, List<DebtProjectRespVO>> grouped = new java.util.LinkedHashMap<>();
        Map<Long, String> names = new java.util.HashMap<>();
        for (DebtProjectRespVO project : all) {
            Long key = channelKey(project.getChannelPartyId());
            grouped.computeIfAbsent(key, k -> new ArrayList<>()).add(project);
            names.putIfAbsent(key, project.getChannelName());
        }
        Map<Long, BigDecimal> repaid = new java.util.HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT r.channel_party_id, p.name, SUM(r.amount) AS amount"
                + " FROM channel_debt_repayment r LEFT JOIN channel_party p ON p.id=r.channel_party_id AND p.tenant_id=r.tenant_id"
                + " WHERE r.tenant_id=? AND r.deleted=0 GROUP BY r.channel_party_id, p.name", ChannelTenantContext.tenantId())) {
            Long key = channelKey(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            repaid.merge(key, decimal(row.get("amount")), BigDecimal::add);
            grouped.computeIfAbsent(key, k -> new ArrayList<>());
            names.putIfAbsent(key, (String) row.get("name"));
        }
        List<DebtSummaryRespVO> result = new ArrayList<>();
        grouped.forEach((key, projects) -> {
            DebtSummaryRespVO vo = summarize(projects, repaid.getOrDefault(key, BigDecimal.ZERO));
            vo.setChannelPartyId(key);
            vo.setChannelName(key == 0L ? "未指定渠道" : StrUtil.blankToDefault(names.get(key), "渠道 " + key));
            result.add(vo);
        });
        result.sort((a, b) -> b.getOutstandingAmount().compareTo(a.getOutstandingAmount()));
        return result;
    }

    private static Long channelKey(Long channelPartyId) {
        return channelPartyId == null ? 0L : channelPartyId;
    }

    static DebtSummaryRespVO summarize(List<DebtProjectRespVO> projects, BigDecimal repaid) {
        DebtSummaryRespVO vo = new DebtSummaryRespVO();
        BigDecimal costGap = BigDecimal.ZERO;
        BigDecimal costNegative = BigDecimal.ZERO;
        BigDecimal collectionGap = BigDecimal.ZERO;
        BigDecimal collectionNegative = BigDecimal.ZERO;
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        int costCount = 0;
        int collectionCount = 0;
        int missing = 0;
        for (DebtProjectRespVO project : projects) {
            if (project.getCostGap() != null) {
                if (project.getCostGap().signum() > 0) {
                    costGap = costGap.add(project.getCostGap());
                    costCount++;
                } else {
                    costNegative = costNegative.add(project.getCostGap());
                }
            }
            if (project.getCollectionGap() != null) {
                if (project.getCollectionGap().signum() > 0) {
                    collectionGap = collectionGap.add(project.getCollectionGap());
                    collectionCount++;
                } else {
                    collectionNegative = collectionNegative.add(project.getCollectionGap());
                }
            }
            if (project.getCostPrice() == null || project.getAgreedPrice() == null) {
                missing++;
            }
            if (project.getContractAmount() != null) {
                contract = contract.add(project.getContractAmount());
            }
            if (project.getReceivedAmount() != null) {
                received = received.add(project.getReceivedAmount());
            }
        }
        BigDecimal owed = costGap.add(collectionGap);
        BigDecimal paid = repaid == null ? BigDecimal.ZERO : repaid;
        vo.setProjectCount(projects.size());
        vo.setCostGapAmount(costGap);
        vo.setCostGapCount(costCount);
        vo.setCollectionGapAmount(collectionGap);
        vo.setCollectionGapCount(collectionCount);
        vo.setOwedAmount(owed);
        vo.setRepaidAmount(paid);
        vo.setOutstandingAmount(owed.subtract(paid));
        vo.setCostGapNegativeAmount(costNegative);
        vo.setCollectionGapNegativeAmount(collectionNegative);
        vo.setMissingCount(missing);
        vo.setContractAmount(contract);
        vo.setReceivedAmount(received);
        vo.setUnreceivedAmount(contract.subtract(received).max(BigDecimal.ZERO));
        return vo;
    }

    // ============================== 还款 ==============================

    public List<DebtRepaymentRespVO> repayments() {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT r.id, r.channel_party_id, p.name AS party_name, r.amount, r.repaid_date, r.remark, r.creator,"
                        + " r.create_time FROM channel_debt_repayment r LEFT JOIN channel_party p ON p.id=r.channel_party_id"
                        + " AND p.tenant_id=r.tenant_id WHERE r.tenant_id=? AND r.deleted=0 ORDER BY r.repaid_date DESC, r.id DESC",
                (rs, index) -> {
                    DebtRepaymentRespVO vo = new DebtRepaymentRespVO();
                    vo.setId(rs.getLong("id"));
                    long party = rs.getLong("channel_party_id");
                    vo.setChannelPartyId(rs.wasNull() ? null : party);
                    vo.setChannelPartyName(rs.getString("party_name"));
                    vo.setAmount(rs.getBigDecimal("amount"));
                    Date date = rs.getDate("repaid_date");
                    vo.setRepaidDate(date == null ? null : date.toLocalDate());
                    vo.setRemark(rs.getString("remark"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createRepayment(DebtRepaymentSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.amount(request.getAmount(), true);
        Long tenant = ChannelTenantContext.tenantId();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "debt-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_debt_repayment WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        if (request.getChannelPartyId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getChannelPartyId(), tenant);
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
        String actor = businessGuard.actor().toString();
        LocalDate date = request.getRepaidDate() == null ? LocalDate.now() : request.getRepaidDate();
        jdbcTemplate.update("INSERT INTO channel_debt_repayment(channel_party_id, amount, repaid_date, request_key, remark, creator, updater,"
                        + " tenant_id) VALUES(?,?,?,?,?,?,?,?)", request.getChannelPartyId(), request.getAmount(), Date.valueOf(date), key,
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), actor, actor, tenant);
        return jdbcTemplate.queryForObject("SELECT id FROM channel_debt_repayment WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
    }

    public void deleteRepayment(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        int updated = jdbcTemplate.update("UPDATE channel_debt_repayment SET deleted=1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private BigDecimal repaidAmount() {
        BigDecimal value = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0",
                BigDecimal.class, ChannelTenantContext.tenantId());
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
