package com.company.sales.module.channel.agent.tool;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.service.followup.FollowUpService;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 记跟进（写操作，需人工确认后执行）。
 */
@Component
public class AddFollowUpTool extends AbstractChannelTool {

    private final FollowUpService followUpService;

    public AddFollowUpTool(FollowUpService followUpService) {
        super("add_follow_up", "记录跟进",
                "为某个商机新增一条跟进记录。需要商机编号与沟通内容。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"},"
                        + "\"content\":{\"type\":\"string\",\"description\":\"沟通内容及结果\"},"
                        + "\"method\":{\"type\":\"string\",\"description\":\"跟进方式\",\"enum\":[\"meeting\",\"phone\",\"chat\",\"email\",\"other\"]},"
                        + "\"nextAction\":{\"type\":\"string\",\"description\":\"下一步动作\"}"
                        + "},\"required\":[\"opportunityId\",\"content\"]}",
                false);
        this.followUpService = followUpService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        Long opportunityId = input.getLong("opportunityId");
        String content = input.getStr("content");
        if (opportunityId == null || StrUtil.isBlank(content)) {
            return error("商机编号与沟通内容不能为空");
        }
        FollowUpSaveReqVO req = new FollowUpSaveReqVO();
        req.setOpportunityId(opportunityId);
        req.setContent(content);
        req.setMethod(StrUtil.blankToDefault(input.getStr("method"), "phone"));
        req.setOccurredTime(LocalDateTime.now());
        req.setNextAction(input.getStr("nextAction"));
        Long id = followUpService.createFollowUp(req);
        return ok("已记录跟进", Map.of("followUpId", id, "opportunityId", opportunityId));
    }
}