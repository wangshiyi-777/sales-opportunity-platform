package com.company.sales.module.channel.controller.admin.agent;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentConfirmReqVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentPendingRespVO;
import com.company.sales.module.channel.service.agent.ChannelAgentConfirmService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 业务助手写操作确认。对话本身走 {@code /channel/agent/pipeline/run}（SSE），
 * 遇到写操作时流里会出现 USER_CONFIRM_REQUIRED 事件，前端再用这里展开卡片、提交确认。
 */
@Tag(name = "管理后台 - 业务助手确认")
@RestController
@RequestMapping("/channel/agent")
@Validated
public class ChannelAgentController {

    @Resource
    private ChannelAgentConfirmService confirmService;

    @GetMapping("/pending")
    @Operation(summary = "获得待确认的写操作卡片（字段可编辑）")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<AgentPendingRespVO> pending(@RequestParam("runId") String runId, @RequestParam("replyId") String replyId) {
        return success(confirmService.pending(runId, replyId));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认或拒绝写操作（可带修改后的字段），确认后助手继续运行")
    @PreAuthorize("@ss.hasPermission('channel:assistant:query')")
    public CommonResult<Boolean> confirm(@Valid @RequestBody AgentConfirmReqVO request) {
        confirmService.confirm(request);
        return success(true);
    }
}
