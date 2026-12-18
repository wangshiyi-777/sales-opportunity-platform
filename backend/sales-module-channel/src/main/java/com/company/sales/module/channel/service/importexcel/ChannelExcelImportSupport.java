package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.dal.dataobject.importclue.ImportClueDO;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link ChannelExcelImportService} 的纯静态辅助：合计、按变化归类计数、时间线/线索整理、
 * 金额与编辑距离等无状态工具。抽出来仅为让主类瘦身，逻辑与行为完全不变。
 */
final class ChannelExcelImportSupport {

    private static final BigDecimal WAN = new BigDecimal("10000");

    private ChannelExcelImportSupport() {
    }

    /** 按变化说明归类计数：新项目、阶段推进、新签合同、新开票、新回款、价格变化、跟进 */
    static Map<String, Integer> stats(ExcelImportResultVO result) {
        Map<String, Integer> stats = new LinkedHashMap<>();
        for (String key : List.of("新项目", "阶段推进", "新签合同", "新开票", "新回款", "价格变化", "结算/回款通道", "跟进")) {
            stats.put(key, 0);
        }
        for (ExcelImportResultVO.Row out : result.getRows()) {
            if ("fail".equals(out.getAction())) {
                continue;
            }
            for (String change : out.getChanges()) {
                String key = change.startsWith("新建商机") ? "新项目"
                        : change.startsWith("阶段") ? "阶段推进"
                        : change.startsWith("新建本方合同") || change.startsWith("新建电信与客户合同") ? "新签合同"
                        : change.startsWith("补登已开票") ? "新开票"
                        : change.startsWith("补登已到账") ? "新回款"
                        : change.startsWith("成本价") || change.startsWith("留存利润") ? "价格变化"
                        : change.startsWith("结算方式") || change.startsWith("回款通道") ? "结算/回款通道"
                        : change.startsWith("记录跟进") ? "跟进" : null;
                if (key != null) {
                    stats.merge(key, 1, Integer::sum);
                }
            }
        }
        return stats;
    }

    /**
     * 本次导入「Excel 侧」的合计：合同额、已收、还欠，按渠道分。
     *
     * <p>系统做主账本以后，迁移是否算完成就看这张表和系统当前合计对不对得上
     * （见 {@code ChannelReconcileService}）。
     */
    static Map<String, Object> excelTotals(List<ChannelExcelImportService.ExcelRow> rows) {
        BigDecimal contract = BigDecimal.ZERO;
        BigDecimal received = BigDecimal.ZERO;
        // 欠款只看「商机状态 = 签约」的行：前道已经签完、还没跟我们签的，也欠着；未签约/跟进中的报价不算欠款
        BigDecimal owedAgreed = BigDecimal.ZERO;
        BigDecimal owedReceived = BigDecimal.ZERO;
        Map<String, BigDecimal[]> byChannel = new LinkedHashMap<>();
        for (ChannelExcelImportService.ExcelRow row : rows) {
            BigDecimal rowContract = row.contractAmount == null ? BigDecimal.ZERO : row.contractAmount;
            BigDecimal rowReceived = row.received == null ? BigDecimal.ZERO : row.received;
            BigDecimal rowAgreed = row.agreedPrice == null ? BigDecimal.ZERO : row.agreedPrice;
            contract = contract.add(rowContract);
            received = received.add(rowReceived);
            boolean won = "签约".equals(StrUtil.trim(row.status)) || row.companySigned();
            String name = StrUtil.isBlank(row.channel) ? "未指定渠道" : row.channel;
            BigDecimal[] cell = byChannel.computeIfAbsent(name,
                    key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            cell[0] = cell[0].add(rowContract);
            cell[1] = cell[1].add(rowReceived);
            if (won) {
                owedAgreed = owedAgreed.add(rowAgreed);
                owedReceived = owedReceived.add(rowReceived);
                cell[2] = cell[2].add(rowAgreed);
                cell[3] = cell[3].add(rowReceived);
            }
        }
        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("contract", contract);
        totals.put("received", received);
        totals.put("owed", owedAgreed.subtract(owedReceived));
        List<Map<String, Object>> channels = new ArrayList<>();
        byChannel.forEach((name, cell) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("channel", name);
            item.put("contract", cell[0]);
            item.put("received", cell[1]);
            item.put("owed", cell[2].subtract(cell[3]));
            channels.add(item);
        });
        totals.put("byChannel", channels);
        return totals;
    }

    /** 时间线与线索写入结果（不含「暂无进展」） */
    static void describeTimeline(RemarkTimeline.Result timeline, Map<String, String> usedFor,
                                 List<ImportClueDO> saved, ExcelImportResultVO.Row out) {
        for (RemarkTimeline.Entry entry : timeline.entries) {
            if (!entry.isEvent() && !entry.fixed) {
                continue;
            }
            ExcelImportResultVO.TimelineItem item = new ExcelImportResultVO.TimelineItem();
            item.setDate(entry.date);
            item.setDateText(entry.dateText);
            item.setKind(entry.kind);
            item.setText(entry.text);
            item.setAmount(entry.amount);
            item.setDoubtful(entry.doubtful);
            item.setDoubtReason(entry.doubtReason);
            item.setFixed(entry.fixed);
            item.setUsedFor(usedFor.get(entry.hash));
            item.setTextHash(entry.hash);
            out.getTimeline().add(item);
        }
        for (RemarkTimeline.Clue clue : timeline.clues) {
            ExcelImportResultVO.ClueItem item = new ExcelImportResultVO.ClueItem();
            item.setType(clue.type);
            item.setText(clue.text);
            item.setDate(clue.date);
            item.setValue(clue.value);
            if (saved != null) {
                for (ImportClueDO savedClue : saved) {
                    if (savedClue.getClueType().equals(clue.type) && savedClue.getClueText().equals(clue.text)) {
                        item.setId(savedClue.getId());
                        item.setStatus(savedClue.getStatus());
                        break;
                    }
                }
            }
            out.getClues().add(item);
        }
    }

    static Map<String, Object> nullable(Object... pairs) {
        Map<String, Object> map = new HashMap<>();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            Object value = pairs[index + 1];
            map.put((String) pairs[index], value instanceof BigDecimal decimal ? decimal.toPlainString() : value);
        }
        return map;
    }

    static boolean same(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    static String money(BigDecimal value) {
        if (value == null) {
            return "空";
        }
        return value.abs().compareTo(WAN) >= 0
                ? value.divide(WAN, 4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " 万"
                : value.stripTrailingZeros().toPlainString() + " 元";
    }

    /** 编辑距离 */
    static int distance(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1), previous[j - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length()];
    }
}
