package com.company.sales.module.channel.controller.admin.receiptallocation;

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

import com.company.sales.module.channel.controller.admin.receiptallocation.vo.*;
import com.company.sales.module.channel.dal.dataobject.receiptallocation.ReceiptAllocationDO;
import com.company.sales.module.channel.service.receiptallocation.ReceiptAllocationService;

@Tag(name = "管理后台 - 到账与应收计划核销")
@RestController
@RequestMapping("/channel/receipt-allocation")
@Validated
public class ReceiptAllocationController {

    @Resource
    private ReceiptAllocationService receiptAllocationService;

    @PostMapping("/allocate")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:allocate')")
    public CommonResult<Long> allocate(@Valid @RequestBody ReceiptAllocationSaveReqVO reqVO) { return success(receiptAllocationService.allocate(reqVO)); }

    @PostMapping("/reverse")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:reverse')")
    public CommonResult<Boolean> reverse(@Valid @RequestBody ReceiptAllocationReverseReqVO request) {
        receiptAllocationService.reverse(request.getId(), request.getReason());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得到账与应收计划核销")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:query')")
    public CommonResult<ReceiptAllocationRespVO> getReceiptAllocation(@RequestParam("id") Long id) {
        ReceiptAllocationDO receiptAllocation = receiptAllocationService.getReceiptAllocation(id);
        return success(BeanUtils.toBean(receiptAllocation, ReceiptAllocationRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得到账与应收计划核销分页")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:query')")
    public CommonResult<PageResult<ReceiptAllocationRespVO>> getReceiptAllocationPage(@Valid ReceiptAllocationPageReqVO pageReqVO) {
        PageResult<ReceiptAllocationDO> pageResult = receiptAllocationService.getReceiptAllocationPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, ReceiptAllocationRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出到账与应收计划核销 Excel")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceiptAllocationExcel(@Valid ReceiptAllocationPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        pageReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<ReceiptAllocationDO> list = receiptAllocationService.getReceiptAllocationPage(pageReqVO).getList();
        // 导出 Excel
        ExcelUtils.write(response, "到账与应收计划核销.xls", "数据", ReceiptAllocationRespVO.class,
                        BeanUtils.toBean(list, ReceiptAllocationRespVO.class));
    }

}
