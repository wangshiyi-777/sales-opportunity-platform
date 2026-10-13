package com.company.sales.module.channel.controller.admin.acceptance;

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

import com.company.sales.module.channel.controller.admin.acceptance.vo.*;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import com.company.sales.module.channel.service.acceptance.AcceptanceService;

@Tag(name = "管理后台 - 项目验收记录")
@RestController
@RequestMapping("/channel/acceptance")
@Validated
public class AcceptanceController {

    @Resource
    private AcceptanceService acceptanceService;

    @Resource
    private com.company.sales.module.channel.service.delivery.ChannelDeliveryService workflowService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:create')")
    public CommonResult<Long> create(@Valid @RequestBody AcceptanceSaveReqVO request) {
        return success(workflowService.createAcceptance(request));
    }

    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:confirm')")
    public CommonResult<Boolean> confirm(@Valid @RequestBody AcceptanceResultReqVO request) {
        workflowService.recordAcceptanceResult(request);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得项目验收记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<AcceptanceRespVO> getAcceptance(@RequestParam("id") Long id) {
        AcceptanceDO acceptance = acceptanceService.getAcceptance(id);
        return success(BeanUtils.toBean(acceptance, AcceptanceRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得项目验收记录分页")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:query')")
    public CommonResult<PageResult<AcceptanceRespVO>> getAcceptancePage(@Valid AcceptancePageReqVO pageReqVO) {
        PageResult<AcceptanceDO> pageResult = acceptanceService.getAcceptancePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AcceptanceRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出项目验收记录 Excel")
    @PreAuthorize("@ss.hasPermission('channel:acceptance:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportAcceptanceExcel(@Valid AcceptancePageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AcceptanceDO> list = acceptanceService.getAcceptancePage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "项目验收记录.xls", "数据", AcceptanceRespVO.class,
                        BeanUtils.toBean(list, AcceptanceRespVO.class));
    }

}
