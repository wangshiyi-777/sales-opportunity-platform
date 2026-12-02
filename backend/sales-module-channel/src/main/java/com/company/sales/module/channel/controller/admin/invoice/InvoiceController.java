package com.company.sales.module.channel.controller.admin.invoice;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoicePageReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceRespVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 渠道开票")
@RestController
@RequestMapping("/channel/invoice")
@Validated
public class InvoiceController {

    @Resource
    private ChannelInvoiceService invoiceService;

    @PostMapping("/save-draft")
    @Operation(summary = "新增或修改待开票（按应收计划，可部分开票）")
    @PreAuthorize("@ss.hasAnyPermissions('channel:invoice:create','channel:invoice:update')")
    public CommonResult<Long> saveDraft(@Valid @RequestBody InvoiceSaveReqVO request) {
        return success(invoiceService.saveDraft(request));
    }

    @PostMapping("/issue")
    @Operation(summary = "登记发票已开具（发票号码、开票日期）")
    @PreAuthorize("@ss.hasPermission('channel:invoice:issue')")
    public CommonResult<Boolean> issue(@Valid @RequestBody InvoiceIssueReqVO request) {
        invoiceService.issue(request);
        return success(true);
    }

    @PostMapping("/void")
    @Operation(summary = "作废/红冲发票或取消待开票（需原因）")
    @PreAuthorize("@ss.hasPermission('channel:invoice:void')")
    public CommonResult<Boolean> voidInvoice(@Valid @RequestBody ChannelStatusReqVO request) {
        invoiceService.voidInvoice(request);
        return success(true);
    }

    @PutMapping("/update-no")
    @Operation(summary = "补录发票号（导入补登的发票）")
    @PreAuthorize("@ss.hasPermission('channel:invoice:update')")
    public CommonResult<Boolean> updateInvoiceNo(@RequestParam("id") Long id,
                                                 @RequestParam("lockVersion") Integer lockVersion,
                                                 @RequestParam("invoiceNo") String invoiceNo) {
        invoiceService.updateInvoiceNo(id, lockVersion, invoiceNo);
        return success(true);
    }

    @GetMapping("/allocations")
    @PreAuthorize("@ss.hasPermission('channel:invoice:query')")
    public CommonResult<java.util.List<InvoiceSaveReqVO.Allocation>> allocations(@RequestParam("id") Long id) {
        return success(invoiceService.allocations(id));
    }

    @PostMapping("/red-offset")
    @PreAuthorize("@ss.hasPermission('channel:invoice:void')")
    public CommonResult<Long> redOffset(@Valid @RequestBody com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceRedOffsetReqVO request) {
        return success(invoiceService.redOffset(request));
    }

    @GetMapping("/get")
    @Operation(summary = "获得开票记录")
    @PreAuthorize("@ss.hasPermission('channel:invoice:query')")
    public CommonResult<InvoiceRespVO> get(@RequestParam("id") Long id) {
        return success(BeanUtils.toBean(invoiceService.getInvoice(id), InvoiceRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "获得开票记录分页")
    @PreAuthorize("@ss.hasPermission('channel:invoice:query')")
    public CommonResult<PageResult<InvoiceRespVO>> page(@Valid InvoicePageReqVO request) {
        return success(BeanUtils.toBean(invoiceService.getInvoicePage(request), InvoiceRespVO.class));
    }
}
