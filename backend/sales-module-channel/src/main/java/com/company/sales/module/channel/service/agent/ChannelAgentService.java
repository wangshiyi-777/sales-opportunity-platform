package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.dal.dataobject.model.AiModelDO;
import com.company.sales.module.ai.enums.model.AiModelTypeEnum;
import com.company.sales.module.ai.enums.model.AiPlatformEnum;
import com.company.sales.module.ai.service.model.AiModelService;
import com.company.sales.module.ai.util.AiUtils;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatReqVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.dal.mysql.aitoolcall.AiToolCallMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import com.company.sales.module.channel.service.mobile.ChannelMobileService;
import com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 业务助手（对话驱动）：理解用户的一句话，调用业务工具完成查询，或生成待确认的写操作卡片。
 *
 * <p>运行方式：
 * <ol>
 *   <li>已配置默认对话模型：走大模型工具调用（Spring AI），模型只能调用 {@link ChannelAgentTools} 中白名单工具；</li>
 *   <li>未配置或调用失败：回退到规则识别（链路查询、新增商机、记跟进、经营汇总），保证基础能力可用。</li>
 * </ol>
 * 任何写操作都只生成卡片，用户确认后经 {@link ChannelAgentActionService#confirm} 执行。
 */
@Slf4j
@Service
public class ChannelAgentService {

    public static final String AGENT_CODE = "channel_agent";
    private static final String PROMPT_VERSION = "agent-v1";

    @Resource AiModelService aiModelService;
    @Resource AiRunMapper aiRunMapper;
    @Resource AiToolCallMapper aiToolCallMapper;
    @Resource JdbcTemplate jdbcTemplate;
    @Resource ChannelBusinessGuard businessGuard;
    @Resource ChannelPipelineQueryService pipelineQueryService;
    @Resource ChannelMobileQueryService mobileQueryService;
    @Resource ChannelMobileService mobileService;
    @Resource ChannelAmountService amountService;
    @Resource ChannelAgentActionService actionService;

    public AgentChatRespVO chat(AgentChatReqVO request) {
        businessGuard.requirePermission("channel:assistant:query");
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), false);
        }
        AiRunDO run = startRun(request);
        ChannelAgentTools tools = new ChannelAgentTools(this, run.getId(), request.getOpportunityId());
        AgentChatRespVO resp = new AgentChatRespVO();
        resp.setRunId(run.getId());
        AiModelDO model = defaultModel();
        String reply = null;
        if (model != null) {
            try {
                reply = callModel(model, request, tools);
                resp.setLlm(true);
            } catch (Exception | LinkageError error) {
                // LinkageError：Spring AI 工具回调与 AgentScope 锁定的 victools 版本冲突时，同样回退规则，不能 500
                log.warn("[chat][大模型调用失败，回退规则：{}]", error.toString());
            }
        }
        if (reply == null) {
            resp.setLlm(false);
            reply = ruleChat(request, tools);
        }
        resp.setReply(reply);
        resp.setCards(tools.cards());
        finishRun(run, model, resp);
        return resp;
    }

    public Map<String, Object> confirm(Long actionId, boolean accept, Map<String, Object> fields) {
        businessGuard.requirePermission("channel:assistant:query");
        return actionService.confirm(actionId, accept, fields, AGENT_CODE);
    }

    // ============================== 大模型 ==============================

    private String callModel(AiModelDO model, AgentChatReqVO request, ChannelAgentTools tools) {
        ChatModel chatModel = aiModelService.getChatModel(model.getId());
        AiPlatformEnum platform = AiPlatformEnum.validatePlatform(model.getPlatform());
        ChatOptions options = AiUtils.buildChatOptions(platform, model.getModel(), model.getTemperature(), model.getMaxTokens(),
                Arrays.asList(ToolCallbacks.from(tools)), Map.of());
        List<Message> messages = new ArrayList<>();
        messages.add(new SystemMessage(systemPrompt(request.getOpportunityId())));
        if (request.getHistory() != null) {
            for (AgentChatReqVO.Turn turn : request.getHistory()) {
                if (StrUtil.isBlank(turn.getContent())) {
                    continue;
                }
                messages.add("assistant".equals(turn.getRole()) ? new AssistantMessage(turn.getContent()) : new UserMessage(turn.getContent()));
            }
        }
        messages.add(new UserMessage(request.getMessage()));
        ChatResponse response = chatModel.call(new Prompt(messages, options));
        String content = AiUtils.getChatResponseContent(response);
        return StrUtil.isBlank(content) ? (tools.cards().isEmpty() ? "我没有理解，请换个说法试试。" : "结果见下方。") : content.trim();
    }

    private String systemPrompt(Long opportunityId) {
        String context = opportunityId == null ? "用户当前没有打开具体商机。"
                : "用户当前正在查看商机【" + opportunityName(opportunityId) + "】（opportunityId=" + opportunityId + "），"
                + "用户说“这个项目/这个商机/它”时指的就是它。";
        return "你是「渠道商机管理平台」的业务助手，帮助销售和老板用对话完成工作。今天是 " + LocalDate.now() + "。" + context + "\n"
                + "规则：\n"
                + "1. 只依据工具返回的数据回答，绝不编造商机、金额、日期或人员；金额单位为元，回答时可换算成“万元”。\n"
                + "2. 查询类问题（如哪些项目没签合同、签了没开票、开票了没收款、逾期、很久没跟进）必须调用 query_pipeline；"
                + "问某个具体项目时先 search_opportunities 再 get_opportunity；问整体经营情况用 business_summary。\n"
                + "3. 用户要新增或修改数据时，调用对应的 propose_ 工具生成待确认卡片，系统不会直接修改数据；"
                + "每个意图只生成一次卡片，然后简短告诉用户“请核对卡片后确认”。\n"
                + "4. 用户描述新商机时，从描述中提取名称、最终客户、渠道、介绍人、预算、时间、下一步，没提到的字段留空，"
                + "把用户原话的要点放进 summary；名称不明确时用“客户名+项目类型”拟一个简洁名称。\n"
                + "5. 涉及具体商机的写操作需要 opportunityId；不确定是哪个商机时先搜索，有多个候选就列出来请用户选择。\n"
                + "6. 开票需要应收计划编号，先调用 list_receivable_plans；到账登记需要付款方名称。\n"
                + "7. 回答用简洁中文，先给结论（数量、合计金额），再点出最需要关注的 2~3 项；明细在卡片里展示，不要逐条重复。\n"
                + "8. 工具返回“无法生成”或“查询失败”时，如实告诉用户原因（例如没有权限、缺少信息），不要假装成功。";
    }

    private AiModelDO defaultModel() {
        try {
            return aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
        } catch (Exception error) {
            return null;
        }
    }

    // ============================== 规则回退（未配置大模型时） ==============================

    private String ruleChat(AgentChatReqVO request, ChannelAgentTools tools) {
        String message = request.getMessage();
        String pipelineType = rulePipelineType(message);
        if (pipelineType != null) {
            ChannelPipelineReqVO query = new ChannelPipelineReqVO();
            query.setType(pipelineType);
            query.setMine(message.contains("我的") || message.contains("我负责"));
            ChannelPipelineRespVO result = pipelineQueryService.query(query);
            tools.addCard("pipeline", result);
            return result.getCount() == 0 ? result.getTitle() + "：暂无。"
                    : result.getTitle() + "：共 " + result.getCount() + " 项，" + result.getAmountLabel() + "合计 "
                    + wan(result.getTotalAmount()) + "。明细见下方。";
        }
        String intent = ChannelMobileService.ruleIntent(message);
        switch (intent) {
            case ChannelMobileService.INTENT_CREATE_OPPORTUNITY -> {
                String name = ChannelMobileService.extractName(message);
                if (StrUtil.isBlank(name) || name.length() < 2) {
                    return "请告诉我商机名称，例如：新增商机“XX医院信息化项目”，渠道是华东渠道，预算 200 万。";
                }
                String result = tools.proposeCreateOpportunity(StrUtil.sub(name, 0, 60), null, null, null, null, null, null, message, null, null);
                return result.startsWith("无法生成") ? result : "已整理成新增商机卡片，可以在卡片里补充客户、渠道、预算后确认。";
            }
            case ChannelMobileService.INTENT_RECORD_FOLLOW_UP -> {
                if (request.getOpportunityId() == null) {
                    return "请先打开要记录的商机（或在消息里说明商机），再告诉我跟进内容。";
                }
                ChannelMobileService.FollowUpDraft draft = ChannelMobileService.parseFollowUp(message);
                String result = tools.proposeRecordFollowUp(request.getOpportunityId(), draft.content(), draft.method(), draft.nextAction(), null);
                return result.startsWith("无法生成") ? result : "请核对跟进内容后确认。";
            }
            case ChannelMobileService.INTENT_QUERY_RECEIVABLES -> {
                tools.businessSummary(message.contains("我的") || message.contains("我负责"));
                return "经营汇总见下方。";
            }
            default -> {
                return "当前未配置大模型，我只能识别常见说法，例如：哪些项目签了合同还没开票、开票了还没收款、哪些商机很久没跟进、"
                        + "新增商机“XX项目”、记跟进：……。配置默认对话模型后可以直接用自然语言描述。";
            }
        }
    }

    static String rulePipelineType(String message) {
        boolean received = containsAny(message, "没收款", "未收款", "没回款", "未回款", "没到账", "未到账", "没收到");
        if (message.contains("开票") && received || containsAny(message, "开票未收", "开了票")) {
            return ChannelPipelineQueryService.INVOICED_NOT_RECEIVED;
        }
        if (containsAny(message, "没开票", "未开票", "还没开票", "没有开票", "没开发票")) {
            return ChannelPipelineQueryService.SIGNED_NOT_INVOICED;
        }
        if (containsAny(message, "待签", "签署中")) {
            return ChannelPipelineQueryService.PENDING_SIGN;
        }
        if (message.contains("合同") && containsAny(message, "没签", "未签", "还没签", "没有签")) {
            return ChannelPipelineQueryService.UNSIGNED_CONTRACT;
        }
        if (message.contains("逾期")) {
            return ChannelPipelineQueryService.OVERDUE_RECEIVABLE;
        }
        if (containsAny(message, "没跟进", "未跟进", "停滞", "好久没", "很久没")) {
            return ChannelPipelineQueryService.STALE_OPPORTUNITY;
        }
        if (message.contains("应收") && containsAny(message, "没排", "未排", "没有排")) {
            return ChannelPipelineQueryService.UNPLANNED_RECEIVABLE;
        }
        return null;
    }

    // ============================== 留痕与工具 ==============================

    private AiRunDO startRun(AgentChatReqVO request) {
        AiRunDO run = new AiRunDO();
        run.setOpportunityId(request.getOpportunityId() == null ? 0L : request.getOpportunityId());
        run.setActorUserId(businessGuard.actor());
        run.setAgentCode(AGENT_CODE);
        run.setModelId(0L);
        run.setPromptVersion(PROMPT_VERSION);
        run.setInputReferences(JsonUtils.toJsonString(Map.of("message", request.getMessage(),
                "historyTurns", request.getHistory() == null ? 0 : request.getHistory().size())));
        run.setStatus("running");
        run.setAdoptionStatus("pending");
        run.setStartedTime(LocalDateTime.now());
        aiRunMapper.insert(run);
        return run;
    }

    private void finishRun(AiRunDO run, AiModelDO model, AgentChatRespVO resp) {
        try {
            boolean hasPending = resp.getCards().stream().anyMatch(card -> "pending".equals(card.getType()));
            jdbcTemplate.update("UPDATE channel_ai_run SET status='succeeded', model_id=?, prompt_version=?, output_content=?,"
                            + " output_references=?, ended_time=NOW() WHERE id=? AND tenant_id=?",
                    Boolean.TRUE.equals(resp.getLlm()) && model != null ? model.getId() : 0L,
                    Boolean.TRUE.equals(resp.getLlm()) ? PROMPT_VERSION : PROMPT_VERSION + "-rule",
                    resp.getReply(), JsonUtils.toJsonString(Map.of("cards", resp.getCards().stream().map(AgentChatRespVO.Card::getType).toList(),
                            "hasPending", hasPending)), run.getId(), tenant());
        } catch (Exception error) {
            log.warn("[finishRun][对话留痕失败：{}]", error.getMessage());
        }
    }

    String opportunityName(Long id) {
        List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                String.class, id, tenant());
        return names.isEmpty() ? String.valueOf(id) : names.get(0);
    }

    Long tenant() {
        return ChannelTenantContext.tenantId();
    }

    private static String wan(BigDecimal value) {
        if (value == null) {
            return "-";
        }
        return value.abs().compareTo(new BigDecimal("10000")) >= 0
                ? value.divide(new BigDecimal("10000"), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " 万元"
                : value.setScale(2, RoundingMode.HALF_UP).toPlainString() + " 元";
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }
}
