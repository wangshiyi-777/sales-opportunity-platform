package com.company.sales.module.channel.service.permission;

import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityAmountRespVO;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityChainStatusRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityInsightRespVO;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.QuoteVersionRespVO;
import com.company.sales.module.channel.controller.admin.quoteitem.vo.QuoteItemRespVO;
import com.company.sales.module.channel.controller.admin.change.vo.ChangeRespVO;
import com.company.sales.module.channel.controller.admin.similarproject.vo.SimilarProjectRespVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 业务 DTO 和直接查询结果的金额权限，在送出 HTTP 或送入模型前使用。 */
@Component
public class ChannelPriceMasker {

    private static final String SECRET = "channel:finance:secret";
    private static final String PRESALES = "channel:finance:presales";

    @jakarta.annotation.Resource
    @org.springframework.context.annotation.Lazy
    private ChannelAccessContext accessContext;
    private static final String CONTRACT = "channel:finance:contract";
    private static final Set<String> SECRET_EVENTS = Set.of("debt_repayment", "collection_fee", "retained_profit",
            "price_evidence", "debt", "debt_promise", "statement", "share_link", "collection_log");
    private static final Set<String> CONTRACT_EVENTS = Set.of("contract", "contract_adjustment", "invoice", "receipt",
            "receipt_allocation", "receivable_plan");
    private static final Set<String> COST_EVENTS = Set.of("payable", "cost");

    @Resource
    private ChannelBusinessGuard businessGuard;

    public boolean secret() {
        return businessGuard.hasPermission(SECRET);
    }

    public boolean presales() {
        return businessGuard.hasPermission(PRESALES);
    }

    public boolean contract() {
        return businessGuard.hasPermission(CONTRACT);
    }

    /**
     * 商务「可写售前级」能力：总控或商务售前（P2：Web 与移动端统一用这一个判定，不再各写一份）。
     * 与 {@code canWriteCommercial} 组合成「本单可写商务」的许可位。
     */
    public boolean commercialCapacity() {
        return secret() || presales();
    }

    /**
     * 统一的「本单可写商务」判定（P2：Web 看板 / 移动端 / 详情都走这一个方法）：
     * 本单关系为 COMMERCIAL 且写守卫放行（owner/write成员/部门范围/总控）且账号有商务能力（secret||presales）。
     * read 协作者 relation 虽为 COMMERCIAL，但写守卫不放行 → false。
     */
    public boolean canWriteCommercial(Long opportunityId, Long userId) {
        return accessContext.relation(opportunityId, userId) == ChannelAccessContext.Relation.COMMERCIAL
                && accessContext.canWriteCommercial(opportunityId, userId)
                && commercialCapacity();
    }

    public boolean costAccounting() {
        return businessGuard.hasPermission("channel:finance:cost-accounting");
    }

    public Set<String> hiddenEventTypes() {
        Set<String> hidden = new HashSet<>();
        if (!secret()) {
            hidden.addAll(SECRET_EVENTS);
        }
        if (!contract()) {
            hidden.addAll(CONTRACT_EVENTS);
        }
        if (!costAccounting()) {
            hidden.addAll(COST_EVENTS);
        }
        return hidden;
    }

    public EventDO maskEvent(EventDO event) {
        if (event == null || hiddenEventTypes().contains(event.getTargetType())) {
            return null;
        }
        // 历史快照可能含有完整实体和自由文本。仅全权限调用方可读取历史快照。
        if (!(secret() && presales() && contract() && costAccounting())) {
            event.setBeforeState(null);
            event.setAfterState(null);
        }
        if (!secret() && Set.of("update_prices", "update_settlement").contains(event.getAction())) {
            event.setSummary("更新商机资料");
        }
        return event;
    }

    /**
     * 三期：按「这一单」的有效关系脱敏（一人多职防串单）。
     *
     * <p>判据来自 {@link ChannelAccessContext}：
     * <ul>
     *   <li>{@code COMMERCIAL}：账号有 presales 且与这单有商务关系 → 售前字段保留；</li>
     *   <li>{@code FINANCE}：只保留合同与回款，售前/渠道/客户机密全部抹掉；</li>
     *   <li>{@code DELIVERY_ONLY}：连客户名和渠道名都不给（纯交付视角）。</li>
     * </ul>
     *
     * @param row            项目看板行
     * @param opportunityId  商机编号
     */
    public void maskBoardRowFor(ChannelProjectBoardRespVO.Row row, Long opportunityId) {
        if (row == null) {
            return;
        }
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        ChannelAccessContext.Relation relation = opportunityId == null
                ? ChannelAccessContext.Relation.DELIVERY_ONLY : accessContext.relation(opportunityId, userId);

        // 先按账号能力做一轮（与旧逻辑一致，保证不放松）
        maskBoardRow(row);

        if (relation == ChannelAccessContext.Relation.COMMERCIAL) {
            // 商务关系：按能力保留；客户名取决于是否具备客户联系方式能力
            if (!presales() || !customerContact()) {
                row.setCustomerName(null);
            }
            return;
        }

        if (relation == ChannelAccessContext.Relation.FINANCE) {
            // 财务：售前与渠道机密全部不给；合同与回款保留（这是财务的本职）
            row.setChannelName(null);
            row.setChannelPartyId(null);
            row.setCustomerName(null);
            row.setNextAction(null);
            row.setCustomerBudget(null);
            row.setExpectedContractAmount(null);
            return;
        }

        // 纯交付协助（商务兼实施看同事的单）：除了项目本身，其余全清——
        // 这里是「这一单」的关系，不能因为账号全局有 presales/contract 就放行。
        // 例外：有「客户联系方式」能力的人（实施/PM）保留最终客户名，只隐藏渠道商。
        row.setChannelName(null);
        row.setChannelPartyId(null);
        if (!customerContact()) {
            row.setCustomerName(null);
        }
        row.setNextAction(null);
        row.setCustomerBudget(null);
        row.setExpectedContractAmount(null);
        row.setCostPrice(null);
        row.setAgreedPrice(null);
        row.setUpstreamAmount(null);
        row.setOwedAmount(null);
        row.setContractAmount(null);
        row.setInvoicedAmount(null);
        row.setReceivedAmount(null);
        row.setDeductedAmount(null);
        row.setOverdueAmount(null);
        row.setUnplannedAmount(null);
        row.setSignedContractCount(null);
        row.setPendingContractCount(null);
        row.setRiskLevel(null);
        row.setRiskReason(null);
        row.setMissing(null);
        row.setStuckType(null);
        row.setStuckDays(null);
        if (row.getSegments() != null) {
            row.getSegments().remove("sign");
            row.getSegments().remove("collect");
        }
    }

    public void maskOpportunityMap(Map<String, Object> value) {
        if (!secret()) {
            Set.of("costPrice", "agreedPrice", "retainedProfit", "settlementMethod", "collectionPartyId",
                    "debtSinceDate", "debtExempt").forEach(value::remove);
        }
        if (!presales()) {
            Set.of("customerBudget", "expectedContractAmount", "awardedAmount").forEach(value::remove);
        }
    }

    /** 是否有「最终客户联系方式」能力（实施/PM/商务/主管/总控有，纯研发没有） */
    public boolean customerContact() {
        return businessGuard.hasPermission("channel:customer-contact:view");
    }

    public void maskBoardRow(ChannelProjectBoardRespVO.Row value) {
        if (!secret()) {
            value.setCostPrice(null);
            value.setAgreedPrice(null);
            value.setUpstreamAmount(null);
            value.setOwedAmount(null);
            value.setRiskLevel(null);
            value.setRiskReason(null);
        }
        if (!presales()) {
            value.setCustomerBudget(null);
            value.setExpectedContractAmount(null);
        }
        if (!contract()) {
            value.setContractAmount(null);
            value.setInvoicedAmount(null);
            value.setReceivedAmount(null);
            value.setDeductedAmount(null);
            value.setOverdueAmount(null);
            value.setUnplannedAmount(null);
        }

        if (!secret() && value.getMissing() != null) {
            String missing = Arrays.stream(value.getMissing().split("、"))
                    .filter(label -> !Set.of("成本价", "约定价").contains(label)).collect(Collectors.joining("、"));
            value.setMissing(missing.isEmpty() ? null : missing);
        }
        if (!contract()) {
            value.setMissing(null);
        }
        if (!secret() && "debt".equals(value.getStuckType())) {
            value.setStuckType(null);
            value.setStuckDays(null);
        }
    }

    /**
     * 三期：按「这一单」的关系做商机详情脱敏（一人多职防串单）。
     *
     * <p>与看板同一套判据，但详情页字段更多：
     * <ul>
     *   <li>DELIVERY_ONLY：金额、预算、报价、渠道与客户线索全部清空，只留项目骨架；</li>
     *   <li>FINANCE：清售前（预算/中标/对外报价）与渠道线索，保留合同与回款相关能力位；</li>
     *   <li>COMMERCIAL：保持原逻辑。</li>
     * </ul>
     */
    /**
     * 导出批量预热：先按一批商机一次性算好 relation / 可写位 / 财务写位（消除逐行 N+1），
     * 之后逐行 {@link #maskFor} 命中请求级缓存，不再逐行查库。
     */
    public void prefetchExport(java.util.Collection<Long> opportunityIds) {
        accessContext.prefetchForExport(opportunityIds);
    }

    public OpportunityRespVO maskFor(OpportunityRespVO value, Long opportunityId) {
        if (value == null) {
            return null;
        }
        mask(value);
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
        // 四期（W-7）：把本单关系下发给前端，页签按它显隐
        value.setRelation(relation.name());
        // F-13：canEditCommercial 必须与写守卫一致——read 协作者只是 COMMERCIAL（只读可见），
        // 不能判为可写，否则前端亮着按钮、点下去 403。
        boolean writableCommercial = canWriteCommercial(opportunityId, userId);
        value.setCanEditCommercial(writableCommercial);
        // R7-09：把同一判据下发到列表 VO，前端商机列表按钮据此按行显隐，杜绝亮着按钮点下去 403。
        value.setCanWriteCommercial(writableCommercial);
        // P1#4：纯财务「登记到账」行级许可位（与 financeWriteVisibility 同 SQL 口径），前端据此点亮入口
        value.setCanWriteFinance(accessContext.canWriteFinance(opportunityId, userId));
        if (relation == ChannelAccessContext.Relation.COMMERCIAL) {
            return value;
        }
        // 非商务关系：售前与渠道线索都不给
        value.setCustomerBudget(null);
        value.setAwardedAmount(null);
        value.setExpectedContractAmount(null);
        value.setWinProbability(null);
        value.setBlockerTags(null);
        value.setDecisionMaker(null);
        value.setCompetitorInfo(null);
        value.setLostReasonCode(null);
        value.setNextAction(null);
        value.setLastFollowUpTime(null);
        value.setNextFollowUpTime(null);
        if (relation == ChannelAccessContext.Relation.DELIVERY_ONLY) {
            // 纯交付协助：连底账与主渠道都隐去
            value.setCostPrice(null);
            value.setAgreedPrice(null);
            value.setRetainedProfit(null);
            value.setSettlementMethod(null);
            value.setCollectionPartyId(null);
            value.setPrimaryChannelPartyId(null);
            value.setDebtSinceDate(null);
            value.setDebtExempt(null);
            value.setDebtExemptReason(null);
        }
        return value;
    }

    public OpportunityRespVO mask(OpportunityRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setCostPrice(null);
            value.setAgreedPrice(null);
            value.setSettlementMethod(null);
            value.setCollectionPartyId(null);
            value.setDebtExempt(null);
            value.setDebtExemptReason(null);
            value.setRetainedProfit(null);
            value.setDebtSinceDate(null);
        }
        if (!presales()) {
            value.setCustomerBudget(null);
            value.setAwardedAmount(null);
            value.setExpectedContractAmount(null);
            // 拿单作战卡属售前情报：把握度、卡点、决策人、竞品、丢单原因不对财务/PM/研发开放
            value.setWinProbability(null);
            value.setBlockerTags(null);
            value.setDecisionMaker(null);
            value.setCompetitorInfo(null);
            value.setLostReasonCode(null);
        }
        return value;
    }

    public OpportunityAmountRespVO mask(OpportunityAmountRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setQuoteOurCostAmount(null);
            value.setQuoteChannelSettlementAmount(null);
        }
        if (!presales()) {
            value.setCustomerBudget(null);
            value.setAwardedAmount(null);
            value.setQuoteChannelExternalAmount(null);
            value.setConfirmedQuoteVersionNo(null);
        }
        mask((ChannelAmountSummaryVO) value);
        return value;
    }

    /**
     * 三期：金额概览按「这一单」的关系脱敏（一人多职防串单）。
     * 同事的单、我只是被派了交付任务时，预算/报价/合同/回款全部不给。
     */
    public OpportunityAmountRespVO maskFor(OpportunityAmountRespVO value, Long opportunityId) {
        if (value == null) {
            return null;
        }
        mask(value);
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
        if (relation == ChannelAccessContext.Relation.COMMERCIAL) {
            return value;
        }
        // 非商务关系：售前金额不给
        value.setCustomerBudget(null);
        value.setAwardedAmount(null);
        value.setQuoteOurCostAmount(null);
        value.setQuoteChannelSettlementAmount(null);
        value.setQuoteChannelExternalAmount(null);
        value.setConfirmedQuoteVersionNo(null);
        if (relation == ChannelAccessContext.Relation.DELIVERY_ONLY) {
            // 纯交付协助：合同与回款也不给
            value.setUpstreamContractAmount(null);
            value.setOwnContractAmount(null);
            value.setReceivableAmount(null);
            value.setInvoicedAmount(null);
            value.setReceivedAmount(null);
            value.setUnpaidAmount(null);
            value.setOverdueAmount(null);
            value.setUninvoicedAmount(null);
            value.setUnplannedAmount(null);
            value.setInvoicedUnreceivedAmount(null);
            value.setDeductedAmount(null);
            value.setPendingOwnContractCount(null);
        }
        return value;
    }

    public ChannelAmountSummaryVO mask(ChannelAmountSummaryVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setUpstreamContractAmount(null);
        }
        if (!contract()) {
            value.setOwnContractAmount(null);
            value.setPendingOwnContractCount(null);
            value.setPendingOwnContractAmount(null);
            value.setReceivableAmount(null);
            value.setReceivedAmount(null);
            value.setDeductedAmount(null);
            value.setUnpaidAmount(null);
            value.setOverdueAmount(null);
            value.setUnplannedAmount(null);
            value.setInvoicedAmount(null);
            value.setUninvoicedAmount(null);
            value.setInvoicedUnreceivedAmount(null);
        }
        return value;
    }

    public OpportunityChainStatusRespVO mask(OpportunityChainStatusRespVO value) {
        if (value == null) {
            return null;
        }
        if (!contract()) {
            value.setContractAmount(null);
            value.setInvoicedAmount(null);
            value.setReceivableAmount(null);
            value.setReceivedAmount(null);
            value.setOverdueAmount(null);
            value.setPendingContractCount(null);
            value.setSignedContractCount(null);
        }
        return value;
    }

    /**
     * 四期（F-04）：链路状态按「这一单」的关系脱敏。
     *
     * <p>非 COMMERCIAL 关系（财务除外——合同与回款是财务本职，按账号能力保留）一律抹掉合同/开票/回款金额；
     * 纯交付协助连合同计数都不给。read 协作者仍是 COMMERCIAL（可看），不额外抹。
     */
    public OpportunityChainStatusRespVO maskFor(OpportunityChainStatusRespVO value, Long opportunityId) {
        if (value == null) {
            return null;
        }
        mask(value);
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
        if (relation == ChannelAccessContext.Relation.COMMERCIAL) {
            return value;
        }
        // 非商务关系：合同与回款一律不给（FINANCE 由 mask() 按能力保留合同/回款，这里只补抹计数）
        if (relation == ChannelAccessContext.Relation.DELIVERY_ONLY) {
            value.setContractAmount(null);
            value.setInvoicedAmount(null);
            value.setReceivableAmount(null);
            value.setReceivedAmount(null);
            value.setOverdueAmount(null);
            value.setPendingContractCount(null);
            value.setSignedContractCount(null);
        }
        return value;
    }

    public OpportunityInsightRespVO mask(OpportunityInsightRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setOwedAmount(null);
            value.setRiskLevel(null);
            value.setRiskScore(null);
            value.setRiskReason(null);
        }
        if (!secret() && "debt".equals(value.getStuckType())) {
            value.setStuckType(null);
            value.setStuckDays(null);
        }
        return value;
    }

    /**
     * 四期（F-04）：洞察按「这一单」的关系脱敏。
     *
     * <p>欠款属老板底账：非 COMMERCIAL 关系连欠款与「卡在欠款」都抹掉；
     * DELIVERY_ONLY 连售前线索数（待确认线索）也不给。
     */
    public OpportunityInsightRespVO maskFor(OpportunityInsightRespVO value, Long opportunityId) {
        if (value == null) {
            return null;
        }
        mask(value);
        Long userId = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
        if (relation == ChannelAccessContext.Relation.COMMERCIAL) {
            return value;
        }
        value.setOwedAmount(null);
        if ("debt".equals(value.getStuckType())) {
            value.setStuckType(null);
            value.setStuckDays(null);
        }
        if (relation == ChannelAccessContext.Relation.DELIVERY_ONLY) {
            value.setPendingClues(null);
        }
        return value;
    }

    public QuoteVersionRespVO mask(QuoteVersionRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setOurCostAmount(null);
            value.setChannelSettlementAmount(null);
        }
        if (!presales()) {
            value.setChannelExternalAmount(null);
        }
        return value;
    }

    public QuoteItemRespVO mask(QuoteItemRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setOurCostAmount(null);
            value.setChannelSettlementAmount(null);
        }
        if (!presales()) {
            value.setChannelExternalAmount(null);
        }
        return value;
    }

    public ChangeRespVO mask(ChangeRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setOurCostDelta(null);
            value.setSettlementQuoteDelta(null);
        }
        if (!presales()) {
            value.setExternalQuoteDelta(null);
        }
        if (!contract() || (!secret() && "agreed_price_delta".equals(value.getSettleMode()))) {
            value.setSettledAmount(null);
            value.setAdjustmentId(null);
            value.setSettleMode(null);
        }
        if (!secret()) {
            value.setPriceApplied(null);
        }
        return value;
    }

    public SimilarProjectRespVO mask(SimilarProjectRespVO value) {
        if (value == null) {
            return null;
        }
        if (!secret()) {
            value.setCostPrice(null);
            value.setAgreedPrice(null);
        }
        if (!contract()) {
            value.setContractAmount(null);
        }
        return value;
    }
}
