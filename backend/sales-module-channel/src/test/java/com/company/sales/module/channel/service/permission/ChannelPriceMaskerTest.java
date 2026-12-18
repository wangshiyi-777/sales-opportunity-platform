package com.company.sales.module.channel.service.permission;

import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityAmountRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityRespVO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 金额与售前信息脱敏不变量（AGENTS.md 双维权限铁律）。
 *
 * <p>脱敏是「最后一米」的防线：任何一条漏抹都会把老板底账（成本价/约定价/留存利润）
 * 或售前情报（客户预算/中标金额/报价）直接送到财务、PM、研发的屏幕上。
 * 这里把 {@link ChannelPriceMasker} 的每条能力判据与「跨单关系」判据都钉死，
 * 只依赖 mock 的 {@link ChannelBusinessGuard} 与 {@link ChannelAccessContext}，不连库。
 */
class ChannelPriceMaskerTest {

    private ChannelBusinessGuard guard;
    private ChannelAccessContext accessContext;
    private ChannelPriceMasker masker;

    @BeforeEach
    void setUp() {
        guard = mock(ChannelBusinessGuard.class);
        accessContext = mock(ChannelAccessContext.class);
        masker = new ChannelPriceMasker();
        ReflectionTestUtils.setField(masker, "businessGuard", guard);
        ReflectionTestUtils.setField(masker, "accessContext", accessContext);
    }

    /** 只放行给定权限码，其余一律 false（能力并集按真实权限码判） */
    private void grant(String... permissions) {
        Set<String> allowed = Set.of(permissions);
        when(guard.hasPermission(anyString())).thenAnswer(inv -> allowed.contains(inv.getArgument(0)));
    }

    private static OpportunityRespVO opportunity() {
        OpportunityRespVO vo = new OpportunityRespVO();
        vo.setCostPrice(new BigDecimal("100"));
        vo.setAgreedPrice(new BigDecimal("120"));
        vo.setRetainedProfit(new BigDecimal("20"));
        vo.setSettlementMethod("settle");
        vo.setCollectionPartyId(9L);
        vo.setCustomerBudget(new BigDecimal("200"));
        vo.setAwardedAmount(new BigDecimal("180"));
        vo.setExpectedContractAmount(new BigDecimal("150"));
        vo.setWinProbability(70);
        vo.setDecisionMaker("张总");
        vo.setCompetitorInfo("对手");
        vo.setLostReasonCode("price");
        return vo;
    }

    @Test
    void 无任何能力时底账与售前全部抹掉() {
        grant();
        OpportunityRespVO vo = masker.mask(opportunity());
        assertNull(vo.getCostPrice(), "成本价属老板底账");
        assertNull(vo.getAgreedPrice(), "约定价属老板底账");
        assertNull(vo.getRetainedProfit(), "留存利润属老板底账");
        assertNull(vo.getSettlementMethod());
        assertNull(vo.getCollectionPartyId());
        assertNull(vo.getCustomerBudget(), "客户预算属售前情报");
        assertNull(vo.getAwardedAmount());
        assertNull(vo.getExpectedContractAmount());
        assertNull(vo.getWinProbability(), "拿单作战卡属售前情报");
        assertNull(vo.getDecisionMaker());
        assertNull(vo.getCompetitorInfo());
        assertNull(vo.getLostReasonCode());
    }

    @Test
    void 总控同时具备底账与售前能力时全部保留() {
        grant("channel:finance:secret", "channel:finance:presales");
        OpportunityRespVO vo = masker.mask(opportunity());
        assertEquals(new BigDecimal("100"), vo.getCostPrice());
        assertEquals(new BigDecimal("120"), vo.getAgreedPrice());
        assertEquals(new BigDecimal("200"), vo.getCustomerBudget());
        assertEquals("张总", vo.getDecisionMaker());
    }

    @Test
    void 只有底账能力时保留成本价但抹掉售前() {
        grant("channel:finance:secret");
        OpportunityRespVO vo = masker.mask(opportunity());
        assertEquals(new BigDecimal("100"), vo.getCostPrice(), "有 secret 应保留底账");
        assertNull(vo.getCustomerBudget(), "无 presales 必须抹掉售前");
        assertNull(vo.getDecisionMaker());
    }

    @Test
    void 金额汇总按能力抹掉上游成本与本方合同额() {
        grant();
        ChannelAmountSummaryVO vo = new ChannelAmountSummaryVO();
        vo.setUpstreamContractAmount(new BigDecimal("500"));
        vo.setOwnContractAmount(new BigDecimal("600"));
        vo.setReceivedAmount(new BigDecimal("300"));
        masker.mask(vo);
        assertNull(vo.getUpstreamContractAmount(), "上游合同额需 secret");
        assertNull(vo.getOwnContractAmount(), "本方合同额需 contract");
        assertNull(vo.getReceivedAmount(), "回款需 contract");
    }

    @Test
    void 纯交付关系金额概览连合同与回款都不给() {
        grant("channel:finance:contract");
        when(accessContext.relation(any(), any())).thenReturn(ChannelAccessContext.Relation.DELIVERY_ONLY);
        OpportunityAmountRespVO vo = new OpportunityAmountRespVO();
        vo.setOwnContractAmount(new BigDecimal("600"));
        vo.setReceivedAmount(new BigDecimal("300"));
        vo.setOverdueAmount(new BigDecimal("50"));
        masker.maskFor(vo, 77L);
        assertNull(vo.getOwnContractAmount(), "纯交付协助按这一单的关系，连合同额也不给");
        assertNull(vo.getReceivedAmount());
        assertNull(vo.getOverdueAmount());
    }

    @Test
    void 商务关系金额概览保留合同与回款() {
        grant("channel:finance:secret", "channel:finance:presales", "channel:finance:contract");
        when(accessContext.relation(any(), any())).thenReturn(ChannelAccessContext.Relation.COMMERCIAL);
        OpportunityAmountRespVO vo = new OpportunityAmountRespVO();
        vo.setOwnContractAmount(new BigDecimal("600"));
        vo.setReceivedAmount(new BigDecimal("300"));
        OpportunityAmountRespVO out = masker.maskFor(vo, 77L);
        assertEquals(new BigDecimal("600"), out.getOwnContractAmount(), "商务关系保留合同额");
        assertEquals(new BigDecimal("300"), out.getReceivedAmount());
    }

    @Test
    void 商务关系且可写时保持放行() {
        grant("channel:finance:secret", "channel:finance:presales", "channel:finance:contract");
        when(accessContext.relation(any(), any())).thenReturn(ChannelAccessContext.Relation.COMMERCIAL);
        when(accessContext.canWriteCommercial(any(), any())).thenReturn(true);
        OpportunityRespVO vo = masker.maskFor(opportunity(), 77L);
        assertEquals("COMMERCIAL", vo.getRelation());
        assertEquals(Boolean.TRUE, vo.getCanWriteCommercial(), "商务可写应放行（F-13）");
        assertEquals(Boolean.TRUE, vo.getCanEditCommercial(), "商务可写应亮编辑按钮");
        assertEquals(new BigDecimal("100"), vo.getCostPrice(), "商务可写保留底账");
        assertEquals(new BigDecimal("200"), vo.getCustomerBudget(), "商务可写保留售前预算");
    }

    @Test
    void 只读协作者不能标成可写商务() {
        grant("channel:finance:secret", "channel:finance:presales");
        when(accessContext.relation(any(), any())).thenReturn(ChannelAccessContext.Relation.COMMERCIAL);
        when(accessContext.canWriteCommercial(any(), any())).thenReturn(false);
        OpportunityRespVO vo = masker.maskFor(opportunity(), 77L);
        assertEquals("COMMERCIAL", vo.getRelation());
        assertEquals(Boolean.FALSE, vo.getCanWriteCommercial(), "read 协作者不能标成可写商务（F-13）");
        assertEquals(Boolean.FALSE, vo.getCanEditCommercial(), "read 协作者不能亮编辑按钮（F-13）");
        assertEquals(new BigDecimal("100"), vo.getCostPrice(), "商务关系仍按账号能力保留底账");
    }

    @Test
    void 财务关系保留底账与合同但抹掉售前() {
        grant("channel:finance:secret", "channel:finance:presales", "channel:finance:contract");
        when(accessContext.relation(any(), any())).thenReturn(ChannelAccessContext.Relation.FINANCE);
        OpportunityRespVO vo = masker.maskFor(opportunity(), 77L);
        assertEquals("FINANCE", vo.getRelation());
        assertEquals(new BigDecimal("100"), vo.getCostPrice(), "财务按账号能力保留底账部分");
        assertNull(vo.getCustomerBudget(), "财务关系不给售前预算");
        assertNull(vo.getDecisionMaker());
        assertNull(vo.getNextAction());
        assertNull(vo.getCompetitorInfo());
    }

    @Test
    void 隐藏事件类型随能力收敛() {
        grant();
        Set<String> hidden = masker.hiddenEventTypes();
        assertTrue(hidden.contains("debt"), "欠款事件需 secret");
        assertTrue(hidden.contains("contract"), "合同事件需 contract");
        assertTrue(hidden.contains("payable"), "成本事件需 payable/cost-accounting");

        grant("channel:finance:secret", "channel:finance:contract", "channel:finance:cost-accounting");
        assertTrue(masker.hiddenEventTypes().isEmpty(), "三项能力齐备时不应再隐藏任何事件类型");
    }
}
