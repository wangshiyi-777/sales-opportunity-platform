package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.security.core.LoginUser;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.module.agent.service.ai.ToolExecutionContext;
import com.company.sales.module.agent.service.ai.ToolExecutor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

/**
 * 渠道业务工具的抽象基类。
 *
 * <p>工具在 AgentScope 的异步线程中执行，SecurityContext（ThreadLocal）不会传递，
 * 因此这里用 {@link ToolExecutionContext#getUserId()} 显式重建登录态与租户上下文，
 * 再调用渠道业务 Service，保证权限/数据范围/审计与手工操作一致。
 */
@Slf4j
public abstract class AbstractChannelTool implements ToolExecutor {

    private final String toolName;
    private final String displayName;
    private final String description;
    private final String parametersSchema;
    private final boolean readOnly;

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

    @Override
    public final String execute(String toolInput, ToolExecutionContext context) {
        JSONObject input = toolInput == null || toolInput.isBlank()
                ? new JSONObject() : JSONUtil.parseObj(toolInput);
        Long userId = context == null ? null : context.getUserId();
        if (userId == null) {
            return error("缺少登录用户上下文");
        }
        LoginUser loginUser = new LoginUser();
        loginUser.setId(userId);
        loginUser.setUserType(2);
        loginUser.setTenantId(0L);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
        TenantContextHolder.setTenantId(0L);
        try {
            Object result = doExecute(input);
            return result instanceof String s ? s : JsonUtils.toJsonString(result);
        } catch (Exception e) {
            log.warn("[{}][执行失败] {}", toolName, e.getMessage());
            return error(e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } finally {
            SecurityContextHolder.clearContext();
            TenantContextHolder.clear();
        }
    }

    protected abstract Object doExecute(JSONObject input);

    /** 当前登录用户（已在 execute 中重建登录态）。 */
    protected static Long currentUserId() {
        return com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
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