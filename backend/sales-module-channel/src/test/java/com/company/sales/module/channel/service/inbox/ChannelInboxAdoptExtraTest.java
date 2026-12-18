package com.company.sales.module.channel.service.inbox;

import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 收件箱扩展卡片与列表脱敏的纯规则回归（十期方向二）。
 *
 * <p>钉死：新线索 / 还债承诺两类卡片的识别、非本单商务或财务时财务卡片金额必须抹空、
 * 列表行级 canAdoptFinance 必须随关系置位。
 */
class ChannelInboxAdoptExtraTest {

    private static ChannelInboxAdoptService.Card card(String kind) {
        return new ChannelInboxAdoptService.Card(kind, "标题", "内容", null, null);
    }

    @Test
    void detectsExtraCardKinds() {
        assertTrue(ChannelInboxAdoptExtraHandler.isNewOpportunity(card("new_opportunity")));
        assertFalse(ChannelInboxAdoptExtraHandler.isNewOpportunity(card("follow_up")));
        assertTrue(ChannelInboxAdoptExtraHandler.isDebtPromise(card("debt_promise")));
        assertFalse(ChannelInboxAdoptExtraHandler.isDebtPromise(card("finance_check")));
        assertFalse(ChannelInboxAdoptExtraHandler.isNewOpportunity(null));
    }

    @Test
    void maskFinanceAmountsOnlyBlanksFinanceCards() {
        String payload = "[{\"kind\":\"finance_check\",\"amount\":135000.00},"
                + "{\"kind\":\"debt_promise\",\"amount\":88000},"
                + "{\"kind\":\"follow_up\",\"amount\":5}]";
        String masked = ChannelInboxSupport.maskFinanceAmounts(payload);
        assertFalse(masked.contains("135000"));
        assertFalse(masked.contains("88000"));
        assertTrue(masked.contains("follow_up"));
        assertTrue(masked.contains("5"));
        // 非法 JSON 原样返回，不抛异常
        assertEquals("not-json", ChannelInboxSupport.maskFinanceAmounts("not-json"));
    }

    @Test
    void maskFinanceCardsClosesAdoptForDeliveryOnly() {
        ChannelAccessContext accessContext = mock(ChannelAccessContext.class);
        when(accessContext.relation(1L, 8L)).thenReturn(ChannelAccessContext.Relation.DELIVERY_ONLY);
        when(accessContext.relation(2L, 8L)).thenReturn(ChannelAccessContext.Relation.COMMERCIAL);

        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row(1L, "[{\"kind\":\"finance_invoice\",\"amount\":120000}]"));
        rows.add(row(2L, "[{\"kind\":\"finance_invoice\",\"amount\":90000}]"));
        rows.add(row(null, "[{\"kind\":\"finance_invoice\",\"amount\":30000}]"));

        ChannelInboxSupport.maskFinanceCards(rows, 8L, false, accessContext);

        assertEquals(Boolean.FALSE, rows.get(0).get("canAdoptFinance"));
        assertFalse(String.valueOf(rows.get(0).get("parsed_payload")).contains("120000"));
        assertEquals(Boolean.TRUE, rows.get(1).get("canAdoptFinance"));
        assertTrue(String.valueOf(rows.get(1).get("parsed_payload")).contains("90000"));
        // 没认领商机：不涉及他人商务信息，保守放行
        assertEquals(Boolean.TRUE, rows.get(2).get("canAdoptFinance"));
    }

    @Test
    void maskFinanceCardsBossSeesAll() {
        ChannelAccessContext accessContext = mock(ChannelAccessContext.class);
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row(1L, "[{\"kind\":\"finance_invoice\",\"amount\":120000}]"));
        ChannelInboxSupport.maskFinanceCards(rows, 1L, true, accessContext);
        assertEquals(Boolean.TRUE, rows.get(0).get("canAdoptFinance"));
        assertTrue(String.valueOf(rows.get(0).get("parsed_payload")).contains("120000"));
    }

    private static Map<String, Object> row(Long opportunityId, String payload) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("matched_opportunity_id", opportunityId);
        row.put("parsed_payload", payload);
        return row;
    }
}
