package com.company.sales.module.channel.service.commission;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.commission.vo.CommissionRuleRespVO;
import com.company.sales.module.channel.controller.admin.commission.vo.CommissionRuleSaveReqVO;
import com.company.sales.module.channel.controller.admin.commission.vo.PerformanceSummaryRespVO;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 个人业绩与提成：业绩按商机负责人（{@code opportunity.owner_user_id}）统计，
 * 回款取已确认到账、合同额取已签本方合同有效金额；提成 = 规则比例 × 基数。
 */
@Service
public class ChannelCommissionService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private AdminUserApi adminUserApi;

    // ============================== 提成规则 ==============================

    public List<CommissionRuleRespVO> listRules() {
        businessGuard.requirePermission("channel:commission-rule:query");
        List<CommissionRuleRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT * FROM channel_commission_rule"
                + " WHERE tenant_id=? AND deleted=0 ORDER BY user_id IS NULL DESC, id DESC", ChannelTenantContext.tenantId())) {
            result.add(rule(row));
        }
        Map<Long, String> names = new LinkedHashMap<>();
        result.stream().map(CommissionRuleRespVO::getUserId).filter(Objects::nonNull).forEach(id -> names.put(id, null));
        if (!names.isEmpty()) {
            adminUserApi.getUserMap(names.keySet()).forEach((id, user) -> names.put(id, user.getNickname()));
        }
        result.forEach(vo -> vo.setUserName(vo.getUserId() == null ? "默认规则" : names.get(vo.getUserId())));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createRule(CommissionRuleSaveReqVO request) {
        businessGuard.requirePermission("channel:commission-rule:create");
        validate(request);
        String actor = businessGuard.actor().toString();
        return com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_commission_rule(user_id,rate,base,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?)",
                request.getUserId(), request.getRate(), request.getBase(),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), actor, actor, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRule(CommissionRuleSaveReqVO request) {
        businessGuard.requirePermission("channel:commission-rule:update");
        if (request.getId() == null) {
            throw exception(INVALID_REFERENCE);
        }
        validate(request);
        int updated = jdbcTemplate.update("UPDATE channel_commission_rule SET user_id=?,rate=?,base=?,remark=?,updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                request.getUserId(), request.getRate(), request.getBase(),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), businessGuard.actor().toString(),
                request.getId(), ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void deleteRule(Long id) {
        businessGuard.requirePermission("channel:commission-rule:delete");
        int updated = jdbcTemplate.update("UPDATE channel_commission_rule SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private void validate(CommissionRuleSaveReqVO request) {
        if (!List.of("receipt", "contract").contains(request.getBase())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "提成基数只能是回款额或合同额");
        }
        if (request.getRate() == null || request.getRate().signum() < 0 || request.getRate().compareTo(BigDecimal.ONE) > 0) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "提成比例应在 0 到 100% 之间");
        }
        if (request.getUserId() != null) {
            adminUserApi.validateUser(request.getUserId());
        }
    }

    // ============================== 业绩 ==============================

    /**
     * 个人业绩汇总。
     *
     * @param userId 只看某个用户；为空看全部有业绩或配置了规则的用户
     * @param year   统计年度；为空取当前年
     */
    public List<PerformanceSummaryRespVO> performanceSummary(Long userId, Integer year) {
        businessGuard.requirePermission("channel:performance:query");
        // R4-09：仅持 secret 底账权限的总控可看全员业绩；其他人只能看自己（防止未来下放后越权查看同事业绩）
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            Long self = businessGuard.actor();
            if (userId != null && !userId.equals(self)) {
                throw exception(BUSINESS_ACCESS_DENIED);
            }
            userId = self;
        }
        Long tenant = ChannelTenantContext.tenantId();
        int statYear = year == null ? LocalDate.now().getYear() : year;
        LocalDate start = LocalDate.of(statYear, 1, 1);
        LocalDate end = start.plusYears(1);

        Map<Long, BigDecimal> receipts = queryAmountByOwner(tenant, start, end, userId,
                "SELECT op.owner_user_id AS user_id, COALESCE(SUM(r.amount),0) AS amount"
                        + " FROM channel_receipt r JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id"
                        + " WHERE r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                        + " AND r.received_time>=? AND r.received_time<?"
                        + (userId == null ? "" : " AND op.owner_user_id=?") + " GROUP BY op.owner_user_id");

        Map<Long, BigDecimal> contracts = queryAmountByOwner(tenant, start, end, userId,
                "SELECT op.owner_user_id AS user_id,"
                        + " COALESCE(SUM(c.amount + COALESCE((SELECT SUM(adj.amount_delta) FROM channel_contract_adjustment adj"
                        + "   WHERE adj.contract_id=c.id AND adj.tenant_id=c.tenant_id AND adj.deleted=0 AND adj.status='confirmed'),0)),0) AS amount"
                        + " FROM channel_contract c JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                        + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                        + " AND c.signed_date>=? AND c.signed_date<?"
                        + (userId == null ? "" : " AND op.owner_user_id=?") + " GROUP BY op.owner_user_id");

        List<CommissionRuleRespVO> rules = listRulesRaw(tenant);
        CommissionRuleRespVO defaultRule = rules.stream().filter(rule -> rule.getUserId() == null).findFirst().orElse(null);
        Map<Long, CommissionRuleRespVO> userRules = rules.stream().filter(rule -> rule.getUserId() != null)
                .collect(Collectors.toMap(CommissionRuleRespVO::getUserId, rule -> rule, (a, b) -> a));

        LinkedHashSet<Long> userIds = new LinkedHashSet<>();
        userIds.addAll(receipts.keySet());
        userIds.addAll(contracts.keySet());
        if (userId != null) {
            userIds.add(userId);
        } else {
            userIds.addAll(userRules.keySet());
        }

        Map<Long, String> names = userIds.isEmpty() ? Map.of()
                : adminUserApi.getUserMap(userIds).entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, entry -> entry.getValue().getNickname()));

        List<PerformanceSummaryRespVO> result = new ArrayList<>();
        for (Long id : userIds) {
            PerformanceSummaryRespVO vo = new PerformanceSummaryRespVO();
            vo.setUserId(id);
            vo.setUserName(names.get(id));
            vo.setReceiptAmount(receipts.getOrDefault(id, BigDecimal.ZERO));
            vo.setContractAmount(contracts.getOrDefault(id, BigDecimal.ZERO));
            CommissionRuleRespVO rule = userRules.getOrDefault(id, defaultRule);
            if (rule != null) {
                vo.setRate(rule.getRate());
                vo.setBase(rule.getBase());
                BigDecimal baseAmount = "contract".equals(rule.getBase()) ? vo.getContractAmount() : vo.getReceiptAmount();
                vo.setCommissionBase(baseAmount);
                vo.setCommissionAmount(baseAmount.multiply(rule.getRate()).setScale(2, RoundingMode.HALF_UP));
            }
            result.add(vo);
        }
        result.sort((a, b) -> b.getReceiptAmount().compareTo(a.getReceiptAmount()));
        return result;
    }

    private Map<Long, BigDecimal> queryAmountByOwner(Long tenant, LocalDate start, LocalDate end, Long userId, String sql) {
        List<Object> args = new ArrayList<>(List.of(tenant, Date.valueOf(start), Date.valueOf(end)));
        if (userId != null) {
            args.add(userId);
        }
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, args.toArray())) {
            result.put(((Number) row.get("user_id")).longValue(), decimal(row.get("amount")));
        }
        return result;
    }

    private List<CommissionRuleRespVO> listRulesRaw(Long tenant) {
        List<CommissionRuleRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT * FROM channel_commission_rule"
                + " WHERE tenant_id=? AND deleted=0 ORDER BY id DESC", tenant)) {
            result.add(rule(row));
        }
        return result;
    }

    private static CommissionRuleRespVO rule(Map<String, Object> row) {
        CommissionRuleRespVO vo = new CommissionRuleRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setUserId(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue());
        vo.setRate(decimal(row.get("rate")));
        vo.setBase((String) row.get("base"));
        vo.setRemark((String) row.get("remark"));
        return vo;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
