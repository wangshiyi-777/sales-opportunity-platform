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

    /**
     * 工具执行时使用的默认租户（{@code channel.agent.tenant-id}，多租户关闭时为 0）。
     *
     * <p>R6-08：开启多租户后若仍写死这个静态值，工具写的 tenant_id 会与用户真实租户脱节。
     * 因此 {@link #resolveTenantId} 优先用运行上下文里用户的真实租户；只有单租户或查不到时回退 0 / 配置值。
     */
    @Value("${channel.agent.tenant-id:0}")
    private Long tenantId = 0L;
    @Value("${sales.tenant.enable:true}")
    private boolean multiTenant = true;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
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
        Long effectiveTenant = resolveTenantId(userId);
        LoginUser loginUser = new LoginUser();
        loginUser.setId(userId);
        loginUser.setUserType(2);
        loginUser.setTenantId(effectiveTenant);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
        TenantContextHolder.setTenantId(effectiveTenant);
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
        String runId = context == null ? null : context.getRunId();
        String toolCallId = context == null ? null : context.getToolCallId();
        // R6-09：写工具必须有 runId + toolCallId 才能：① 幂等台账（防重放重复写入，如重复登记到账）；
        // ② 校验「执行人 == 确认人」。上下文缺失时如果照常执行，等于绕开这两道保护——因此改为
        // fail-closed：直接拒绝，不做任何业务写入。
        if (StrUtil.hasBlank(runId, toolCallId)) {
            log.warn("[{}][拒绝执行] 写工具缺少 runId/toolCallId 上下文，已 fail-closed", toolName);
            return error("该操作缺少运行上下文（runId/toolCallId），无法保证幂等与确认人校验，已拒绝执行");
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

    /** 写工具的实现，requestKey 为该次调用固定的幂等键（R6-09 后写工具必有 run 上下文，key 不再为空） */
    protected Object doWrite(JSONObject input, String requestKey) {
        return doExecute(input);
    }

    /**
     * 解析本次工具调用的租户：多租户开启时用用户真实租户（查 {@code system_users}），
     * 查不到或单租户关闭时回退到配置值（默认 0，与历史数据一致）。
     */
    private Long resolveTenantId(Long userId) {
        if (!multiTenant) {
            return 0L;
        }
        if (tenantId != null && tenantId > 0) {
            return tenantId;
        }
        try {
            Long userTenant = jdbcTemplate.query("SELECT tenant_id FROM system_users WHERE id=? AND deleted=0",
                    rs -> rs.next() ? rs.getLong(1) : null, userId);
            return userTenant == null ? 0L : userTenant;
        } catch (RuntimeException error) {
            log.warn("[{}][租户解析失败] 回退 0：{}", toolName, error.getMessage());
            return 0L;
        }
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
