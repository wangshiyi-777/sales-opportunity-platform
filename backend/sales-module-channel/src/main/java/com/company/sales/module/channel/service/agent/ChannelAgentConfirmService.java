package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.agent.controller.ai.vo.ToolConfirmationReqVO;
import com.company.sales.module.agent.service.ai.run.AgentConfirmationService;
import com.company.sales.module.agent.service.ai.run.AgentWaitingStatePort;
import com.company.sales.module.agent.service.ai.run.model.PendingConfirmation;
import com.company.sales.module.channel.agent.tool.ChannelWriteTool;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentConfirmReqVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentPendingRespVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.AI_ACTION_INVALID;

/**
 * 业务助手写操作确认：把 AgentScope 挂起的工具调用展开成可编辑卡片；确认时记下用户修改的字段再恢复运行。
 *
 * <p>卡片字段只接受卡片里可编辑的 key，其它 key（如商机编号、应收计划编号）一律忽略，防止确认时篡改目标对象。
 */
@Service
public class ChannelAgentConfirmService {

    private static final Duration TIMEOUT = Duration.ofSeconds(20);

    @Resource
    private AgentWaitingStatePort waitingState;
    @Resource
    private AgentConfirmationService confirmations;
    @Resource
    private ChannelAgentToolLedger ledger;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Autowired
    private List<ChannelWriteTool> writeTools;

    public AgentPendingRespVO pending(String runId, String replyId) {
        businessGuard.requirePermission("channel:assistant:query");
        Long userId = businessGuard.actor();
        PendingConfirmation pending = loadPending(runId, replyId, userId);
        AgentPendingRespVO resp = new AgentPendingRespVO();
        resp.setRunId(runId);
        resp.setReplyId(replyId);
        resp.setExpiresAt(pending.expiresAt());
        List<AgentToolCardVO> cards = new ArrayList<>();
        for (SuspendedCall call : suspendedCalls(pending)) {
            cards.add(card(call));
        }
        resp.setCards(cards);
        return resp;
    }

    public void confirm(AgentConfirmReqVO request) {
        businessGuard.requirePermission("channel:assistant:query");
        Long userId = businessGuard.actor();
        PendingConfirmation pending = loadPending(request.getRunId(), request.getReplyId(), userId);
        Map<String, SuspendedCall> calls = new HashMap<>();
        suspendedCalls(pending).forEach(call -> calls.put(call.id(), call));
        ToolConfirmationReqVO decisions = new ToolConfirmationReqVO();
        decisions.setRunId(request.getRunId());
        decisions.setReplyId(request.getReplyId());
        List<ToolConfirmationReqVO.DecisionVO> values = new ArrayList<>();
        for (AgentConfirmReqVO.Decision decision : request.getDecisions()) {
            SuspendedCall call = calls.get(decision.getToolCallId());
            if (call == null) {
                throw exception(AI_ACTION_INVALID);
            }
            if (Boolean.TRUE.equals(decision.getApproved())) {
                ChannelWriteTool tool = tool(call.name());
                if (tool != null) {
                    // 预览会重新校验权限与可见性；不可执行的卡片不允许批准
                    AgentToolCardVO card = tool.preview(call.input());
                    // F-15：可回传的 key = 业务可编辑字段（非 hidden/readonly） + 版本快照字段（*Version hidden）。
                    // 其它 hidden 字段（如 taskId / opportunityId）一律拒绝，防止确认时篡改目标对象。
                    List<String> businessEditable = ChannelAgentOperations.editableKeys(card);
                    java.util.Set<String> versionKeys = ChannelAgentOperations.channelVersionFields(card).keySet();
                    Map<String, Object> overrides = new LinkedHashMap<>();
                    if (decision.getFields() != null) {
                        decision.getFields().forEach((key, value) -> {
                            if (versionKeys.contains(key)) {
                                // F-15：版本字段只接受数字（防被塞成 "0 or 1=1" 之类），非数字一律丢弃、回退服务端值
                                if (isNumeric(value)) {
                                    overrides.put(key, value);
                                }
                                return;
                            }
                            if (businessEditable.contains(key)) {
                                overrides.put(key, value);
                            }
                        });
                    }
                    // F-15：优先用前端回传的版本；没回传则退回服务端「重新预览那一刻」的版本。
                    // 这样确认到执行之间即便隔很久，执行时也能比对到用户确认时的版本快照。
                    ChannelAgentOperations.channelVersionFields(card).forEach((key, value) ->
                            overrides.putIfAbsent(key, value));
                    ledger.saveOverrides(request.getRunId(), call.id(), call.name(), userId, overrides);
                }
            }
            ToolConfirmationReqVO.DecisionVO value = new ToolConfirmationReqVO.DecisionVO();
            value.setToolCallId(decision.getToolCallId());
            value.setApproved(decision.getApproved());
            values.add(value);
        }
        decisions.setDecisions(values);
        confirmations.respond(decisions, userId).block(TIMEOUT);
    }

    private AgentToolCardVO card(SuspendedCall call) {
        ChannelWriteTool tool = tool(call.name());
        AgentToolCardVO card;
        if (tool == null) {
            card = new AgentToolCardVO();
            card.setTitle(call.name());
            card.getFields().add(AgentToolCardVO.Field.of("arguments", "参数", "readonly", JsonUtils.toJsonString(call.input()), false));
        } else {
            try {
                card = tool.preview(call.input());
            } catch (ServiceException error) {
                card = new AgentToolCardVO();
                card.setTitle(tool.getDisplayName());
                card.setError(error.getMessage());
            } catch (RuntimeException error) {
                card = new AgentToolCardVO();
                card.setTitle(tool.getDisplayName());
                card.setError(StrUtil.blankToDefault(error.getMessage(), error.getClass().getSimpleName()));
            }
        }
        card.setToolCallId(call.id());
        card.setToolName(call.name());
        return card;
    }

    private ChannelWriteTool tool(String name) {
        return writeTools.stream().filter(tool -> tool.getToolName().equals(name)).findFirst().orElse(null);
    }

    private PendingConfirmation loadPending(String runId, String replyId, Long userId) {
        if (StrUtil.isBlank(runId) || StrUtil.isBlank(replyId)) {
            throw exception(AI_ACTION_INVALID);
        }
        PendingConfirmation pending = waitingState.getPendingConfirmationAuthorized(runId, userId, replyId).block(TIMEOUT);
        if (pending == null) {
            throw exception(AI_ACTION_INVALID);
        }
        return pending;
    }

    record SuspendedCall(String id, String name, Map<String, Object> input) {
    }

    static List<SuspendedCall> suspendedCalls(PendingConfirmation pending) {
        List<SuspendedCall> calls = new ArrayList<>();
        if (!JSONUtil.isTypeJSONArray(pending.suspendedToolCallsJson())) {
            return calls;
        }
        JSONArray array = JSONUtil.parseArray(pending.suspendedToolCallsJson());
        for (int index = 0; index < array.size(); index++) {
            JSONObject node = array.getJSONObject(index);
            JSONObject input = node.getJSONObject("input");
            Map<String, Object> values = new LinkedHashMap<>();
            if (input != null) {
                input.forEach((key, value) -> {
                    if (!JSONUtil.isNull(value)) {
                        values.put(key, value);
                    }
                });
            }
            calls.add(new SuspendedCall(node.getStr("id"), node.getStr("name"), values));
        }
        return calls;
    }

    /**
     * F-15：版本号只接受 int 范围内的非负整数（Number 或纯数字字符串），否则视为无效回传、回退服务端预览版本。
     *
     * <p>与 {@code ChannelAgentOperations.confirmedVersion} 的解析口径保持一致：负数、非数字、超出 int 范围的超长数字
     * 都判为无效，避免执行时 {@code Integer.valueOf} 因溢出抛 500。
     */
    private static boolean isNumeric(Object value) {
        if (value == null) {
            return false;
        }
        long parsed;
        if (value instanceof Integer || value instanceof Long || value instanceof Short
                || value instanceof Byte) {
            parsed = ((Number) value).longValue();
        } else if (value instanceof Number number) {
            // 浮点等其它 Number：整数且非负时按其整数值判定
            double d = number.doubleValue();
            if (!Double.isFinite(d) || d != Math.rint(d) || d < 0 || d > Integer.MAX_VALUE) {
                return false;
            }
            return true;
        } else {
            String text = String.valueOf(value).trim();
            if (!text.matches("\\d+")) {
                return false;
            }
            try {
                parsed = Long.parseLong(text);
            } catch (NumberFormatException overflow) {
                return false;
            }
        }
        return parsed >= 0 && parsed <= Integer.MAX_VALUE;
    }
}
