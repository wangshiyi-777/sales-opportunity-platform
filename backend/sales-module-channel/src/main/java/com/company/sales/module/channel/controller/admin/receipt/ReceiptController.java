package com.company.sales.module.channel.controller.admin.receipt;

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

import com.company.sales.module.channel.controller.admin.receipt.vo.*;
import com.company.sales.module.channel.dal.dataobject.receipt.ReceiptDO;
import com.company.sales.module.channel.service.receipt.ReceiptService;

@Tag(name = "管理后台 - 实际到账流水")
@RestController
@RequestMapping("/channel/receipt")
@Validated
public class ReceiptController {

    @Resource
    private ReceiptService receiptService;

    @Resource
    private com.company.sales.module.channel.service.finance.ChannelFinanceReadGuard financeReadGuard;

    @PostMapping("/create")
    @PreAuthorize("@ss.hasPermission('channel:receipt:create')")
    public CommonResult<Long> createReceipt(@Valid @RequestBody ReceiptSaveReqVO reqVO) { return success(receiptService.createReceipt(reqVO)); }

    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermission('channel:receipt:update')")
    public CommonResult<Boolean> updateReceipt(@Valid @RequestBody ReceiptSaveReqVO reqVO) { receiptService.updateReceipt(reqVO); return success(true); }

    @PostMapping("/void")
    @PreAuthorize("@ss.hasPermission('channel:receipt:void')")
    public CommonResult<Boolean> voidReceipt(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request) {
        receiptService.voidReceipt(request.getId(), request.getLockVersion(), request.getReason());
        return success(true);
    }

    @PostMapping("/confirm")
    @PreAuthorize("@ss.hasPermission('channel:receipt:confirm')")
    public CommonResult<Boolean> confirmReceipt(@Valid @RequestBody com.company.sales.module.channel.controller.admin.common.vo.ChannelIdVersionReqVO request) {
        receiptService.confirmReceipt(request.getId(), request.getLockVersion());
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得实际到账流水")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('channel:receipt:query')")
    public CommonResult<ReceiptRespVO> getReceipt(@RequestParam("id") Long id) {
        // F-12：到账金额要求合同经办门槛，且不能读纯交付协助的单子
        financeReadGuard.requireReadByReceipt(id);
        ReceiptDO receipt = receiptService.getReceipt(id);
        return success(BeanUtils.toBean(receipt, ReceiptRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得实际到账流水分页")
    @PreAuthorize("@ss.hasPermission('channel:receipt:query')")
    public CommonResult<PageResult<ReceiptRespVO>> getReceiptPage(@Valid ReceiptPageReqVO pageReqVO) {
        // F-12/P1#3：分页与导出同门槛；在「商务或纯财务」视图下查询，total 由数据库按同一谓词算，
        // 不再「先查全量再内存裁剪」——避免分页 total 与实际页错位。
        financeReadGuard.requireRead(null);
        PageResult<ReceiptDO> pageResult = financeReadGuard.withFinanceReadScope(
                () -> receiptService.getReceiptPage(pageReqVO));
        return success(BeanUtils.toBean(pageResult, ReceiptRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出实际到账流水 Excel")
    @PreAuthorize("@ss.hasPermission('channel:receipt:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceiptExcel(@Valid ReceiptPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // F-12：导出到账流水同样要求合同经办门槛
        financeReadGuard.requireRead(null);
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<ReceiptDO> list = financeReadGuard.withFinanceReadScope(
                () -> receiptService.getReceiptPage(pageReqVO).getList());
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "付款方 / 时间");
        ExcelUtils.write(response, "实际到账流水.xls", "数据", ReceiptRespVO.class,
                BeanUtils.toBean(list, ReceiptRespVO.class));
    }

}
