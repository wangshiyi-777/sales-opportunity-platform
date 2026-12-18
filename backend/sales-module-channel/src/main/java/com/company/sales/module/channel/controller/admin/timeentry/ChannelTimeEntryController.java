package com.company.sales.module.channel.controller.admin.timeentry;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntryRespVO;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntrySaveReqVO;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntrySummaryRespVO;
import com.company.sales.module.channel.service.timeentry.ChannelTimeEntryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 时间投入")
@RestController
@RequestMapping("/channel/time-entry")
@Validated
public class ChannelTimeEntryController {

    @Resource
    private ChannelTimeEntryService timeEntryService;

    @GetMapping("/list")
    @Operation(summary = "时间投入列表")
    @PreAuthorize("@ss.hasPermission('channel:time-entry:query')")
    public CommonResult<List<TimeEntryRespVO>> list(
            @RequestParam(value = "week", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate week,
            @RequestParam(value = "userId", required = false) Long userId) {
        return success(timeEntryService.list(week, userId));
    }

    @PostMapping("/create")
    @Operation(summary = "登记时间投入")
    @PreAuthorize("@ss.hasPermission('channel:time-entry:create')")
    public CommonResult<Long> create(@Valid @RequestBody TimeEntrySaveReqVO request) {
        return success(timeEntryService.create(request));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除时间投入")
    @PreAuthorize("@ss.hasPermission('channel:time-entry:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        timeEntryService.delete(id);
        return success(true);
    }

    @GetMapping("/summary")
    @Operation(summary = "周汇总：按类别小时数、本周回款额与粗略回报")
    @PreAuthorize("@ss.hasPermission('channel:time-entry:query')")
    public CommonResult<TimeEntrySummaryRespVO> summary(
            @RequestParam(value = "week", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate week) {
        return success(timeEntryService.summary(week));
    }
}
