package com.company.sales.module.channel.service.assistant;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import com.company.sales.module.channel.controller.admin.assistant.vo.*;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementSaveReqVO;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.SolutionDraftReqVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.dal.mysql.aitoolcall.AiToolCallMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
import com.company.sales.module.channel.service.proposal.ChannelProposalService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import com.company.sales.module.channel.service.requirement.RequirementService;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 渠道业务助手：跟进/催办、经营摘要、沟通纪要、方案助手。
 *
 * <p>上下文在授权范围内确定性装配；叙述优先调用 渠道商机管理平台 AI 模块的默认对话模型生成，
 * 未配置模型或调用失败时回退到规则引擎。规则要点始终作为约束与兜底，不编造数据、
 * 不生成正式报价金额。AI 产出的草稿由人工确认后再落库，全程写入 {@code channel_ai_run}
 * 与 {@code channel_ai_tool_call} 留痕。
 */
@Slf4j
@Service
public class ChannelAssistantService {

    public static final String AGENT_FOLLOW_UP = "channel_followup";
    public static final String AGENT_SUMMARY = "channel_summary";
    public static final String AGENT_MEETING_MINUTES = "channel_meeting_minutes";
    public static final String AGENT_SOLUTION = "channel_solution";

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
    private RequirementService requirementService;
    @Resource
    private ChannelProposalService channelProposalService;
    @Resource
    private AiRunMapper aiRunMapper;
    @Resource
    private AiToolCallMapper aiToolCallMapper;
    @Resource
    private com.company.sales.module.channel.service.ai.ChannelAgentLlmClient llmClient;

    // ============================== 跟进 / 催办助手 ==============================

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
        for (ChannelRiskRespVO risk : reminderService.risksForOpportunity(opportunityId)) {
            highlights.add(risk.getTitle());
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
        BigDecimal overdue = businessGuard.hasPermission("channel:finance:contract") ? jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)),0)"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own'"
                        + " WHERE c.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'"
                        + " AND p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE",
                BigDecimal.class, opportunityId, tenant) : null;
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
        return buildResp(runId, AGENT_FOLLOW_UP, content, highlights, llm != null, fallbackReason());
    }

    // ============================== 经营摘要助手 ==============================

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
        return buildResp(runId, AGENT_SUMMARY, content, highlights, llm != null, fallbackReason());
    }

    // ============================== 沟通纪要助手 ==============================

    public ChannelMeetingMinutesRespVO meetingMinutes(ChannelMeetingMinutesReqVO req) {
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(req.getOpportunityId(), false);
        Long tenant = ChannelTenantContext.tenantId();

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("opportunityId", req.getOpportunityId());
        context.put("text", req.getText());
        List<Map<String, Object>> confirmed = jdbcTemplate.queryForList(
                "SELECT title,content FROM channel_requirement WHERE opportunity_id=? AND status='confirmed' AND tenant_id=? AND deleted=0",
                req.getOpportunityId(), tenant);
        context.put("confirmedRequirements", confirmed);

        JsonCall<MeetingMinutesResult> call = callModelForJson(
                "你是渠道商机管理平台的沟通纪要助手。请从给定的会议/沟通记录中提取："
                        + "需求（needs）、待确认问题（questions）、下一步动作（nextActions）。"
                        + "只输出 JSON，不要输出其它内容，格式："
                        + "{\"needs\":[{\"title\":\"\",\"content\":\"\"}],\"questions\":[{\"title\":\"\",\"content\":\"\"}],"
                        + "\"nextActions\":[\"\"]}。不得编造记录中没有的信息。",
                "沟通记录：\n" + req.getText(), MeetingMinutesResult.class);
        MeetingMinutesResult result = call.value();
        LlmResult llm = call.llm();
        if (result == null) {
            result = heuristicMinutes(req.getText());
        }

        ChannelMeetingMinutesRespVO resp = new ChannelMeetingMinutesRespVO();
        resp.setNeeds(nvl(result.getNeeds()));
        resp.setQuestions(nvl(result.getQuestions()));
        resp.setNextActions(nvl(result.getNextActions()));

        List<String> highlights = new ArrayList<>();
        resp.getNeeds().forEach(item -> highlights.add("需求：" + item.getTitle()));
        resp.getQuestions().forEach(item -> highlights.add("待确认：" + item.getTitle()));
        resp.getNextActions().forEach(action -> highlights.add("下一步：" + action));
        String output = JsonUtils.toJsonString(resp);
        Long runId = recordRun(req.getOpportunityId(), AGENT_MEETING_MINUTES, context, output, highlights, llm);
        resp.setRunId(runId);
        return resp;
    }

    @Transactional(rollbackFor = Exception.class)
    public List<Long> adoptRequirements(ChannelAdoptRequirementReqVO req) {
        businessGuard.requirePermission("channel:requirement:create");
        businessGuard.requireOpportunity(req.getOpportunityId(), true);
        AiRunDO run = requireRun(req.getRunId(), req.getOpportunityId(), AGENT_MEETING_MINUTES);
        List<Long> ids = new ArrayList<>();
        int sequence = 0;
        for (ChannelAdoptRequirementReqVO.Item item : req.getItems()) {
            RequirementSaveReqVO save = new RequirementSaveReqVO();
            save.setOpportunityId(req.getOpportunityId());
            save.setKind("question".equals(item.getKind()) ? "question" : "requirement");
            save.setTitle(item.getTitle());
            save.setContent(item.getContent());
            save.setStatus("pending");
            save.setOwnerUserId(businessGuard.actor());
            Long id = requirementService.createRequirement(save);
            ids.add(id);
            recordToolCall(run.getId(), ++sequence, "requirement.create", "write",
                    Map.of("kind", save.getKind(), "title", item.getTitle()),
                    "创建需求/问题草稿", Map.of("requirementId", id));
        }
        markRunAdopted(run, "采纳沟通纪要生成 " + ids.size() + " 条需求/问题草稿");
        return ids;
    }

    // ============================== 方案助手 ==============================

    public ChannelSolutionDraftRespVO solutionDraft(Long opportunityId) {
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();

        List<Map<String, Object>> confirmed = jdbcTemplate.queryForList(
                "SELECT id,title,content FROM channel_requirement WHERE opportunity_id=? AND status='confirmed' AND tenant_id=? AND deleted=0"
                        + " ORDER BY id",
                opportunityId, tenant);
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("opportunityId", opportunityId);
        context.put("confirmedRequirements", confirmed);

        JsonCall<SolutionResult> call = callModelForJson(
                "你是渠道商机管理平台的方案助手。请基于给定的已确认需求，生成方案标题与功能清单草稿。"
                        + "只输出 JSON，不要输出其它内容，格式："
                        + "{\"title\":\"\",\"items\":[{\"moduleName\":\"\",\"name\":\"\",\"description\":\"\"}]}。"
                        + "不得编造已确认需求之外的功能。",
                "已确认需求（JSON）：\n" + JsonUtils.toJsonString(confirmed), SolutionResult.class);
        SolutionResult result = call.value();
        LlmResult llm = call.llm();
        if (result == null || result.getItems() == null || result.getItems().isEmpty()) {
            result = heuristicSolution(confirmed);
        }

        ChannelSolutionDraftRespVO resp = new ChannelSolutionDraftRespVO();
        resp.setTitle(StrUtil.blankToDefault(result.getTitle(), "方案草稿"));
        resp.setItems(result.getItems() == null ? new ArrayList<>() : result.getItems());

        List<String> highlights = new ArrayList<>();
        resp.getItems().forEach(item -> highlights.add("功能：" + item.getName()));
        String output = JsonUtils.toJsonString(resp);
        Long runId = recordRun(opportunityId, AGENT_SOLUTION, context, output, highlights, llm);
        resp.setRunId(runId);
        return resp;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long adoptSolution(ChannelAdoptSolutionReqVO req) {
        businessGuard.requirePermission("channel:solution-version:create");
        businessGuard.requireOpportunity(req.getOpportunityId(), true);
        AiRunDO run = requireRun(req.getRunId(), req.getOpportunityId(), AGENT_SOLUTION);

        SolutionDraftReqVO draft = new SolutionDraftReqVO();
        draft.setOpportunityId(req.getOpportunityId());
        draft.setTitle(req.getTitle());
        List<SolutionDraftReqVO.Item> items = new ArrayList<>();
        for (ChannelSolutionDraftRespVO.Item item : req.getItems()) {
            SolutionDraftReqVO.Item target = new SolutionDraftReqVO.Item();
            target.setModuleName(StrUtil.blankToDefault(item.getModuleName(), "通用"));
            target.setName(item.getName());
            target.setDescription(item.getDescription());
            items.add(target);
        }
        draft.setItems(items);
        Long id = channelProposalService.saveSolutionDraft(draft);
        recordToolCall(run.getId(), 1, "solution.create", "write",
                Map.of("title", req.getTitle(), "itemCount", items.size()), "创建方案草稿", Map.of("solutionVersionId", id));
        markRunAdopted(run, "采纳方案助手生成方案草稿");
        return id;
    }

    // ============================== 内部：LLM / 留痕 / 兜底 ==============================

    private LlmResult callModel(String systemPrompt, String userPrompt) {
        // 带上调用方标识：不带的话调用监控里会显示成「未知」
        AfvAiGuard.setContext(new AfvAiGuard.CallContext("assistant", null, null, null));
        try {
            ChannelAgentLlmClient.LlmResult result = llmClient.call(systemPrompt, userPrompt);
            return result == null ? null : new LlmResult(result.content(), result.modelId());
        } finally {
            AfvAiGuard.clearContext();
        }
    }

    /**
     * 调用模型并解析 JSON。结果与模型信息一起返回（不能放在单例字段里，否则并发请求会互相覆盖）。
     * 解析失败时 llm 置空，表示最终采用规则引擎结果。
     */
    private <T> JsonCall<T> callModelForJson(String systemPrompt, String userPrompt, Class<T> clazz) {
        AfvAiGuard.setContext(new AfvAiGuard.CallContext("assistant", null, null, null));
        ChannelAgentLlmClient.JsonCall<T> call;
        try {
            call = llmClient.callForJson(systemPrompt, userPrompt, clazz);
        } finally {
            AfvAiGuard.clearContext();
        }
        ChannelAgentLlmClient.LlmResult result = call.llm();
        // 解析失败时模型信息必须置空：调用方靠「模型信息为空」判断走了规则兜底，
        // 否则用规则生成的内容会被记成「模型生成」（带上模型编号与提示词版本）
        if (call.value() == null) {
            return new JsonCall<>(null, null);
        }
        return new JsonCall<>(call.value(), result == null ? null : new LlmResult(result.content(), result.modelId()));
    }

    private String extractJson(String content) {
        int start = content.indexOf('{');
        int end = content.lastIndexOf('}');
        return (start >= 0 && end > start) ? content.substring(start, end + 1) : content;
    }

    private MeetingMinutesResult heuristicMinutes(String text) {
        MeetingMinutesResult result = new MeetingMinutesResult();
        List<ChannelMeetingMinutesRespVO.Item> needs = new ArrayList<>();
        List<ChannelMeetingMinutesRespVO.Item> questions = new ArrayList<>();
        List<String> nextActions = new ArrayList<>();
        for (String raw : text.split("[\n\r。；;]")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                continue;
            }
            if (line.contains("?") || line.contains("？") || line.contains("待确认") || line.contains("确认")) {
                questions.add(item(line));
            } else if (line.contains("下一步") || line.contains("跟进") || line.contains("安排") || line.contains("待办")) {
                nextActions.add(line);
            } else {
                needs.add(item(line));
            }
        }
        result.setNeeds(needs);
        result.setQuestions(questions);
        result.setNextActions(nextActions);
        return result;
    }

    private ChannelMeetingMinutesRespVO.Item item(String title) {
        ChannelMeetingMinutesRespVO.Item item = new ChannelMeetingMinutesRespVO.Item();
        item.setTitle(title.length() > 50 ? title.substring(0, 50) : title);
        item.setContent(title);
        return item;
    }

    private SolutionResult heuristicSolution(List<Map<String, Object>> confirmed) {
        SolutionResult result = new SolutionResult();
        result.setTitle("方案草稿");
        List<ChannelSolutionDraftRespVO.Item> items = new ArrayList<>();
        for (Map<String, Object> req : confirmed) {
            ChannelSolutionDraftRespVO.Item item = new ChannelSolutionDraftRespVO.Item();
            item.setModuleName("通用");
            item.setName(String.valueOf(req.get("title")));
            item.setDescription(req.get("content") == null ? null : String.valueOf(req.get("content")));
            items.add(item);
        }
        result.setItems(items);
        return result;
    }

    private Long recordRun(Long opportunityId, String agentCode, Object inputRefs, String output,
                           List<String> highlights, LlmResult llm) {
        AiRunDO run = new AiRunDO();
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

    /**
     * 校验待采纳的 AI 结果：必须属于同一商机、同一助手、由当前用户发起、运行成功且尚未处理。
     */
    private AiRunDO requireRun(Long runId, Long opportunityId, String agentCode) {
        AiRunDO run = aiRunMapper.selectById(runId);
        if (run == null) {
            throw exception(AI_RUN_NOT_EXISTS);
        }
        if (!Objects.equals(run.getOpportunityId(), opportunityId) || !Objects.equals(run.getAgentCode(), agentCode)
                || !Objects.equals(run.getActorUserId(), businessGuard.actor()) || !"succeeded".equals(run.getStatus())
                || !"pending".equals(run.getAdoptionStatus())) {
            throw exception(AI_RUN_MISMATCH);
        }
        return run;
    }

    private void markRunAdopted(AiRunDO run, String result) {
        // 条件更新：并发重复采纳时只有一次成功，其余回滚
        int rows = aiRunMapper.update(null, new LambdaUpdateWrapper<AiRunDO>()
                .eq(AiRunDO::getId, run.getId()).eq(AiRunDO::getAdoptionStatus, "pending")
                .set(AiRunDO::getAdoptionStatus, "accepted")
                .set(AiRunDO::getAdoptedBy, businessGuard.actor())
                .set(AiRunDO::getAdoptedTime, LocalDateTime.now())
                .set(AiRunDO::getAdoptionResult, JsonUtils.toJsonString(Map.of("result", result))));
        if (rows != 1) {
            throw exception(AI_RUN_MISMATCH);
        }
    }

    private void recordToolCall(Long runId, int sequenceNo, String toolCode, String operation,
                                Object input, String preview, Object output) {
        AiToolCallDO call = new AiToolCallDO();
        call.setAiRunId(runId);
        call.setSequenceNo(sequenceNo);
        call.setToolCode(toolCode);
        call.setOperation(operation);
        call.setInputSnapshot(JsonUtils.toJsonString(input));
        call.setPreviewSnapshot(JsonUtils.toJsonString(Map.of("preview", preview)));
        call.setOutputSnapshot(JsonUtils.toJsonString(output));
        call.setStatus("succeeded");
        call.setConfirmedBy(businessGuard.actor());
        call.setConfirmedTime(LocalDateTime.now());
        call.setStartedTime(LocalDateTime.now());
        call.setEndedTime(LocalDateTime.now());
        call.setRequestKey(UUID.randomUUID().toString());
        aiToolCallMapper.insert(call);
    }

    private ChannelAssistantRespVO buildResp(Long runId, String agentCode, String content, List<String> highlights) {
        return buildResp(runId, agentCode, content, highlights, true, null);
    }

    /** source=rules 时说明「这段是按规则生成的，AI 没调通」，前端要提示出来 */
    private ChannelAssistantRespVO buildResp(Long runId, String agentCode, String content, List<String> highlights,
                                             boolean fromAi, String fallbackReason) {
        ChannelAssistantRespVO resp = new ChannelAssistantRespVO();
        resp.setRunId(runId);
        resp.setAgentCode(agentCode);
        resp.setContent(content);
        resp.setHighlights(highlights);
        resp.setGeneratedTime(LocalDateTime.now());
        resp.setSource(fromAi ? "ai" : "rules");
        resp.setFallbackReason(fromAi ? null : fallbackReason);
        return resp;
    }

    /** AI 没调通时的中文原因 */
    private String fallbackReason() {
        return "AI 没调通（可能余额不足、密钥失效或网络不通）";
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

    private <T> List<T> nvl(List<T> list) {
        return list == null ? new ArrayList<>() : list;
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

    private record JsonCall<T>(T value, LlmResult llm) {
    }

    @Data
    static class MeetingMinutesResult {
        private List<ChannelMeetingMinutesRespVO.Item> needs;
        private List<ChannelMeetingMinutesRespVO.Item> questions;
        private List<String> nextActions;
    }

    @Data
    static class SolutionResult {
        private String title;
        private List<ChannelSolutionDraftRespVO.Item> items;
    }
}
