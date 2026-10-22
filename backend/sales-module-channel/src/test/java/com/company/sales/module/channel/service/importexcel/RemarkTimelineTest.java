package com.company.sales.module.channel.service.importexcel;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 备注时间线解析：用原表里真实出现过的写法验证（2026-10-15 那份表）。
 */
class RemarkTimelineTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 15);

    private static RemarkTimeline.Result parse(String text) {
        return RemarkTimeline.parse(text, TODAY, Map.of());
    }

    private static List<String> kinds(RemarkTimeline.Result result) {
        return result.entries.stream().filter(RemarkTimeline.Entry::isEvent).map(entry -> entry.kind).toList();
    }

    private static List<String> clueTypes(RemarkTimeline.Result result) {
        return result.clues.stream().map(clue -> clue.type).toList();
    }

    @Test
    void splitsDescendingJournalAndClassifiesEvents() {
        var result = parse("10.9 号已收款 4400 9.30暂无进展 9.21说回款很慢只能先给 4400 9.17 已开票9.10暂无进展");
        assertEquals(LocalDate.of(2026, 10, 9), result.latest(RemarkTimeline.RECEIPT).date);
        assertEquals(0, new BigDecimal("4400").compareTo(result.latest(RemarkTimeline.RECEIPT).amount));
        assertEquals(LocalDate.of(2026, 9, 17), result.latest(RemarkTimeline.INVOICE).date);
        // 「只能先给 4400」不是收款
        assertEquals(1, result.entries.stream().filter(entry -> RemarkTimeline.RECEIPT.equals(entry.kind)).count());
        assertEquals(LocalDate.of(2026, 10, 9), result.lastProgress());
    }

    @Test
    void contractTermsAreNotSigning() {
        var result = parse("10.12 跟季总签合同需要 扣掉 6 个点 总计 61664 10.10 暂无进展");
        assertNull(result.latest(RemarkTimeline.SIGN));
        assertTrue(result.clues.stream().anyMatch(clue -> "fee_points".equals(clue.type) && clue.value.intValue() == 6));
    }

    @Test
    void signedAndWonWithAmounts() {
        var result = parse("10.10 已中标中标价40,233.36 9.30暂无进展 9.24今日投标金额40233 9.10已签约 8.28 华钛中标待签合同");
        assertEquals(0, new BigDecimal("40233.36").compareTo(result.latest(RemarkTimeline.WON).amount));
        assertEquals(LocalDate.of(2026, 10, 10), result.latest(RemarkTimeline.WON).date);
        assertEquals(LocalDate.of(2026, 9, 10), result.latest(RemarkTimeline.SIGN).date);
        assertTrue(kinds(result).contains(RemarkTimeline.BID));
    }

    @Test
    void amountsAreNotDates() {
        // 2.5万、6.8一年、（5.55）、19.9w 都不是日期
        var result = parse("8.14暂无进展 每年2.5万，签5年 维护费6.8一年 先付款90%（5.55） 中标价是19.9w");
        assertEquals(1, result.entries.size());
        assertEquals(LocalDate.of(2026, 8, 14), result.entries.get(0).date);
        assertTrue(result.notes.get(0).contains("2.5万"));
    }

    @Test
    void complaintsAboutBidPriceAreNotWins() {
        var result = parse("8.14暂无进展 前期季总说结算14350 然后 季总中标价低了 少了950");
        assertNull(result.latest(RemarkTimeline.WON));
    }

    @Test
    void yearRollsBackAcrossNewYearAndFutureDates() {
        var result = parse("1.5 报价 12.20 出方案 11.3 已签约");
        // 今天 2026-10-15：1.5 在今天之前取 2026；往前 12 月跨年取 2025
        assertEquals(LocalDate.of(2026, 1, 5), result.entries.get(0).date);
        assertEquals(LocalDate.of(2025, 12, 20), result.entries.get(1).date);
        assertEquals(LocalDate.of(2025, 11, 3), result.entries.get(2).date);
        // 第一条月份大于当月：取上一年
        assertEquals(LocalDate.of(2025, 12, 1), parse("12.1 报价").entries.get(0).date);
    }

    @Test
    void compactDatesAtLineStartAreAccepted() {
        var result = parse("0424 AI质检方案已完成，约客户下周沟通软件需求");
        assertEquals(LocalDate.of(2026, 4, 24), result.entries.get(0).date);
        assertFalse(result.entries.get(0).doubtful);
    }

    @Test
    void manualFixOverridesKindAndDate() {
        var first = parse("9.20 季总刚开票 暂未收到钱");
        String hash = first.entries.get(0).hash;
        var fixed = RemarkTimeline.parse("9.20 季总刚开票 暂未收到钱", TODAY, Map.of(hash, new String[]{RemarkTimeline.OTHER, "2026-09-21"}));
        assertEquals(RemarkTimeline.OTHER, fixed.entries.get(0).kind);
        assertEquals(LocalDate.of(2026, 9, 21), fixed.entries.get(0).date);
        assertTrue(fixed.entries.get(0).fixed);
    }

    @Test
    void cluesForPaymentTermsAnnualFeeAndDebt() {
        var result = parse("9.15 开第二次付款发票 8.14暂无进展 6万/年（共5年）电信欠1.05w我们 验收之后结90% 每年4000维护费");
        assertEquals(RemarkTimeline.INVOICE, result.entries.get(0).kind);
        assertTrue(result.clues.stream().anyMatch(clue -> "debt_hint".equals(clue.type)));
        assertTrue(result.clues.stream().anyMatch(clue -> "payment_terms".equals(clue.type)));
    }

    @Test
    void debtPromiseDates() {
        assertEquals(LocalDate.of(2026, 11, 30), RemarkTimeline.promiseDate("说11月底还20万", LocalDate.of(2026, 10, 8)));
        assertEquals(LocalDate.of(2026, 12, 31), RemarkTimeline.promiseDate("答应年底前付清", LocalDate.of(2026, 3, 2)));
        assertEquals(LocalDate.of(2027, 2, 28), RemarkTimeline.promiseDate("2月份还", LocalDate.of(2026, 11, 5)));
    }

    @Test
    void debtPromiseIgnoresDoneWordsAndDurations() {
        assertFalse(clueTypes(parse("10.8 已还10万")).contains("debt_promise"));
        assertFalse(clueTypes(parse("10.15 收到回款20万")).contains("debt_promise"));
        // 「还没 / 还在」是进行中，不是还款承诺
        assertFalse(clueTypes(parse("10.8 还没开票，11月底给")).contains("debt_promise"));
        assertFalse(clueTypes(parse("10.8 还在走流程，月底付款")).contains("debt_promise"));
        // 「3个月内」「2个月内」是时长，不是月份
        assertNull(RemarkTimeline.promiseDate("3个月内付清", LocalDate.of(2026, 10, 8)));
        assertNull(RemarkTimeline.promiseDate("签约后2个月内付款", LocalDate.of(2026, 10, 8)));
    }

    @Test
    void debtPromiseAndPaymentTermsCoexist() {
        var result = parse("10.8 签合同给30%，11月底还");
        var types = clueTypes(result);
        assertTrue(types.contains("payment_terms"));
        assertTrue(types.contains("debt_promise"));
        assertEquals(LocalDate.of(2026, 11, 30), RemarkTimeline.promiseDate("11月底还", LocalDate.of(2026, 10, 8)));
    }

    @Test
    void paymentSharesSplit() {
        var shares = RemarkTimeline.paymentShares("签合同给30%，验收后70%");
        assertEquals(2, shares.size());
        assertEquals("签合同给", shares.get(0).name);
        assertEquals(0, new BigDecimal("30").compareTo(shares.get(0).percent));
        assertEquals("验收后", shares.get(1).name);
        assertEquals(0, new BigDecimal("70").compareTo(shares.get(1).percent));
        var rest = RemarkTimeline.paymentShares("首付40%，尾款");
        assertEquals(2, rest.size());
        assertEquals("首付", rest.get(0).name);
        assertEquals("其余", rest.get(1).name);
        assertEquals(0, new BigDecimal("60").compareTo(rest.get(1).percent));
    }
}
