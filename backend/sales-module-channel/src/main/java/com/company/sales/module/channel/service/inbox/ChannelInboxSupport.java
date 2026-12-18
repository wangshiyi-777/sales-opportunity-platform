package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.module.channel.service.permission.ChannelAccessContext;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link ChannelInboxService} 的纯静态辅助：按文件名猜 MIME、判断是否纯文本、解析附件编号、
 * 待办卡片转 Map、拼装解析提示词、列表财务卡片脱敏。抽出来仅为让主类瘦身。
 */
final class ChannelInboxSupport {

    /** 财务 / 欠款类卡片：非本单商务或财务关系时，金额必须抹空。 */
    private static final Set<String> FINANCE_KINDS = Set.of("finance_check", "finance_invoice", "debt_promise");

    private ChannelInboxSupport() {
    }

    static String mimeFromName(String name) {
        String lower = name == null ? "" : name.toLowerCase();
        int dot = lower.lastIndexOf('.');
        String ext = dot < 0 ? "" : lower.substring(dot + 1);
        return switch (ext) {
            case "txt", "md", "log", "json", "xml", "yml", "yaml", "csv", "tsv", "ini", "conf" -> "text/plain";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
            case "pdf" -> "application/pdf";
            case "png" -> "image/png";
            case "jpg", "jpeg" -> "image/jpeg";
            default -> "";
        };
    }

    static boolean isPlainText(String type, String name) {
        if (type.startsWith("text/")) {
            return true;
        }
        String lower = name == null ? "" : name.toLowerCase();
        return lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".log")
                || lower.endsWith(".json") || lower.endsWith(".xml") || lower.endsWith(".csv");
    }

    static List<Long> parseIds(String fileIds) {
        List<Long> ids = new ArrayList<>();
        if (StrUtil.isBlank(fileIds)) {
            return ids;
        }
        String plain = fileIds.replace("[", "").replace("]", "").replace("\"", "");
        for (String part : plain.split(",")) {
            try {
                long id = Long.parseLong(part.trim());
                if (id > 0) {
                    ids.add(id);
                }
            } catch (NumberFormatException ignored) {
                // 非数字片段忽略
            }
        }
        return ids;
    }

    static Map<String, Object> toCard(ChannelInboxService.InboxParse.Card card) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("kind", card.kind());
        map.put("title", card.title());
        map.put("content", card.content());
        map.put("amount", card.amount());
        map.put("dueDate", card.dueDate());
        map.put("checked", true);
        return map;
    }

    static String prompt(Map<Long, String> candidates) {
        StringBuilder list = new StringBuilder();
        candidates.forEach((id, name) -> list.append(id).append('=').append(name).append('\n'));
        return """
                你是销售助理。把用户丢来的一段消息拆成若干条待办卡片，并判断属于哪个商机。
                只输出 JSON：
                {"opportunityId": 数字或 null, "confidence": 0-100,
                 "cards": [{"kind": "follow_up|delivery_item|finance_check|finance_invoice|new_opportunity|debt_promise",
                            "title": "一句话", "content": "细节", "amount": 数字或 null, "dueDate": "yyyy-MM-dd 或 null"}]}
                规则：kind=follow_up 记一笔；delivery_item 客户提的修改；finance_check 请查是否到账；
                finance_invoice 通知开票；new_opportunity 新线索（当前还没有商机）；debt_promise 电信/渠道口头承诺还款。
                约定还款日放 dueDate（格式 yyyy-MM-dd，认不出就给 null）。认定不了就 opportunityId 给 null。
                候选商机（编号=名称）：
                """ + list;
    }

    /**
     * 列表脱敏：当前人对 matched_opportunity_id 的关系非商务也非财务时，
     * 抹空 finance/debt 卡片的金额，并把行级 canAdoptFinance 置为 false。
     *
     * @param rows          列表原始行（原地修改）
     * @param actor         当前用户
     * @param boss          是否总控（总控不脱敏）
     * @param accessContext 关系判定
     */
    static void maskFinanceCards(List<Map<String, Object>> rows, Long actor, boolean boss,
                                 ChannelAccessContext accessContext) {
        if (rows == null) {
            return;
        }
        for (Map<String, Object> row : rows) {
            Long opportunityId = asLong(row.get("matched_opportunity_id"));
            boolean allowed = boss || opportunityId == null;
            if (!allowed) {
                ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, actor);
                allowed = relation == ChannelAccessContext.Relation.COMMERCIAL
                        || relation == ChannelAccessContext.Relation.FINANCE;
            }
            row.put("canAdoptFinance", allowed);
            if (allowed) {
                continue;
            }
            Object payload = row.get("parsed_payload");
            if (payload != null) {
                row.put("parsed_payload", maskFinanceAmounts(payload.toString()));
            }
        }
    }

    /** 递归抹空财务 / 欠款卡片的 amount，其余卡片原样保留。 */
    static String maskFinanceAmounts(String payloadJson) {
        if (StrUtil.isBlank(payloadJson)) {
            return payloadJson;
        }
        try {
            JSONArray array = JSONUtil.parseArray(payloadJson);
            for (int index = 0; index < array.size(); index++) {
                JSONObject card = array.getJSONObject(index);
                String kind = card.getStr("kind");
                if (kind != null && FINANCE_KINDS.contains(kind)) {
                    card.set("amount", null);
                }
            }
            return array.toString();
        } catch (RuntimeException error) {
            return payloadJson;
        }
    }

    private static Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
