package com.company.sales.module.channel.service.partyrule;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleRespVO;
import com.company.sales.module.channel.controller.admin.partyrule.vo.PartyRuleSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 合作底线规则：渠道或全局的接单底线，触线只提示不拦截。
 */
@Service
public class ChannelPartyRuleService {

    private static final Set<String> TYPES = Set.of("agreed_cost_floor", "contract_agreed_floor", "party_debt_cap", "project_gap_cap");
    private static final Map<String, String> LABELS = Map.of(
            "agreed_cost_floor", "约定价/成本价下限",
            "contract_agreed_floor", "合同价/约定价下限",
            "party_debt_cap", "单渠道欠款上限",
            "project_gap_cap", "单项目差额上限");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<PartyRuleRespVO> list(Long channelPartyId) {
        businessGuard.requirePermission("channel:party-rule:query");
        StringBuilder sql = new StringBuilder("SELECT r.*, p.name AS channel_name FROM channel_party_rule r"
                + " LEFT JOIN channel_party p ON p.id=r.channel_party_id AND p.tenant_id=r.tenant_id"
                + " WHERE r.tenant_id=? AND r.deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (channelPartyId != null) {
            sql.append(" AND (r.channel_party_id=? OR r.channel_party_id IS NULL)");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY r.channel_party_id IS NULL DESC, r.id DESC");
        List<PartyRuleRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            PartyRuleRespVO vo = new PartyRuleRespVO();
            vo.setId(((Number) row.get("id")).longValue());
            vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            vo.setChannelName((String) row.get("channel_name"));
            vo.setRuleType((String) row.get("rule_type"));
            vo.setRuleLabel(LABELS.getOrDefault(vo.getRuleType(), vo.getRuleType()));
            vo.setThreshold(decimal(row.get("threshold")));
            vo.setEnabled(bit(row.get("enabled")));
            vo.setRemark((String) row.get("remark"));
            result.add(vo);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(PartyRuleSaveReqVO request) {
        businessGuard.requirePermission("channel:party-rule:create");
        validate(request);
        String actor = businessGuard.actor().toString();
        return com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_party_rule(channel_party_id,rule_type,threshold,enabled,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?)",
                request.getChannelPartyId(), request.getRuleType(), request.getThreshold(),
                request.getEnabled() == null || request.getEnabled(), StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490),
                actor, actor, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(PartyRuleSaveReqVO request) {
        businessGuard.requirePermission("channel:party-rule:update");
        if (request.getId() == null) {
            throw exception(INVALID_REFERENCE);
        }
        validate(request);
        int updated = jdbcTemplate.update("UPDATE channel_party_rule SET channel_party_id=?,rule_type=?,threshold=?,enabled=?,remark=?,updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                request.getChannelPartyId(), request.getRuleType(), request.getThreshold(),
                request.getEnabled() == null || request.getEnabled(), StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490),
                businessGuard.actor().toString(), request.getId(), ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:party-rule:delete");
        int updated = jdbcTemplate.update("UPDATE channel_party_rule SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private void validate(PartyRuleSaveReqVO request) {
        if (!TYPES.contains(request.getRuleType())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getThreshold() == null || request.getThreshold().signum() < 0) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getChannelPartyId() != null) {
            Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getChannelPartyId(), ChannelTenantContext.tenantId());
            if (count == null || count == 0) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }

    /**
     * 按渠道（含全局）规则检查一笔接单，返回触线提示；只提示不拦截。
     *
     * @param channelPartyId      渠道主体，可空
     * @param costPrice           成本价，可空
     * @param agreedPrice         约定价，可空
     * @param contractAmount      合同价（预计或实际），可空
     * @param projectGap          单项目差额（正数部分），可空
     * @param afterChannelDebt    接单后该渠道欠款，可空
     */
    public List<String> evaluate(Long channelPartyId, BigDecimal costPrice, BigDecimal agreedPrice, BigDecimal contractAmount,
                                 BigDecimal projectGap, BigDecimal afterChannelDebt) {
        List<String> warnings = new ArrayList<>();
        List<PartyRuleRespVO> rules = list(channelPartyId).stream().filter(PartyRuleRespVO::getEnabled).toList();
        for (PartyRuleRespVO rule : rules) {
            BigDecimal threshold = rule.getThreshold();
            switch (rule.getRuleType()) {
                case "agreed_cost_floor" -> {
                    if (positive(costPrice) && agreedPrice != null) {
                        BigDecimal ratio = agreedPrice.divide(costPrice, 6, RoundingMode.HALF_UP);
                        if (ratio.compareTo(threshold) < 0) {
                            warnings.add("约定价/成本价 " + percent(ratio) + " 低于底线 " + percent(threshold)
                                    + "（" + rule.getRuleLabel() + "）");
                        }
                    }
                }
                case "contract_agreed_floor" -> {
                    if (positive(agreedPrice) && contractAmount != null) {
                        BigDecimal ratio = contractAmount.divide(agreedPrice, 6, RoundingMode.HALF_UP);
                        if (ratio.compareTo(threshold) < 0) {
                            warnings.add("合同价/约定价 " + percent(ratio) + " 低于底线 " + percent(threshold)
                                    + "（" + rule.getRuleLabel() + "）");
                        }
                    }
                }
                case "project_gap_cap" -> {
                    if (projectGap != null && projectGap.compareTo(threshold) > 0) {
                        warnings.add("单项目差额 " + projectGap.toPlainString() + " 超过上限 " + threshold.toPlainString()
                                + "（" + rule.getRuleLabel() + "）");
                    }
                }
                case "party_debt_cap" -> {
                    if (afterChannelDebt != null && afterChannelDebt.compareTo(threshold) > 0) {
                        // 老板看的是万元，这里也按万元说，别两个数差四个数量级
                        warnings.add("接单后该渠道还欠 " + amountWan(afterChannelDebt)
                                + " 超过这类单子的上限 " + amountWan(threshold) + "（" + rule.getRuleLabel() + "）");
                    }
                }
                default -> {
                }
            }
        }
        return warnings;
    }

    private static boolean positive(BigDecimal value) {
        return value != null && value.signum() > 0;
    }

    /** 金额按万元口径说（与全站展示一致）；不足 1 万保留整数元，避免出现「0.05 万」 */
    private static String amountWan(BigDecimal amount) {
        BigDecimal wan = amount.divide(BigDecimal.valueOf(10000), 2, RoundingMode.HALF_UP).stripTrailingZeros();
        return wan.abs().compareTo(BigDecimal.ONE) < 0 ? amount.setScale(0, RoundingMode.HALF_UP).toPlainString() + " 元"
                : wan.toPlainString() + " 万元";
    }

    private static String percent(BigDecimal ratio) {        return ratio.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP).toPlainString() + "%";
    }

    /** MySQL bit(1) 通过 JDBC 返回 Boolean，其它场景可能是 Number */
    private static boolean bit(Object value) {
        if (value instanceof Boolean bool) {
            return bool;
        }
        return value instanceof Number number && number.intValue() != 0;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
