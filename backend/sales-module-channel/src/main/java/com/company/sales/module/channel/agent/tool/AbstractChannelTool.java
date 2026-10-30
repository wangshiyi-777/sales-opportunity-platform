package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.security.core.LoginUser;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.module.agent.service.ai.ToolExecutionContext;
import com.company.sales.module.agent.service.ai.ToolExecutor;
import com.company.sales.module.channel.service.agent.ChannelAgentToolLedger;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.AI_ACTION_INVALID;

/**
 * 渠道业务工具的抽象基类。
 *
 * <p>工具在 AgentScope 的异步线程中执行，SecurityContext（ThreadLocal）不会传递，
 * 因此这里用 {@link ToolExecutionContext#getUserId()} 显式重建登录态与租户上下文，
 * 再调用渠道业务 Service，保证权限/数据范围/审计与手工操作一致。
 *
 * <p>写工具（非只读）只会在用户确认后被 AgentScope 调用，并且：
 * <ul>
 *   <li>按 runId + toolCallId 记台账：同一调用重放或重试时直接返回已执行的结果，不重复写数据；</li>
 *   <li>合并用户在确认卡片上修改的字段（由确认接口按卡片可编辑字段过滤后写入台账）；</li>
 *   <li>业务写入与台账结果在同一事务内提交，失败则整体回滚并记为 failed。</li>
 * </ul>
 */
@Slf4j
public abstract class AbstractChannelTool implements ToolExecutor {

    private final String toolName;
    private final String displayName;
    private final String description;
    private final String parametersSchema;
    private final boolean readOnly;

    /** 工具执行时使用的租户（多租户关闭时为 0） */
    @Value("${channel.agent.tenant-id:0}")
    private Long tenantId = 0L;
    @Resource
    private ChannelAgentToolLedger ledger;
    @Resource
    private PlatformTransactionManager transactionManager;

    protected AbstractChannelTool(String toolName, String displayName, String description,
                                  String parametersSchema, boolean readOnly) {
        this.toolName = toolName;
        this.displayName = displayName;
        this.description = description;
        this.parametersSchema = parametersSchema;
        this.readOnly = readOnly;
    }

    @Override
    public String getToolName() {
        return toolName;
    }

    @Override
    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String getToolDescription() {
        return description;
    }

    @Override
    public String getParametersSchema() {
        return parametersSchema;
    }

    @Override
    public boolean isReadOnly() {
        return readOnly;
    }

    @Override
    public boolean isConcurrencySafe() {
        return readOnly;
    }

    /** 当前工具调用携带的业务参数（发起运行时填入），只在 execute 期间有效 */
    private static final ThreadLocal<Map<String, String>> BUSINESS_PARAMS = new ThreadLocal<>();

    /** 子类读「当前任务对象」用（如 contextType / contextId），不认模型自己传的参数 */
    protected static Map<String, String> businessParams() {
        Map<String, String> params = BUSINESS_PARAMS.get();
        return params == null ? Map.of() : params;
    }

    /** 取某个业务参数，取不到返回 null */
    protected static String businessParam(String key) {
        return businessParams().get(key);
    }

    @Override
    public final String execute(String toolInput, ToolExecutionContext context) {
        JSONObject input = clean(toolInput == null || toolInput.isBlank() ? new JSONObject() : JSONUtil.parseObj(toolInput));
        Long userId = context == null ? null : context.getUserId();
        if (userId == null) {
            return error("缺少登录用户上下文");
        }
        BUSINESS_PARAMS.set(context.getBusinessParams() == null ? Map.of() : context.getBusinessParams());
        LoginUser loginUser = new LoginUser();
        loginUser.setId(userId);
        loginUser.setUserType(2);
        loginUser.setTenantId(tenantId);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
        TenantContextHolder.setTenantId(tenantId);
        try {
            return readOnly ? text(doExecute(input)) : executeWrite(input, context, userId);
        } catch (ServiceException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            log.warn("[{}][执行失败] {}", toolName, e.getMessage());
            return error(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } finally {
            BUSINESS_PARAMS.remove();
            SecurityContextHolder.clearContext();
            TenantContextHolder.clear();
        }
    }

    private String executeWrite(JSONObject input, ToolExecutionContext context, Long userId) {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        String runId = context.getRunId();
        String toolCallId = context.getToolCallId();
        if (StrUtil.hasBlank(runId, toolCallId)) {
            return transaction.execute(status -> text(doWrite(input, null)));
        }
        try {
            return transaction.execute(status -> {
                ChannelAgentToolLedger.Entry entry = ledger.lock(runId, toolCallId, toolName, userId);
                if (!userId.equals(entry.userId())) {
                    throw exception(AI_ACTION_INVALID);
                }
                if (ChannelAgentToolLedger.EXECUTED.equals(entry.status())) {
                    return entry.result();
                }
                JSONObject merged = merge(input, entry.overrides());
                String result = text(doWrite(merged, requestKey(runId, toolCallId)));
                ledger.markExecuted(runId, toolCallId, merged, result);
                return result;
            });
        } catch (RuntimeException error) {
            ledger.markFailed(runId, toolCallId, toolName, userId,
                    error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            throw error;
        }
    }

    /** 只读工具的实现 */
    protected abstract Object doExecute(JSONObject input);

    /** 写工具的实现，requestKey 为该次调用固定的幂等键（无 run 上下文时为空） */
    protected Object doWrite(JSONObject input, String requestKey) {
        return doExecute(input);
    }

    /** 当前登录用户（已在 execute 中重建登录态）。 */
    protected static Long currentUserId() {
        return com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
    }

    static String requestKey(String runId, String toolCallId) {
        return "agent:" + SecureUtil.md5(runId + ":" + toolCallId);
    }

    /** 去掉 JSON null，避免被当成字符串 "null" */
    private static JSONObject clean(JSONObject raw) {
        JSONObject result = new JSONObject();
        raw.forEach((key, value) -> {
            if (!JSONUtil.isNull(value)) {
                result.set(key, value);
            }
        });
        return result;
    }

    /** 合并确认卡片上修改的字段：清空的字段视为不填 */
    private static JSONObject merge(JSONObject input, Map<String, Object> overrides) {
        JSONObject merged = clean(input);
        if (overrides != null) {
            overrides.forEach((key, value) -> {
                if (value == null || String.valueOf(value).isBlank()) {
                    merged.remove(key);
                } else {
                    merged.set(key, value);
                }
            });
        }
        return merged;
    }

    private static String text(Object result) {
        return result instanceof String s ? s : JsonUtils.toJsonString(result);
    }

    protected static String ok(String message, Object data) {
        JSONObject obj = new JSONObject();
        obj.set("status", "ok");
        obj.set("message", message);
        if (data != null) {
            obj.set("data", data);
        }
        return obj.toString();
    }

    protected static String error(String message) {
        JSONObject obj = new JSONObject();
        obj.set("status", "error");
        obj.set("message", message);
        return obj.toString();
    }
}
