package com.company.sales.module.channel.controller.admin.task;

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

import com.company.sales.module.channel.controller.admin.task.vo.*;
import com.company.sales.module.channel.dal.dataobject.task.TaskDO;
import com.company.sales.module.channel.service.task.TaskService;

@Tag(name = "管理后台 - 内部跟进与催办待办")
@RestController
@RequestMapping("/channel/task")
@Validated
public class TaskController {

    @Resource
    private TaskService taskService;

    @Resource
    private com.company.sales.module.channel.service.reminder.ChannelReminderService reminderService;

    @Resource
    private com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService snoozeService;

    @GetMapping("/risks")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<List<com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO>> risks() {
        return success(reminderService.getRisks());
    }

    @PostMapping("/snooze")
    @Operation(summary = "稍后提醒 / 不再提醒这件事")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Boolean> snooze(@Valid @RequestBody com.company.sales.module.channel.controller.admin.task.vo.RiskSnoozeReqVO request) {
        snoozeService.snooze(request.getKind(), request.getOpportunityId(), request.getChannelPartyId(),
                request.getFingerprint(), request.getUntilDate());
        return success(true);
    }

    @GetMapping("/snooze/list")
    @Operation(summary = "看已静默的")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<List<java.util.Map<String, Object>>> snoozeList() {
        // 带上被关掉那件事的标题：「还款承诺到期 · 3 天后恢复」看不出是哪家渠道、哪一期
        return success(snoozeService.listWithTitle());
    }

    @DeleteMapping("/snooze/delete")
    @Operation(summary = "恢复（取消静默）")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Boolean> snoozeDelete(@RequestParam("id") Long id) {
        snoozeService.resume(id);
        return success(true);
    }

    @PostMapping("/scan")
    @PreAuthorize("@ss.hasPermission('channel:task:scan')")
    public CommonResult<Integer> scan() {
        return success(reminderService.scan());
    }

    @PostMapping("/change-status")
    @PreAuthorize("@ss.hasPermission('channel:task:update')")
    public CommonResult<Boolean> changeStatus(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        reminderService.changeTaskStatus(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得内部跟进与催办待办")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<TaskRespVO> getTask(@RequestParam("id") Long id) {
        TaskDO task = taskService.getTask(id);
        return success(BeanUtils.toBean(task, TaskRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得内部跟进与催办待办分页")
    @PreAuthorize("@ss.hasPermission('channel:task:query')")
    public CommonResult<PageResult<TaskRespVO>> getTaskPage(@Valid TaskPageReqVO pageReqVO) {
        PageResult<TaskDO> pageResult = taskService.getTaskPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, TaskRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出内部跟进与催办待办 Excel")
    @PreAuthorize("@ss.hasPermission('channel:task:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportTaskExcel(@Valid TaskPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<TaskDO> list = taskService.getTaskPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "内部跟进与催办待办.xls", "数据", TaskRespVO.class,
                        BeanUtils.toBean(list, TaskRespVO.class));
    }

}
