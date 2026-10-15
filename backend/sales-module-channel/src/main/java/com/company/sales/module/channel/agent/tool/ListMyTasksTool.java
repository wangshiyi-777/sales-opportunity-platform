package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.service.mobile.ChannelMobileQueryService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 我的未完成待办。
 */
@Component
public class ListMyTasksTool extends AbstractChannelTool {

    private final ChannelMobileQueryService queryService;

    public ListMyTasksTool(ChannelMobileQueryService queryService) {
        super("list_my_tasks", "我的待办",
                "列出当前用户未完成的待办（风险提醒），含待办编号、标题、所属商机、截止时间。",
                "{\"type\":\"object\",\"properties\":{}}",
                true);
        this.queryService = queryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Object tasks = queryService.home().get("tasks");
        int size = tasks instanceof List<?> list ? list.size() : 0;
        return ok("你有 " + size + " 个未完成待办", tasks);
    }
}
