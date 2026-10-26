package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.service.importexcel.ai.InterpretedRow;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 规则解释器：把现有 {@code parse()} 的 ExcelRow + {@link RemarkTimeline} 结果，转成 §3.2 的标准结构。
 * 与 AiRowInterpreter 输出同一个结构，互为对照与后备。
 */
@Component
public class RuleRowInterpreter {

    public InterpretedRow interpret(ChannelExcelImportService.ExcelRow row, RemarkTimeline.Result timeline) {
        InterpretedRow result = new InterpretedRow();
        result.setSheet(row.sheet);
        result.setRowNo(row.rowNo);
        result.setCustomer(row.customer);
        result.setProject(row.project);
        result.setChannels(channels(row.channel));
        result.setChannelText(row.channel);
        result.setLatest(row.latest);
        result.setRemark(row.remark);
        result.setDevMode(row.devMode);
        result.setDevStatus(row.devStatus);
        result.setStage(row.targetStage());
        result.setCompanySigned(row.companySigned());
        result.setTelecomAmount(row.telecomAmount);
        result.setCostPrice(row.costPrice);
        result.setAgreedPrice(row.agreedPrice);
        result.setContractAmount(row.contractAmount);
        result.setInvoiced(row.invoiced);
        result.setReceived(row.received);
        result.setRetained(row.retained);
        result.setSettlementMethod(settlement(row.settlement));
        result.setCollectionAgent(collectionAgent(row.channel));
        result.setTimeline(timeline(timeline));
        result.setClues(clues(timeline));
        return result;
    }

    private static List<InterpretedRow.Timeline> timeline(RemarkTimeline.Result timeline) {
        List<InterpretedRow.Timeline> items = new ArrayList<>();
        for (RemarkTimeline.Entry entry : timeline.entries) {
            InterpretedRow.Timeline item = new InterpretedRow.Timeline();
            item.setDate(entry.date == null ? null : entry.date.toString());
            item.setDateText(entry.dateText);
            item.setKind(entry.kind);
            item.setAmount(entry.amount);
            item.setText(entry.text);
            items.add(item);
        }
        return items;
    }

    private static List<InterpretedRow.Clue> clues(RemarkTimeline.Result timeline) {
        List<InterpretedRow.Clue> items = new ArrayList<>();
        for (RemarkTimeline.Clue clue : timeline.clues) {
            InterpretedRow.Clue item = new InterpretedRow.Clue();
            item.setType(clue.type);
            item.setText(clue.text);
            item.setDate(clue.date == null ? null : clue.date.toString());
            item.setPoints(clue.value);
            // 分期比例、承诺日期在采纳时按原文重新解析（与现有线索逻辑一致）
            items.add(item);
        }
        return items;
    }

    /** 归属拆成渠道列表；回款通道（季总）不进这里 */
    private static List<String> channels(String channel) {
        List<String> result = new ArrayList<>();
        for (String name : StrUtil.split(StrUtil.blankToDefault(channel, ""), '/')) {
            String trimmed = name.trim();
            if (StrUtil.isNotBlank(trimmed) && !ChannelExcelImportService.COLLECTION_AGENTS.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /** 归属里的回款通道（季总） */
    private static String collectionAgent(String channel) {
        for (String name : StrUtil.split(StrUtil.blankToDefault(channel, ""), '/')) {
            String trimmed = name.trim();
            if (ChannelExcelImportService.COLLECTION_AGENTS.contains(trimmed)) {
                return trimmed;
            }
        }
        return null;
    }

    private static String settlement(String text) {
        String value = StrUtil.blankToDefault(text, "");
        if (value.contains("招投标") || value.contains("招标")) {
            return "bidding";
        }
        if (value.contains("云")) {
            return "cloud";
        }
        if (value.contains("甄选")) {
            return "selection";
        }
        return null;
    }

}
