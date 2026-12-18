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

    @Resource
    private com.company.sales.module.channel.service.finance.ChannelFinanceReadGuard financeReadGuard;
    @Resource
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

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
        // F-12：核销金额要求合同经办门槛，不能读纯交付协助的单子（核销挂到账 -> 商机）
        financeReadGuard.requireReadByReceipt(requireReceiptId(id));
        ReceiptAllocationDO receiptAllocation = receiptAllocationService.getReceiptAllocation(id);
        return success(BeanUtils.toBean(receiptAllocation, ReceiptAllocationRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得到账与应收计划核销分页")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:query')")
    public CommonResult<PageResult<ReceiptAllocationRespVO>> getReceiptAllocationPage(@Valid ReceiptAllocationPageReqVO pageReqVO) {
        // F-12/P1#3：分页与导出同门槛；「商务或纯财务」视图下查询，total 由数据库算
        financeReadGuard.requireRead(null);
        PageResult<ReceiptAllocationDO> pageResult = financeReadGuard.withFinanceReadScope(
                () -> receiptAllocationService.getReceiptAllocationPage(pageReqVO));
        return success(BeanUtils.toBean(pageResult, ReceiptAllocationRespVO.class));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "导出到账与应收计划核销 Excel")
    @PreAuthorize("@ss.hasPermission('channel:receipt-allocation:export')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportReceiptAllocationExcel(@Valid ReceiptAllocationPageReqVO pageReqVO,
              HttpServletResponse response) throws IOException {
        // F-12：导出核销同门槛
        financeReadGuard.requireRead(null);
        pageReqVO.setPageSize(com.company.sales.module.channel.util.ChannelExportLimiter.cap());
        List<ReceiptAllocationDO> list = financeReadGuard.withFinanceReadScope(
                () -> receiptAllocationService.getReceiptAllocationPage(pageReqVO).getList());
        com.company.sales.module.channel.util.ChannelExportLimiter.assertWithinLimit(list, "到账 / 期次 / 时间");
        ExcelUtils.write(response, "到账与应收计划核销.xls", "数据", ReceiptAllocationRespVO.class,
                BeanUtils.toBean(list, ReceiptAllocationRespVO.class));
    }


    /** 取核销记录的到账编号（找不到按未找到处理），用于关系校验 */
    private Long requireReceiptId(Long allocationId) {
        return jdbcTemplate.queryForList(
                "SELECT receipt_id FROM channel_receipt_allocation WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, allocationId,
                com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId()).stream().findFirst()
                .orElseThrow(() -> new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE));
    }

}
