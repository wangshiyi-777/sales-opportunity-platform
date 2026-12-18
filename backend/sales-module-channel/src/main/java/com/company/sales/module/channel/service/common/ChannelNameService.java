package com.company.sales.module.channel.service.common;

import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import com.company.sales.module.channel.dal.mysql.acceptance.AcceptanceMapper;
import com.company.sales.module.channel.dal.mysql.change.ChangeMapper;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.invoice.InvoiceMapper;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.dal.mysql.party.PartyMapper;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.dal.mysql.quoteversion.QuoteVersionMapper;
import com.company.sales.module.channel.dal.mysql.receipt.ReceiptMapper;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import com.company.sales.module.channel.service.permission.ChannelPriceMasker;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 按编号批量解析业务对象的显示名称，供列表页把外键编号显示成名称。
 *
 * <p>走 MyBatis Mapper 查询，自动套用渠道数据权限：看不到的记录不会返回名称。
 * 替代前端「预拉前 100 条再本地查找」的做法，数据量增长后名称不会退化成数字编号。
 *
 * <p>F-01：本接口是「有名字就能跨页拼接信息」的敏感面，必须按「这一单」的单据关系脱敏——
 * <ul>
 *   <li>报价：结算价属老板底账，只有对本单是 COMMERCIAL 且有底账能力的人才拼金额，其余只给「v版本号」；</li>
 *   <li>渠道类主体（role=channel）：只有 COMMERCIAL / FINANCE 关系（或本人是该主体负责人 / 总控）才给真名，
 *       纯交付协助返回占位「渠道方」；</li>
 *   <li>非渠道主体（客户/付款方等）：按现有 {@code channel:customer-contact:view} 能力判定，持此能力看真名。</li>
 * </ul>
 *
 * <p>性能：批量取一次「主体→关联商机」「任一商机关系」，不再每个主体/N 个商机嵌套查关系（N×M 消除）。
 */
@Service
public class ChannelNameService {

    @Resource private PartyMapper partyMapper;
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ProjectMapper projectMapper;
    @Resource private SolutionVersionMapper solutionVersionMapper;
    @Resource private QuoteVersionMapper quoteVersionMapper;
    @Resource private AcceptanceMapper acceptanceMapper;
    @Resource private ChangeMapper changeMapper;
    @Resource private ReceiptMapper receiptMapper;
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private InvoiceMapper invoiceMapper;
    @Resource private JdbcTemplate jdbcTemplate;

    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelAccessContext accessContext;
    @Resource private ChannelPriceMasker priceMasker;

    public Map<Long, String> names(String type, Collection<Long> ids) {
        Map<Long, String> result = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        Long userId = businessGuard.actorOrSystem();
        switch (type) {
            case "party" -> fillPartyNames(ids, userId, result);
            case "opportunity" -> opportunityMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            // 合同只给名称/编号（合同基本功，不含金额），金额一律不在这里返回
            case "contract" -> contractMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "project" -> projectMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "solution" -> solutionVersionMapper.selectByIds(ids).forEach(row ->
                    result.put(row.getId(), "v" + row.getVersionNo() + " · " + (row.getTitle() == null ? "" : row.getTitle())));
            case "quote" -> fillQuoteNames(ids, userId, result);
            case "acceptance" -> acceptanceMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "change" -> changeMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getTitle()));
            case "receipt" -> receiptMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getCode()));
            case "receivable-plan" -> receivablePlanMapper.selectByIds(ids).forEach(row -> result.put(row.getId(), row.getName()));
            case "invoice" -> invoiceMapper.selectByIds(ids).forEach(row ->
                    result.put(row.getId(), row.getInvoiceNo() != null ? row.getInvoiceNo() : row.getCode()));
            default -> throw exception(INVALID_CONFIGURATION);
        }
        return result;
    }

    /**
     * 供 PartyController.get/page 复用的主体名脱敏：返回 partyId→展示名的映射（与 /names type=party 同口径）。
     * 渠道类主体按本单关系放行/占位；客户类主体在关联商机关系为 COMMERCIAL/FINANCE 或持 customer-contact:view 时放行。
     */
    public Map<Long, String> maskedPartyNames(Collection<Long> ids) {
        Map<Long, String> result = new LinkedHashMap<>();
        if (ids == null || ids.isEmpty()) {
            return result;
        }
        fillPartyNames(ids, businessGuard.actorOrSystem(), result);
        return result;
    }

    /**
     * 主体名按类型与关系批量脱敏：
     * <ul>
     *   <li>渠道类主体（在任一商机挂在 role=channel）：COMMERCIAL/FINANCE 关系放行真名，其余占位；</li>
     *   <li>非渠道主体（客户/付款方等）：关联商机关系为 COMMERCIAL / FINANCE，或持 {@code channel:customer-contact:view}
     *       时看真名，否则占位「客户」。</li>
     * </ul>
     */
    private void fillPartyNames(Collection<Long> ids, Long userId, Map<Long, String> result) {
        var parties = partyMapper.selectByIds(ids);
        if (parties.isEmpty()) {
            return;
        }
        String idList = parties.stream().map(p -> String.valueOf(p.getId()))
                .collect(java.util.stream.Collectors.joining(","));
        // 一次查出这些主体的「主体→关联商机」，并标记哪些主体是渠道类
        Map<Long, Set<Long>> partyToOpportunities = new HashMap<>();
        Set<Long> channelPartyIds = new HashSet<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT party_id, opportunity_id, role FROM channel_opportunity_party"
                        + " WHERE " + ChannelTenantContext.tenantScope("channel_opportunity_party")
                        + " AND deleted=0 AND party_id IN (" + idList + ")")) {
            Long partyId = ((Number) row.get("party_id")).longValue();
            Long opportunityId = row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue();
            if (opportunityId != null) {
                partyToOpportunities.computeIfAbsent(partyId, k -> new HashSet<>()).add(opportunityId);
            }
            if ("channel".equals(row.get("role"))) {
                channelPartyIds.add(partyId);
            }
        }
        // 每个商机的关系只算一次（请求内）
        Map<Long, ChannelAccessContext.Relation> relationCache = new HashMap<>();
        for (Long oppId : partyToOpportunities.values().stream().flatMap(Set::stream).collect(java.util.stream.Collectors.toSet())) {
            relationCache.put(oppId, accessContext.relation(oppId, userId));
        }
        boolean customerContact = priceMasker.customerContact();
        for (var party : parties) {
            Long partyId = party.getId();
            if (channelPartyIds.contains(partyId)) {
                result.put(partyId, revealChannelName(party.getOwnerUserId(), partyToOpportunities.get(partyId),
                        relationCache, userId) ? party.getName() : "渠道方");
            } else {
                // P1#3：客户/付款方名称——关联商机关系为 COMMERCIAL / FINANCE，或持 customer-contact:view 时放行。
                // 财务能看到合同/到账上的客户与付款方名，不能因为不持 customer-contact:view 就抹成「客户」。
                boolean relationReveals = revealByRelation(partyToOpportunities.get(partyId), relationCache);
                result.put(partyId, (relationReveals || customerContact) ? party.getName() : "客户");
            }
        }
    }

    /** 关联商机里是否存在 COMMERCIAL / FINANCE 关系（客户/付款方名放行用）。 */
    private boolean revealByRelation(Set<Long> opportunityIds,
                                     Map<Long, ChannelAccessContext.Relation> relationCache) {
        if (opportunityIds == null) {
            return false;
        }
        for (Long oppId : opportunityIds) {
            ChannelAccessContext.Relation relation = relationCache.get(oppId);
            if (relation == ChannelAccessContext.Relation.COMMERCIAL
                    || relation == ChannelAccessContext.Relation.FINANCE) {
                return true;
            }
        }
        return false;
    }

    /**
     * 是否放出渠道类主体原名：总控、本人是该主体负责人，或对关联的某个商机是 COMMERCIAL / FINANCE。
     */
    private boolean revealChannelName(Long partyOwnerUserId, Set<Long> opportunityIds,
                                      Map<Long, ChannelAccessContext.Relation> relationCache, Long userId) {
        if (priceMasker.secret()) {
            return true;
        }
        if (partyOwnerUserId != null && partyOwnerUserId.equals(userId)) {
            return true;
        }
        if (opportunityIds == null) {
            return false;
        }
        for (Long oppId : opportunityIds) {
            ChannelAccessContext.Relation relation = relationCache.get(oppId);
            if (relation == ChannelAccessContext.Relation.COMMERCIAL
                    || relation == ChannelAccessContext.Relation.FINANCE) {
                return true;
            }
        }
        return false;
    }

    /** 报价版本：批量解析关系（每单一次），仅在 COMMERCIAL + 底账能力时拼结算价（统一万元口径）。 */
    private void fillQuoteNames(Collection<Long> ids, Long userId, Map<Long, String> result) {
        List<QuoteVersionDO> quotes = quoteVersionMapper.selectByIds(ids);
        if (quotes.isEmpty()) {
            return;
        }
        Map<Long, ChannelAccessContext.Relation> relationCache = new HashMap<>();
        boolean secret = priceMasker.secret();
        for (QuoteVersionDO row : quotes) {
            String base = "v" + row.getVersionNo();
            if (row.getChannelSettlementAmount() == null) {
                result.put(row.getId(), base);
                continue;
            }
            ChannelAccessContext.Relation relation = relationCache.computeIfAbsent(row.getOpportunityId(),
                    oppId -> accessContext.relation(oppId, userId));
            if (relation == ChannelAccessContext.Relation.COMMERCIAL && secret) {
                result.put(row.getId(), base + " · 结算" + formatWan(row.getChannelSettlementAmount()));
            } else {
                result.put(row.getId(), base);
            }
        }
    }

    /** 金额统一万元口径（与前端 useChannelFormat.formatWan 一致）：≥1万按万元，否则按元，最多两位小数。 */
    static String formatWan(BigDecimal amount) {
        if (amount == null) {
            return "-";
        }
        BigDecimal abs = amount.abs();
        if (abs.compareTo(BigDecimal.valueOf(10000)) >= 0) {
            return amount.movePointLeft(4).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "万";
        }
        return amount.setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "元";
    }
}
