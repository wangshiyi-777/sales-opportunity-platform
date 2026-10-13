package com.company.sales.module.channel.controller.admin.receivableplan;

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

import com.company.sales.module.channel.controller.admin.receivableplan.vo.*;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;

@Tag(name = "管理后台 - 本方合同应收计划")
@RestController
@RequestMapping("/channel/receivable-plan")
@Validated
public class ReceivablePlanController {

    @Resource
    private ReceivablePlanService receivablePlanService;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:create')")
    public CommonResult<Long> createReceivablePlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) { return success(receivablePlanService.createReceivablePlan(reqVO)); }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:update')")
    public CommonResult<Boolean> updateReceivablePlan(@Valid @RequestBody ReceivablePlanSaveReqVO reqVO) { receivablePlanService.updateReceivablePlan(reqVO); return success(true); }

    @PostMapping("/cancel")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:cancel')")
    public CommonResult<Boolean> cancelReceivablePlan(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        receivablePlanService.cancelReceivablePlan(request.getId(), request.getLockVersion(), request.getReason());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得本方合同应收计划")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<ReceivablePlanRespVO> getReceivablePlan(@RequestParam("id") Long id) {
        ReceivablePlanDO receivablePlan = receivablePlanService.getReceivablePlan(id);
        return success(BeanUtils.toBean(receivablePlan, ReceivablePlanRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得本方合同应收计划分页")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:query')")
    public CommonResult<PageResult<ReceivablePlanRespVO>> getReceivablePlanPage(@Valid ReceivablePlanPageReqVO pageReqVO) {
        PageResult<ReceivablePlanDO> pageResult = receivablePlanService.getReceivablePlanPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ReceivablePlanRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出本方合同应收计划 Excel")
    @PreAuthorize("@ss.hasPermission('channel:receivable-plan:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceivablePlanExcel(@Valid ReceivablePlanPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ReceivablePlanDO> list = receivablePlanService.getReceivablePlanPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "本方合同应收计划.xls", "数据", ReceivablePlanRespVO.class,
                        BeanUtils.toBean(list, ReceivablePlanRespVO.class));
    }

}
