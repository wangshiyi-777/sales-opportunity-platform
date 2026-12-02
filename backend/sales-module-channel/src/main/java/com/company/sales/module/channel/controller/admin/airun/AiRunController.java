package com.company.sales.module.channel.controller.admin.airun;

import org.springframework.web.bind.annotation.*;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.access.prepost.PreAuthorize;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Operation;

import jakarta.validation.constraints.*;
import jakarta.validation.*;
import jakarta.servlet.http.*;
import java.util.*;
import java.io.IOException;

import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import static com.company.sales.framework.common.pojo.CommonResult.success;

import com.company.sales.framework.excel.core.util.ExcelUtils;

import com.company.sales.framework.apilog.core.annotation.ApiAccessLog;
import static com.company.sales.framework.apilog.core.enums.OperateTypeEnum.*;

import com.company.sales.module.channel.controller.admin.airun.vo.*;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.service.airun.AiRunService;

@Tag(name = "管理后台 - AI业务运行与人工采纳")
@RestController
@RequestMapping("/channel/ai-run")
@Validated
public class AiRunController {

    @Resource
    private AiRunService aiRunService;
    @Resource
    private com.company.sales.module.channel.service.agent.ChannelAgentRunService channelAgentRunService;
    @Resource
    private com.company.sales.module.channel.service.agent.ChannelAgentSystemAccount channelAgentSystemAccount;
    @Resource
    private com.company.sales.module.agent.repository.ai.AgentRunRepository agentRunRepository;

    @GetMapping("/agent-run/steps")
    @Operation(summary = "查看一次融光智能体运行的步骤（AI 是怎么分析的）")
    @Parameter(name = "runId", description = "融光运行编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-run:query')")
    public CommonResult<com.company.sales.module.channel.service.agent.ChannelAgentRunService.RunDetail>
            getAgentRunSteps(@RequestParam("runId") String runId) {
        com.company.sales.module.agent.entity.ai.AgentRun run = agentRunRepository.findRun(runId);
        if (run == null) {
            return success(null);
        }
        // 租户校验：只看得到「本租户系统账号」名下的运行（run/会话表都没有 tenant_id，
        // 所以租户从系统账号归属判）
        if (!channelAgentSystemAccount.isSystemAccountOfCurrentTenant(run.getUserId())) {
            return success(null);
        }
        // 四期（P-15）：运行记录里有用户投递的原文、发票内容等。
        // 运行表只有系统账号，真正发起人记在工具执行台账的 user_id 上。
        // 本人可以看自己的，总控（finance:secret）可以看全部，其他人返回空。
        Long actor = com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        boolean secret = channelAgentRunService.hasPermission("channel:finance:secret");
        if (!secret && !channelAgentRunService.actorOf(runId).contains(actor)) {
            return success(null);
        }
        return success(channelAgentRunService.runDetail(runId));
    }

    @GetMapping("/get")
    @Operation(summary = "获得AI业务运行与人工采纳")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:ai-run:query')")
    public CommonResult<AiRunRespVO> getAiRun(@RequestParam("id") Long id) {
        AiRunDO aiRun = aiRunService.getAiRun(id);
        return success(BeanUtils.toBean(aiRun, AiRunRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得AI业务运行与人工采纳分页")
    @PreAuthorize("@ss.hasPermission('channel:ai-run:query')")
    public CommonResult<PageResult<AiRunRespVO>> getAiRunPage(@Valid AiRunPageReqVO pageReqVO) {
        PageResult<AiRunDO> pageResult = aiRunService.getAiRunPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiRunRespVO.class));
    }

    @GetMapping("/summary")
    @Operation(summary = "AI 调用概览：今日调用 / 今日 token / 今日失败 / 近 7 天日均 / 熔断模型")
    @PreAuthorize("@ss.hasPermission('channel:ai-run:query')")
    public CommonResult<AiRunSummaryRespVO> summary() {
        return success(aiRunService.summary());
    }

    @GetMapping("/call-page")
    @Operation(summary = "模型调用流水分页（每次模型调用都记，不管成败）")
    @PreAuthorize("@ss.hasPermission('channel:ai-run:query')")
    public CommonResult<PageResult<AiCallLogRespVO>> getCallLogPage(@Valid AiCallLogPageReqVO pageReqVO) {
        return success(aiRunService.getCallLogPage(pageReqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出AI业务运行与人工采纳 Excel")
    @PreAuthorize("@ss.hasPermission('channel:ai-run:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAiRunExcel(@Valid AiRunPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AiRunDO> list = aiRunService.getAiRunPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "AI业务运行与人工采纳.xls", "数据", AiRunRespVO.class,
                        BeanUtils.toBean(list, AiRunRespVO.class));
    }

}
