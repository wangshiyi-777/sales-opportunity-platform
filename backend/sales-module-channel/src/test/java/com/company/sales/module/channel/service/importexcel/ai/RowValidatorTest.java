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

    /** 规则值已换算成元：AI 忘了换算（给 12 而不是 120000）必须报错，不能被万元换算蒙混过去 */
    @Test
    void aiForgotWanConversionIsError() {
        InterpretedRow ai = row();
        ai.setTelecomAmount(new BigDecimal("12"));
        InterpretedRow rule = row();
        rule.setTelecomAmount(new BigDecimal("120000"));
        assertTrue(has(validator.validate(ai, rule, Map.of(), true), "telecomAmount", "error"));

        InterpretedRow ok = row();
        ok.setTelecomAmount(new BigDecimal("120000"));
        assertFalse(has(validator.validate(ok, rule, Map.of(), true), "telecomAmount", "error"));
    }

    /** 与规则值比只允许一元以内的差 */
    @Test
    void ruleValueComparedWithinOneYuan() {
        InterpretedRow rule = row();
        rule.setContractAmount(new BigDecimal("100000"));
        InterpretedRow near = row();
        near.setContractAmount(new BigDecimal("100000.5"));
        assertFalse(has(validator.validate(near, rule, Map.of(), true), "contractAmount", "error"));
        InterpretedRow off = row();
        off.setContractAmount(new BigDecimal("100002"));
        assertTrue(has(validator.validate(off, rule, Map.of(), true), "contractAmount", "error"));
    }

    /** 没有规则值时拿原表单元格文本比，这里才允许万元换算 */
    @Test
    void cellTextComparisonAllowsWanConversion() {
        InterpretedRow ai = row();
        ai.setAgreedPrice(new BigDecimal("120000"));
        assertFalse(has(validator.validate(ai, null, Map.of("约定金额（万元）", "12"), true), "agreedPrice", "error"));

        InterpretedRow wrong = row();
        wrong.setAgreedPrice(new BigDecimal("80000"));
        assertTrue(has(validator.validate(wrong, null, Map.of("约定金额（万元）", "12"), true), "agreedPrice", "error"));
    }

    /** 原表没有这一列：标黄由人判断，不能拿 AI 自己写的「来源文本」自证 */
    @Test
    void missingColumnIsWarnNotError() {
        InterpretedRow ai = row();
        ai.setInvoiced(new BigDecimal("50000"));
        ai.setAmountSources(Map.of("invoiced", "5"));
        List<RowValidator.Flag> flags = validator.validate(ai, null, Map.of(), true);
        assertTrue(has(flags, "invoiced", "warn"));
        assertFalse(has(flags, "invoiced", "error"));
    }

    /** 编造的金额：原表里没有这个数，AI 自己写的来源也不算数 */
    @Test
    void fabricatedAmountIsErrorEvenWithSelfClaimedSource() {
        InterpretedRow ai = row();
        ai.setContractAmount(new BigDecimal("123456"));
        ai.setAmountSources(Map.of("contractAmount", "12.3456")); // AI 自己编的来源，看着自洽
        assertTrue(has(validator.validate(ai, null, Map.of("公司签约金额（万元）", "9.9"), true), "contractAmount", "error"));
    }

    /** AI 判定「不导入」的行标黄、不静默跳过 */
    @Test
    void aiSkipBecomesWarn() {
        InterpretedRow ai = row();
        ai.setSkip(true);
        ai.setSkipReason("小计行");
        List<RowValidator.Flag> flags = validator.validate(ai, null, Map.of(), true);
        assertTrue(has(flags, "skip", "warn"));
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
    void skippedRowOnlyHasSkipWarn() {
        InterpretedRow row = row();
        row.setSkip(true);
        row.setTelecomAmount(new BigDecimal("12")); // 跳过的行不再逐项核对
        List<RowValidator.Flag> flags = validator.validate(row, null, Map.of(), true);
        assertTrue(flags.stream().allMatch(flag -> "skip".equals(flag.getField())));
    }

}
