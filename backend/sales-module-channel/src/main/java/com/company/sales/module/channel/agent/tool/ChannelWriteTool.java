package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO;
import com.company.sales.module.channel.service.agent.ChannelAgentOperations;

import java.util.Map;

/**
 * 渠道写工具：AgentScope 在调用前会挂起等待用户确认；确认接口用 {@link #preview} 展开可编辑卡片。
 */
public abstract class ChannelWriteTool extends AbstractChannelTool {

    private final ChannelAgentOperations operations;
    private final String actionType;

    protected ChannelWriteTool(String toolName, String displayName, String description, String parametersSchema,
                               String actionType, ChannelAgentOperations operations) {
        super(toolName, displayName, description, parametersSchema, false);
        this.actionType = actionType;
        this.operations = operations;
    }

    public String getActionType() {
        return actionType;
    }

    /** 把模型给出的参数展开为确认卡片（只读，不写数据；会校验权限与可见性） */
    public AgentToolCardVO preview(Map<String, Object> input) {
        return operations.preview(actionType, input);
    }

    @Override
    protected final Object doExecute(JSONObject input) {
        return doWrite(input, null);
    }

    @Override
    protected Object doWrite(JSONObject input, String requestKey) {
        Map<String, Object> output = operations.execute(actionType, input, requestKey);
        return ok(String.valueOf(output.get("reply")), output);
    }
}
