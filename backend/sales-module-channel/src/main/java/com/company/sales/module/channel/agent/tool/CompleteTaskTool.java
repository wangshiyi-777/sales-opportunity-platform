package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import com.company.sales.module.channel.service.task.TaskService;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 完成待办（写操作，需人工确认后执行）。
 */
@Component
public class CompleteTaskTool extends AbstractChannelTool {

    private final TaskService taskService;
    private final ChannelReminderService reminderService;

    public CompleteTaskTool(TaskService taskService, ChannelReminderService reminderService) {
        super("complete_task", "完成待办",
                "把一条内部跟进/催办待办标记为已完成，并填写处理结果。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"taskId\":{\"type\":\"integer\",\"description\":\"待办编号\"},"
                        + "\"result\":{\"type\":\"string\",\"description\":\"处理结果说明\"}"
                        + "},\"required\":[\"taskId\",\"result\"]}",
                false);
        this.taskService = taskService;
        this.reminderService = reminderService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long taskId = input.getLong("taskId");
        String result = input.getStr("result");
        if (taskId == null || StrUtil.isBlank(result)) {
            return error("待办编号与处理结果不能为空");
        }
        TaskDO task = taskService.getTask(taskId);
        if (task == null) {
            return error("待办不存在");
        }
        ChannelStatusReqVO req = new ChannelStatusReqVO();
        req.setId(taskId);
        req.setLockVersion(task.getLockVersion());
        req.setStatus("completed");
        req.setReason(result);
        reminderService.changeTaskStatus(req);
        return ok("待办已完成", Map.of("taskId", taskId));
    }
}