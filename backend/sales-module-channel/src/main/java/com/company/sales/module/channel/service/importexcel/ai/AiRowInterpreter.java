package com.company.sales.module.channel.service.importexcel.ai;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 逐行理解：一批行交给默认对话模型，返回标准结构（§3.2）。
 *
 * <p>提示词里只写现有枚举值、不编造、只输出 JSON 数组；取值表从代码常量生成，避免两边不一致。
 */
@Slf4j
@Component
public class AiRowInterpreter {

    public static final String PROMPT_VERSION = "excel-import-v1";
    /** 已有渠道/客户名称列表上限 */
    private static final int NAME_LIMIT = 300;
    /** 用户修正例子条数 */
    private static final int FEEDBACK_LIMIT = 20;

    @Resource private ChannelAgentLlmClient llmClient;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 一批行；返回与入参顺序一致的结果（AI 未处理时元素为 null） */
    public BatchResult interpret(List<ImportRowSource.RawRow> rows, LocalDate importDate) {
        if (rows == null || rows.isEmpty()) {
            return new BatchResult(null, List.of(), null);
        }
        // 带上调用方标识：它同时是智能体类型，「调用流水」按它归到「导入识别」
        AfvAiGuard.setContext(new AfvAiGuard.CallContext("import_rows", "import_batch", null, null));
        ChannelAgentLlmClient.JsonCall<List<InterpretedRow>> call;
        try {
            call = llmClient.callForArray(systemPrompt(), userPrompt(rows, importDate), InterpretedRow.class);
        } finally {
            AfvAiGuard.clearContext();
        }
        if (call.value() == null) {
            log.warn("[AiRowInterpreter][这一批 {} 行 AI 未处理，改用规则解析]", rows.size());
            return new BatchResult(call.llm(), List.of(), null);
        }
        return new BatchResult(call.llm(), call.value(), null);
    }

    public record BatchResult(ChannelAgentLlmClient.LlmResult llm, List<InterpretedRow> rows, String error) {
    }

    private String systemPrompt() {
        return "你在把渠道经营 Excel 的每一行理解成标准结构。要求：\n"
                + "1. 只输出 JSON 数组，每个元素对应一行，字段固定：\n"
                + "   sheet, rowNo, skip, skipReason, channels(数组，只放渠道，回款通道放 collectionAgent), customer, project,\n"
                + "   stage, companySigned, telecomAmount, costPrice, agreedPrice, contractAmount, invoiced, received, retained,\n"
                + "   settlementMethod, collectionAgent, amountSources(每个金额对应的原单元格文本), timeline(数组), clues(数组), doubts(数组)。\n"                + "2. sheet 与 rowNo 必须原样照抄输入里的工作表名与行号，数量、顺序都要与输入一一对应；不允许漏行、换行。\n"
                + "3. 金额一律换算成「元」：列名带「万元」的乘 10000；原文写「3万」「3w」的同样换算。\n"
                + "4. stage 只能取：" + String.join("/", "new", "discovery", "proposal", "quotation", "negotiation", "won", "lost") + "。\n"
                + "5. settlementMethod 只能取：bidding(招投标)/cloud(云公司)/selection(甄选) 或 null；「经季总回款」= selection + collectionAgent 季总。\n"
                + "6. timeline[].kind 只能取：receipt/invoice/sign/won/bid/quote/no_progress/other。\n"
                + "7. clues[].type 只能取：fee_points/annual_fee/payment_terms/debt_hint/debt_promise。\n"
                + "8. 年份推断：最新一条备注取导入当年（月份大于当月则取上一年），往前跨度超过 3 个月视为跨年；还款承诺日期允许是将来的日期。\n"
                + "9. 不允许编造：认不出就填 null，并在 doubts 里说明原因（{field, reason}）。\n";
    }

    private String userPrompt(List<ImportRowSource.RawRow> rows, LocalDate importDate) {
        StringBuilder text = new StringBuilder();
        text.append("导入日期：").append(importDate == null ? LocalDate.now() : importDate).append("\n");
        List<String> names = knownNames();
        if (!names.isEmpty()) {
            text.append("已有渠道/客户名称（仅作写法参考，不要改动归属/客户/项目名的原文）：").append(String.join("、", names)).append("\n");
        }
        List<String> feedback = recentFeedback();
        if (!feedback.isEmpty()) {
            text.append("用户以前的修正例子：\n");
            for (String item : feedback) {
                text.append("  ").append(item).append("\n");
            }
        }
        text.append("本批 ").append(rows.size()).append(" 行，每行带 sheet 与 rowNo（必须原样回填）：\n");
        for (ImportRowSource.RawRow row : rows) {
            text.append("{\"sheet\":").append(JsonUtils.toJsonString(row.getSheet()))
                    .append(",\"rowNo\":").append(row.getRowNo())
                    .append(",\"cells\":").append(JsonUtils.toJsonString(row.getCells())).append("}\n");
        }
        return text.toString();
    }

    private List<String> knownNames() {
        List<String> names = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT name FROM channel_party WHERE tenant_id=? AND deleted=0"
                + " ORDER BY id DESC LIMIT " + NAME_LIMIT, ChannelTenantContext.tenantId())) {
            names.add(String.valueOf(row.get("name")));
        }
        return names;
    }

    private List<String> recentFeedback() {
        List<String> items = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT field, raw_text, ai_value, final_value FROM channel_import_feedback"
                + " WHERE tenant_id=? AND deleted=0 ORDER BY id DESC LIMIT " + FEEDBACK_LIMIT, ChannelTenantContext.tenantId())) {
            items.add("「" + StrUtil.blankToDefault((String) row.get("raw_text"), "") + "」"
                    + row.get("field") + " 由「" + StrUtil.blankToDefault((String) row.get("ai_value"), "") + "」改为「"
                    + StrUtil.blankToDefault((String) row.get("final_value"), "") + "」");
        }
        return items;
    }

    /** 空行判断：整行没有值 */
    public static boolean blank(Map<String, Object> row) {
        if (row == null) {
            return true;
        }
        for (Object value : new LinkedHashMap<>(row).values()) {
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                return false;
            }
        }
        return true;
    }

}
