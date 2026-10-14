package com.company.sales.module.channel.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.dal.dataobject.model.AiModelDO;
import com.company.sales.module.ai.enums.model.AiModelTypeEnum;
import com.company.sales.module.ai.service.model.AiModelService;
import com.company.sales.module.ai.util.AiUtils;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAssistantRespVO;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 渠道业务助手：跟进/催办助手与经营摘要助手。
 *
 * <p>上下文在授权范围内确定性装配；叙述优先调用 Yudao AI 模块的默认对话模型生成，
 * 未配置模型或调用失败时回退到规则引擎文本。规则要点始终作为约束与兜底，不编造数据、
 * 不生成正式报价金额、不修改任何业务数据。每次调用写入 {@code channel_ai_run} 留痕。
 */
@Slf4j
@Service
public class ChannelAssistantService {

    /** 助手编码 */
    public static final String AGENT_FOLLOW_UP = "channel_followup";
    public static final String AGENT_SUMMARY = "channel_summary";
    /** 提示词版本 */
    private static final String PROMPT_VERSION_RULE = "rule-v1";
    private static final String PROMPT_VERSION_LLM = "llm-v1";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelReminderService reminderService;
    @Resource
    private ChannelDashboardService dashboardService;
    @Resource
    private AiRunMapper aiRunMapper;
    @Resource
    private AiModelService aiModelService;

    /**
     * 跟进/催办助手：基于商机当前数据给出下一步动作与风险要点。
     */
    public ChannelAssistantRespVO followUpAdvice(Long opportunityId) {
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();

        Map<String, Object> context = new LinkedHashMap<>();
        Map<String, Object> opp = jdbcTemplate.queryForMap(
                "SELECT name,stage,owner_user_id,last_follow_up_time,next_follow_up_time,next_action"
                        + " FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                opportunityId, tenant);
        context.put("opportunity", opp);

        List<String> highlights = new ArrayList<>();
        for (ChannelRiskRespVO risk : reminderService.risksForDashboard()) {
            if (opportunityId.equals(risk.getOpportunityId())) {
                highlights.add(risk.getTitle());
            }
        }
        Long pendingRequirement = count(
                "SELECT COUNT(*) FROM channel_requirement WHERE opportunity_id=? AND status='pending' AND tenant_id=? AND deleted=0",
                opportunityId, tenant);
        if (pendingRequirement > 0) {
            highlights.add("有 " + pendingRequirement + " 条需求/问题待客户确认");
        }
        Long openChange = count(
                "SELECT COUNT(*) FROM channel_change ch JOIN channel_project p ON p.id=ch.project_id AND p.tenant_id=ch.tenant_id"
                        + " WHERE p.opportunity_id=? AND ch.status IN ('draft','assessing','pending_confirmation') AND ch.tenant_id=? AND ch.deleted=0",
                opportunityId, tenant);
        if (openChange > 0) {
            highlights.add("有 " + openChange + " 条变更未完成评估/确认，暂不纳入交付范围");
        }
        BigDecimal overdue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)),0)"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own'"
                        + " WHERE c.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'"
                        + " AND p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE",
                BigDecimal.class, opportunityId, tenant);
        if (overdue != null && overdue.signum() > 0) {
            highlights.add("存在逾期未收 " + amount(overdue) + " 元，建议尽快催收");
        }
        if (highlights.isEmpty()) {
            highlights.add("暂无突出风险，按既定计划推进下一步跟进");
        }
        context.put("highlights", highlights);

        String fallback = buildFollowUpText(opp, highlights);
        LlmResult llm = callModel(
                "你是渠道商机管理平台的跟进/催办助手。请基于给定的商机数据，用简洁的中文给出"
                        + "下一步动作与风险提示。要求：只依据给定数据，不编造；不给出正式报价或合同金额；"
                        + "不修改任何业务数据；分点输出，语气专业克制。",
                "商机数据（JSON）：\n" + JsonUtils.toJsonString(context));
        String content = llm != null ? llm.content() : fallback;
        Long runId = recordRun(opportunityId, AGENT_FOLLOW_UP, context, content, highlights, llm);
        return buildResp(runId, AGENT_FOLLOW_UP, content, highlights);
    }

    /**
     * 经营摘要助手：基于经营看板数据生成一句话经营摘要与要点。
     */
    public ChannelAssistantRespVO businessSummary() {
        businessGuard.requirePermission("channel:assistant:query");
        ChannelDashboardRespVO summary = dashboardService.summary();

        List<String> highlights = new ArrayList<>();
        highlights.add("商机 " + nz(summary.getOpportunityCount()) + " 个，其中活跃 " + nz(summary.getActiveOpportunityCount()) + " 个");
        highlights.add("本方合同额 " + amount(summary.getOwnContractAmount()) + " 元");
        highlights.add("应收 " + amount(summary.getReceivableAmount()) + " 元，已收 " + amount(summary.getReceivedAmount()) + " 元");
        if (summary.getOverdueAmount() != null && summary.getOverdueAmount().signum() > 0) {
            highlights.add("逾期未收 " + amount(summary.getOverdueAmount()) + " 元，需重点催收");
        }
        if (summary.getRiskCounts() != null && !summary.getRiskCounts().isEmpty()) {
            StringBuilder risk = new StringBuilder("风险待办：");
            summary.getRiskCounts().forEach((kind, cnt) -> risk.append(kindText(kind)).append(" ").append(cnt).append("；"));
            highlights.add(risk.toString());
        }

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("opportunityCount", summary.getOpportunityCount());
        context.put("activeOpportunityCount", summary.getActiveOpportunityCount());
        context.put("ownContractAmount", summary.getOwnContractAmount());
        context.put("receivableAmount", summary.getReceivableAmount());
        context.put("receivedAmount", summary.getReceivedAmount());
        context.put("overdueAmount", summary.getOverdueAmount());
        context.put("riskCounts", summary.getRiskCounts());

        String fallback = buildSummaryText(highlights);
        LlmResult llm = callModel(
                "你是渠道经营平台的经营摘要助手。请基于给定的经营数据，用简洁的中文总结当前经营状况与"
                        + "主要风险，并给出关注建议。要求：只依据给定数据，不编造；不修改任何业务数据。",
                "经营数据（JSON）：\n" + JsonUtils.toJsonString(context));
        String content = llm != null ? llm.content() : fallback;
        Long runId = recordRun(null, AGENT_SUMMARY, context, content, highlights, llm);
        return buildResp(runId, AGENT_SUMMARY, content, highlights);
    }

    /**
     * 调用 Yudao AI 模块的默认对话模型；未配置模型或调用失败返回 null（由调用方回退规则引擎）。
     */
    private LlmResult callModel(String systemPrompt, String userPrompt) {
        try {
            AiModelDO model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            if (model == null) {
                return null;
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            List<Message> messages = new ArrayList<>();
            if (StrUtil.isNotBlank(systemPrompt)) {
                messages.add(new SystemMessage(systemPrompt));
            }
            messages.add(new UserMessage(userPrompt));
            ChatResponse response = chatModel.call(new Prompt(messages));
            String content = AiUtils.getChatResponseContent(response);
            if (StrUtil.isNotBlank(content)) {
                return new LlmResult(content, model.getId());
            }
        } catch (Exception error) {
            log.warn("[callModel][调用大模型失败，回退规则引擎：{}]", error.getMessage());
        }
        return null;
    }

    private String buildFollowUpText(Map<String, Object> opp, List<String> highlights) {
        StringBuilder text = new StringBuilder();
        text.append("【").append(opp.get("name")).append("】当前阶段：").append(stageText(String.valueOf(opp.get("stage")))).append("。");
        text.append("建议关注以下 ").append(highlights.size()).append(" 项：");
        for (int i = 0; i < highlights.size(); i++) {
            text.append("\n").append(i + 1).append(". ").append(highlights.get(i));
        }
        return text.toString();
    }

    private String buildSummaryText(List<String> highlights) {
        return "经营摘要：" + String.join("；", highlights) + "。";
    }

    private Long recordRun(Long opportunityId, String agentCode, Object inputRefs, String output,
                           List<String> highlights, LlmResult llm) {
        AiRunDO run = new AiRunDO();
        // opportunity_id / model_id 为非空列：经营摘要无具体商机用 0 表示；未接入大模型用 0 表示
        run.setOpportunityId(opportunityId == null ? 0L : opportunityId);
        run.setActorUserId(businessGuard.actor());
        run.setAgentCode(agentCode);
        run.setModelId(llm != null ? llm.modelId() : 0L);
        run.setPromptVersion(llm != null ? PROMPT_VERSION_LLM : PROMPT_VERSION_RULE);
        run.setInputReferences(JsonUtils.toJsonString(inputRefs));
        run.setOutputContent(output);
        run.setOutputReferences(JsonUtils.toJsonString(highlights));
        run.setStatus("succeeded");
        run.setAdoptionStatus("pending");
        run.setStartedTime(LocalDateTime.now());
        run.setEndedTime(LocalDateTime.now());
        aiRunMapper.insert(run);
        return run.getId();
    }

    private ChannelAssistantRespVO buildResp(Long runId, String agentCode, String content, List<String> highlights) {
        ChannelAssistantRespVO resp = new ChannelAssistantRespVO();
        resp.setRunId(runId);
        resp.setAgentCode(agentCode);
        resp.setContent(content);
        resp.setHighlights(highlights);
        resp.setGeneratedTime(LocalDateTime.now());
        return resp;
    }

    private Long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private String amount(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String nz(Long value) {
        return String.valueOf(value == null ? 0 : value);
    }

    private String stageText(String stage) {
        return switch (stage == null ? "" : stage) {
            case "new" -> "新建";
            case "discovery" -> "需求沟通";
            case "proposal" -> "方案迭代";
            case "quotation" -> "报价";
            case "negotiation" -> "招标/谈判";
            case "won" -> "赢单";
            case "lost" -> "丢单";
            default -> stage;
        };
    }

    private String kindText(String kind) {
        return switch (kind == null ? "" : kind) {
            case "stale_opportunity" -> "商机停滞";
            case "solution_feedback" -> "方案无反馈";
            case "quote_feedback" -> "报价无反馈";
            case "own_contract_unsigned" -> "本方合同未签";
            case "overdue_receivable" -> "逾期回款";
            case "unconfirmed_change" -> "变更未确认";
            default -> kind;
        };
    }

    private record LlmResult(String content, Long modelId) {
    }
}
