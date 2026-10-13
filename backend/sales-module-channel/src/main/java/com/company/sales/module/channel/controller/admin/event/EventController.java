package com.company.sales.module.channel.controller.admin.event;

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

import com.company.sales.module.channel.controller.admin.event.vo.*;
import com.company.sales.module.channel.dal.dataobject.event.EventDO;
import com.company.sales.module.channel.service.event.EventService;

@Tag(name = "管理后台 - 业务时间线与关键状态事件")
@RestController
@RequestMapping("/channel/event")
@Validated
public class EventController {

    @Resource
    private EventService eventService;

    @GetMapping("/get")
    @Operation(summary = "获得业务时间线与关键状态事件")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:event:query')")
    public CommonResult<EventRespVO> getEvent(@RequestParam("id") Long id) {
        EventDO event = eventService.getEvent(id);
        return success(BeanUtils.toBean(event, EventRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得业务时间线与关键状态事件分页")
    @PreAuthorize("@ss.hasPermission('channel:event:query')")
    public CommonResult<PageResult<EventRespVO>> getEventPage(@Valid EventPageReqVO pageReqVO) {
        PageResult<EventDO> pageResult = eventService.getEventPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, EventRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出业务时间线与关键状态事件 Excel")
    @PreAuthorize("@ss.hasPermission('channel:event:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportEventExcel(@Valid EventPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<EventDO> list = eventService.getEventPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "业务时间线与关键状态事件.xls", "数据", EventRespVO.class,
                        BeanUtils.toBean(list, EventRespVO.class));
    }

}
