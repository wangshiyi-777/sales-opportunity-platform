package com.company.sales.module.channel.agent.tool;

import com.company.sales.module.channel.service.agent.ChannelAgentOperations;
import org.springframework.stereotype.Component;

/**
 * 完成待办（写操作：用户在卡片上确认后执行）。
 */
@Component
public class CompleteTaskTool extends ChannelWriteTool {

    public CompleteTaskTool(ChannelAgentOperations operations) {
        super("complete_task", "完成待办",
                "用户说某个待办/风险已处理时调用：完成待办，需要处理结果。待办编号可用 list_my_tasks 查。",
                "{\"type\": \"object\", \"properties\": {\"taskId\": {\"type\": \"integer\", \"description\": \"待办编号\"}, \"result\": {\"type\": \"string\", \"description\": \"处理结果\"}}, \"required\": [\"taskId\", \"result\"]}",
                ChannelAgentOperations.COMPLETE_TASK, operations);
    }
}
