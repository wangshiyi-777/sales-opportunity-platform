package com.company.sales.module.channel.service.importexcel.ai;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RowValidatorTest {

    private final RowValidator validator = new RowValidator();

    private boolean has(List<RowValidator.Flag> flags, String field, String level) {
        return flags.stream().anyMatch(flag -> field.equals(flag.getField()) && level.equals(flag.getLevel()));
    }

    private InterpretedRow row() {
        InterpretedRow row = new InterpretedRow();
        row.setSkip(false);
        return row;
    }

    @Test
    void amountMustMatchSourceCell() {
        InterpretedRow ok = row();
        ok.setAgreedPrice(new BigDecimal("100000"));
        ok.setAmountSources(Map.of("agreedPrice", "10")); // 万元列：10 万 = 100000
        assertFalse(has(validator.validate(ok, null, Map.of(), true), "agreedPrice", "error"));

        InterpretedRow wrong = row();
        wrong.setAgreedPrice(new BigDecimal("100000"));
        wrong.setAmountSources(Map.of("agreedPrice", "8")); // 原表 8 万，AI 说 10 万
        assertTrue(has(validator.validate(wrong, null, Map.of(), true), "agreedPrice", "error"));
    }

    /** 编造的金额：原表里没有这个数，AI 自己写的来源也不算数 */
    @Test
    void fabricatedAmountIsErrorEvenWithSelfClaimedSource() {
        InterpretedRow ai = row();
        ai.setContractAmount(new BigDecimal("123456"));
        ai.setAmountSources(Map.of("contractAmount", "12.3456")); // AI 自己编的来源，看着自洽
        assertTrue(has(validator.validate(ai, null, Map.of("公司签约金额（万元）", "9.9"), true), "contractAmount", "error"));
    }

    /** 金额核对以原表为准：AI 与规则（原表解析值）不一致就是 error */
    @Test
    void amountCheckedAgainstRuleParsedFromOriginalCell() {
        InterpretedRow ai = row();
        ai.setInvoiced(new BigDecimal("50000"));
        InterpretedRow rule = row();
        rule.setInvoiced(new BigDecimal("80000"));
        assertTrue(has(validator.validate(ai, rule, Map.of(), true), "invoiced", "error"));
    }

    /** AI 改了项目名：可能认错行 */
    @Test
    void aiChangedProjectNameIsError() {
        InterpretedRow ai = row();
        ai.setProject("另一个项目");
        InterpretedRow rule = row();
        rule.setProject("原项目名");
        assertTrue(has(validator.validate(ai, rule, Map.of(), true), "project", "error"));
    }

    @Test
    void enumOutsideTableIsError() {
        InterpretedRow row = row();
        row.setStage("following"); // 不存在的阶段
        assertTrue(has(validator.validate(row, null, Map.of(), true), "stage", "error"));
        row.setStage("discovery");
        assertFalse(has(validator.validate(row, null, Map.of(), true), "stage", "error"));
    }

    @Test
    void settlementAndTimelineKindChecked() {
        InterpretedRow row = row();
        row.setSettlementMethod("collection_agent"); // 不存在的结算方式
        assertTrue(has(validator.validate(row, null, Map.of(), true), "settlementMethod", "error"));
        InterpretedRow timelineRow = row();
        InterpretedRow.Timeline item = new InterpretedRow.Timeline();
        item.setKind("paid"); // 不存在的时间线类型
        timelineRow.setTimeline(List.of(item));
        assertTrue(has(validator.validate(timelineRow, null, Map.of(), true), "timeline[0].kind", "error"));
    }

    @Test
    void aiRuleMismatchAndSignedWithoutAmountAreWarn() {
        InterpretedRow ai = row();
        ai.setStage("won");
        InterpretedRow rule = row();
        rule.setStage("quotation");
        assertTrue(has(validator.validate(ai, rule, Map.of(), true), "stage", "warn"));

        InterpretedRow signed = row();
        signed.setCompanySigned(true);
        assertTrue(has(validator.validate(signed, null, Map.of(), true), "contractAmount", "warn"));
    }

    @Test
    void receivedGreaterThanInvoicedIsWarn() {
        InterpretedRow row = row();
        row.setInvoiced(new BigDecimal("50"));
        row.setReceived(new BigDecimal("80"));
        assertTrue(has(validator.validate(row, null, Map.of(), true), "received", "warn"));
    }

    @Test
    void sharesOver100IsWarn() {
        InterpretedRow row = row();
        InterpretedRow.Clue clue = new InterpretedRow.Clue();
        clue.setType("payment_terms");
        InterpretedRow.Share first = new InterpretedRow.Share();
        first.setPercent(new BigDecimal("60"));
        InterpretedRow.Share second = new InterpretedRow.Share();
        second.setPercent(new BigDecimal("50"));
        clue.setShares(List.of(first, second));
        row.setClues(List.of(clue));
        assertTrue(has(validator.validate(row, null, Map.of(), true), "clues[0].shares", "warn"));
    }

    @Test
    void aiNotProcessedIsWarn() {
        InterpretedRow row = row();
        assertTrue(has(validator.validate(row, null, Map.of(), false), "row", "warn"));
        assertTrue(has(validator.validate(null, row, Map.of(), false), "row", "warn"));
    }

    @Test
    void doubtsBecomeWarn() {
        InterpretedRow row = row();
        InterpretedRow.Doubt doubt = new InterpretedRow.Doubt();
        doubt.setField("contractAmount");
        doubt.setReason("标了公司签约但没有金额");
        row.setDoubts(List.of(doubt));
        assertTrue(has(validator.validate(row, null, Map.of(), true), "contractAmount", "warn"));
    }

    @Test
    void skippedRowHasNoFlags() {
        InterpretedRow row = row();
        row.setSkip(true);
        assertTrue(validator.validate(row, null, Map.of(), true).isEmpty());
    }

}
