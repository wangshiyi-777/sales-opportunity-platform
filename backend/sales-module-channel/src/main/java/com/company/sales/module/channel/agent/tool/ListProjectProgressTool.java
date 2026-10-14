package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.service.mobile.ChannelMobileService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 全部项目进展：本方合同额、应收、已收、未收。
 */
@Component
public class ListProjectProgressTool extends AbstractChannelTool {

    private final ChannelMobileService mobileService;

    public ListProjectProgressTool(ChannelMobileService mobileService) {
        super("list_project_progress", "查询全部项目进展",
                "查询全部交付项目的进展，含本方合同额、应收金额、已收金额、未收金额。",
                "{\"type\":\"object\",\"properties\":{}}",
                true);
        this.mobileService = mobileService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        List<ChannelMobileProjectVO> projects = mobileService.listProjects();
        return ok("共 " + projects.size() + " 个交付项目", projects);
    }
}