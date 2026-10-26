package com.company.sales.module.channel.controller.admin.dev;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewIssueDO;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewTaskDO;
import com.company.sales.module.channel.service.dev.ChannelAiReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AI Review")
@RestController
@RequestMapping("/channel/ai-review")
@Validated
public class ChannelAiReviewController {

    @Resource
    private ChannelAiReviewService reviewService;

    @PostMapping("/create")
    @Operation(summary = "建审查任务（合并请求创建或 head_sha 变化时；同一 head_sha 只审一次）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Long> create(@RequestParam("repositoryId") Long repositoryId,
                                     @RequestParam(value = "changeRequestId", required = false) Long changeRequestId,
                                     @RequestParam(value = "headSha", required = false) String headSha,
                                     @RequestParam(value = "baseSha", required = false) String baseSha) {
        return success(reviewService.createTask(repositoryId, changeRequestId, headSha, baseSha));
    }

    @PostMapping("/run")
    @Operation(summary = "跑一个审查任务")
    @Parameter(name = "taskId", description = "任务编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<AiReviewTaskDO> run(@RequestParam("taskId") Long taskId) {
        return success(reviewService.review(taskId));
    }

    @PostMapping("/run-pending")
    @Operation(summary = "跑待审任务（后台队列）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> runPending(@RequestParam(value = "limit", defaultValue = "2") Integer limit) {
        return success(reviewService.reviewPending(limit));
    }

    @GetMapping("/tasks")
    @Operation(summary = "某个合并请求的审查任务（含报告）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<AiReviewTaskDO>> tasks(@RequestParam("repositoryId") Long repositoryId,
                                                    @RequestParam("changeRequestId") Long changeRequestId) {
        return success(reviewService.tasksByChangeRequest(repositoryId, changeRequestId));
    }

    @GetMapping("/issues")
    @Operation(summary = "某个审查任务的问题清单")
    @Parameter(name = "taskId", description = "任务编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<AiReviewIssueDO>> issues(@RequestParam("taskId") Long taskId) {
        return success(reviewService.issues(taskId));
    }

    @PostMapping("/issue/handle")
    @Operation(summary = "采纳 / 驳回（要填原因）/ 标记已修复")
    @PreAuthorize("@ss.hasPermission('channel:ai-review:feedback')")
    public CommonResult<Boolean> handle(@RequestParam("issueId") Long issueId,
                                        @RequestParam("status") String status,
                                        @RequestParam(value = "feedback", required = false) String feedback) {
        reviewService.handleIssue(issueId, status, feedback);
        return success(true);
    }

}
