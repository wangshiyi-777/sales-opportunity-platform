package com.company.sales.module.channel.service.importexcel.ai;

import cn.hutool.core.util.StrUtil;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 第 4 节：用代码核对 AI 结果，产出标记。error 必须处理才能提交，warn 可以直接接受。
 */
@Component
public class RowValidator {

    /** 与 STAGE_ORDER + lost 一致 */
    private static final Set<String> STAGES = Set.of("new", "discovery", "proposal", "quotation", "negotiation", "won", "lost");
    /** 与 OpportunityServiceImpl.SETTLEMENT_METHODS 一致 */
    private static final Set<String> SETTLEMENTS = Set.of("bidding", "cloud", "selection");
    /** 与 RemarkTimeline 的 kind 一致 */
    private static final Set<String> TIMELINE_KINDS = Set.of("receipt", "invoice", "sign", "won", "bid", "quote", "no_progress", "other", "ignore");
    private static final Set<String> CLUE_TYPES = Set.of("fee_points", "annual_fee", "payment_terms", "debt_hint", "debt_promise");
    /** 金额字段 → 中文名 */
    private static final Map<String, String> AMOUNT_FIELDS = new LinkedHashMap<>();
    /** 金额字段 → 原表列名（用于在原表里核对 AI 给的数字） */
    private static final Map<String, String[]> AMOUNT_COLUMNS = new LinkedHashMap<>();

    static {
        AMOUNT_FIELDS.put("telecomAmount", "电信签约金额");
        AMOUNT_FIELDS.put("costPrice", "成本价");
        AMOUNT_FIELDS.put("agreedPrice", "约定价");
        AMOUNT_FIELDS.put("contractAmount", "公司签约金额");
        AMOUNT_FIELDS.put("invoiced", "开票金额");
        AMOUNT_FIELDS.put("received", "收款金额");
        AMOUNT_COLUMNS.put("telecomAmount", new String[]{"电信签约金额（万元）", "电信签约金额"});
        AMOUNT_COLUMNS.put("costPrice", new String[]{"报价金额（万元）", "成本报价（万元）", "成本价"});
        AMOUNT_COLUMNS.put("agreedPrice", new String[]{"约定金额（万元）", "约定价"});
        AMOUNT_COLUMNS.put("contractAmount", new String[]{"公司签约金额（万元）", "公司签约金额"});
        AMOUNT_COLUMNS.put("invoiced", new String[]{"开票金额"});
        AMOUNT_COLUMNS.put("received", new String[]{"收款金额"});
    }

    @Data
    public static class Flag {
        private String field;
        /** warn / error */
        private String level;
        private String message;
        private Object ruleValue;
        private Object aiValue;
    }

    public List<Flag> validate(InterpretedRow ai, InterpretedRow rule, Map<String, String> rawCells, boolean aiProcessed) {
        List<Flag> flags = new ArrayList<>();
        if (ai == null) {
            add(flags, "row", "warn", "AI 未处理，退回规则解析", null, null);
            return flags;
        }
        if (Boolean.TRUE.equals(ai.getSkip())) {
            add(flags, "skip", "warn", "AI 认为这行不导入"
                    + (StrUtil.isBlank(ai.getSkipReason()) ? "" : "：" + ai.getSkipReason())
                    + "；如确认是真实项目，点「接受」按现有值导入，点「跳过」则不导入", null, null);
            return flags;
        }
        // 1. 金额核对（error）：有规则值就必须一元以内对上；没有规则值才拿原表单元格文本比（这里才允许万元换算）
        for (Map.Entry<String, String> entry : AMOUNT_FIELDS.entrySet()) {
            BigDecimal value = amount(ai, entry.getKey());
            if (value == null) {
                continue;
            }
            BigDecimal ruleValue = rule == null ? null : amount(rule, entry.getKey());
            String cellText = rawCell(rawCells, AMOUNT_COLUMNS.get(entry.getKey()));
            if (ruleValue != null) {
                // 规则值已经换算成元：只允许一元以内的差，不再套万元换算，否则 AI 忘换算（给 12 而不是 120000）也会通过
                if (!close(ruleValue, value)) {
                    add(flags, entry.getKey(), "error", "AI 给的" + entry.getValue() + "与表格不一致（表格："
                            + ruleValue.stripTrailingZeros().toPlainString() + " 元）", ruleValue, value);
                }
            } else if (cellText != null) {
                BigDecimal fromCell = parseSource(cellText);
                if (fromCell == null) {
                    // 单元格不是单个数字（如「19.89/15.13」「第一年4.7」）：没法自动核对，标黄由人判断
                    add(flags, entry.getKey(), "warn", "原表这一列不是单个数字（" + cellText + "），没法自动核对 AI 给的"
                            + entry.getValue(), null, value);
                } else if (!matches(fromCell, value)) {
                    add(flags, entry.getKey(), "error", "AI 给的" + entry.getValue() + "在原表对应列里找不到（原表："
                            + cellText + "）", fromCell, value);
                }
            } else {
                // 原表没有这一列：标黄由人判断，不能拿 AI 自己写的「来源文本」自证
                add(flags, entry.getKey(), "warn", "原表没有这一列，没法核对 AI 给的" + entry.getValue(), null, value);
            }
        }
        // 1b. AI 给的项目名要和原表「项目名称」一致（error）
        if (rule != null && StrUtil.isNotBlank(rule.getProject()) && StrUtil.isNotBlank(ai.getProject())
                && !norm(rule.getProject()).equals(norm(ai.getProject()))) {
            add(flags, "project", "error", "AI 改动了项目名，可能认错行", rule.getProject(), ai.getProject());
        }
        // 2. AI 与规则不一致（warn）
        mismatch(flags, "stage", "阶段", ai.getStage(), rule == null ? null : rule.getStage());
        mismatch(flags, "companySigned", "公司签约", ai.getCompanySigned(), rule == null ? null : rule.getCompanySigned());
        mismatch(flags, "contractAmount", "公司签约金额", ai.getContractAmount(), rule == null ? null : rule.getContractAmount());
        mismatch(flags, "agreedPrice", "约定价", ai.getAgreedPrice(), rule == null ? null : rule.getAgreedPrice());
        // 3. 收款 > 开票（warn）
        if (ai.getReceived() != null && ai.getInvoiced() != null && ai.getReceived().compareTo(ai.getInvoiced()) > 0) {
            add(flags, "received", "warn", "收款大于开票，可能是单位写错", ai.getInvoiced(), ai.getReceived());
        }
        // 4. 时间线日期
        LocalDate today = LocalDate.now();
        for (int index = 0; index < (ai.getTimeline() == null ? 0 : ai.getTimeline().size()); index++) {
            InterpretedRow.Timeline item = ai.getTimeline().get(index);
            LocalDate date = parseDate(item.getDate());
            if (date != null && date.isAfter(today)) {
                add(flags, "timeline[" + index + "].date", "warn", "时间线日期晚于今天", null, item.getDate());
            }
        }
        // 5. 枚举值
        if (StrUtil.isNotBlank(ai.getStage()) && !STAGES.contains(ai.getStage())) {
            add(flags, "stage", "error", "阶段不在取值表里", null, ai.getStage());
        }
        if (StrUtil.isNotBlank(ai.getSettlementMethod()) && !SETTLEMENTS.contains(ai.getSettlementMethod())) {
            add(flags, "settlementMethod", "error", "结算方式不在取值表里", null, ai.getSettlementMethod());
        }
        for (int index = 0; index < (ai.getTimeline() == null ? 0 : ai.getTimeline().size()); index++) {
            String kind = ai.getTimeline().get(index).getKind();
            if (StrUtil.isNotBlank(kind) && !TIMELINE_KINDS.contains(kind)) {
                add(flags, "timeline[" + index + "].kind", "error", "时间线类型不在取值表里", null, kind);
            }
        }
        // 6. 标了公司签约但没金额（warn）
        if (Boolean.TRUE.equals(ai.getCompanySigned()) && ai.getContractAmount() == null) {
            add(flags, "contractAmount", "warn", "标了公司签约但没有金额，不会建本方合同", null, null);
        }
        // 7. 线索
        for (int index = 0; index < (ai.getClues() == null ? 0 : ai.getClues().size()); index++) {
            InterpretedRow.Clue clue = ai.getClues().get(index);
            if (StrUtil.isNotBlank(clue.getType()) && !CLUE_TYPES.contains(clue.getType())) {
                add(flags, "clues[" + index + "].type", "error", "线索类型不在取值表里", null, clue.getType());
            }
            if ("payment_terms".equals(clue.getType()) && clue.getShares() != null) {
                BigDecimal total = BigDecimal.ZERO;
                for (InterpretedRow.Share share : clue.getShares()) {
                    total = total.add(share.getPercent() == null ? BigDecimal.ZERO : share.getPercent());
                }
                if (total.compareTo(new BigDecimal("100")) > 0) {
                    add(flags, "clues[" + index + "].shares", "warn", "分期比例合计超过 100%", null, total);
                }
            }
            if ("debt_promise".equals(clue.getType()) && clue.getPromiseDate() != null && clue.getDate() != null) {
                LocalDate promised = parseDate(clue.getPromiseDate());
                LocalDate said = parseDate(clue.getDate());
                if (promised != null && said != null && promised.isBefore(said)) {
                    add(flags, "clues[" + index + "].promiseDate", "warn", "还款承诺日期早于说这句话的日期", said, promised);
                }
            }
        }
        // 8. doubts
        for (InterpretedRow.Doubt doubt : ai.getDoubts() == null ? List.<InterpretedRow.Doubt>of() : ai.getDoubts()) {
            add(flags, doubt.getField(), "warn", "AI 不确定：" + doubt.getReason(), null, null);
        }
        // 9. 这行是 AI 未处理的
        if (!aiProcessed) {
            add(flags, "row", "warn", "AI 未处理，退回规则解析", null, null);
        }
        return flags;
    }

    private void mismatch(List<Flag> flags, String field, String label, Object aiValue, Object ruleValue) {
        if (aiValue == null || ruleValue == null) {
            return;
        }
        if (aiValue instanceof BigDecimal left && ruleValue instanceof BigDecimal right) {
            if (left.subtract(right).abs().compareTo(BigDecimal.ONE) <= 0) {
                return;
            }
        } else if (aiValue.equals(ruleValue)) {
            return;
        }
        add(flags, field, "warn", "AI 与规则不一致：" + label, ruleValue, aiValue);
    }

    private static BigDecimal amount(InterpretedRow row, String field) {
        if (row == null) {
            return null;
        }
        return switch (field) {
            case "telecomAmount" -> row.getTelecomAmount();
            case "costPrice" -> row.getCostPrice();
            case "agreedPrice" -> row.getAgreedPrice();
            case "contractAmount" -> row.getContractAmount();
            case "invoiced" -> row.getInvoiced();
            case "received" -> row.getReceived();
            default -> null;
        };
    }

    /** 原表文本与 AI 值是否对得上（原值 / ×10000 / ÷10000，误差 ≤ 1 元） */
    private static boolean matches(BigDecimal parsed, BigDecimal value) {
        if (parsed == null || value == null) {
            return false;
        }
        BigDecimal wan = new BigDecimal("10000");
        return close(parsed, value) || close(parsed.multiply(wan), value)
                || close(parsed.divide(wan, 2, java.math.RoundingMode.HALF_UP), value);
    }

    private static boolean close(BigDecimal left, BigDecimal right) {
        return left.subtract(right).abs().compareTo(BigDecimal.ONE) <= 0;
    }

    /** 原表单元格文本（列名去掉空白、统一括号后匹配） */
    private static String rawCell(Map<String, String> cells, String[] titles) {
        if (cells == null || cells.isEmpty() || titles == null) {
            return null;
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        cells.forEach((key, value) -> normalized.put(norm(key), value));
        for (String title : titles) {
            String value = normalized.get(norm(title));
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private static String norm(String value) {
        return value == null ? "" : value.replaceAll("\\s+", "").replace("(", "（").replace(")", "）").toLowerCase();
    }

    /** 原表文本换算成数字：「12」=12，「3万」「3w」=30000 */
    private static BigDecimal parseSource(String source) {
        if (StrUtil.isBlank(source)) {
            return null;
        }
        String text = source.trim().replace(",", "");
        boolean wan = text.contains("万") || text.toLowerCase().contains("w");
        text = text.replaceAll("[^0-9.\\-]", "");
        if (text.isEmpty() || ".".equals(text)) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(text);
            return wan ? value.multiply(new BigDecimal("10000")) : value;
        } catch (NumberFormatException error) {
            return null;
        }
    }

    private static LocalDate parseDate(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException error) {
            return null;
        }
    }

    private static void add(List<Flag> flags, String field, String level, String message, Object ruleValue, Object aiValue) {
        Flag flag = new Flag();
        flag.setField(field);
        flag.setLevel(level);
        flag.setMessage(message);
        flag.setRuleValue(ruleValue);
        flag.setAiValue(aiValue);
        flags.add(flag);
    }

}
