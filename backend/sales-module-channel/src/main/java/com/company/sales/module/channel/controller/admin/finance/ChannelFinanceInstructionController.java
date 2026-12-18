package com.company.sales.module.channel.controller.admin.finance;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 财务「待开票 / 待查账」极简指令池（二期 §2.5）。
 */
@Tag(name = "管理后台 - 财务开票与查账指令")
@RestController
@RequestMapping("/channel/finance-instruction")
@Validated
public class ChannelFinanceInstructionController {

    @Resource
    private ChannelFinanceInstructionService instructionService;

    @PostMapping("/create")
    @Operation(summary = "发起指令：通知开票 / 请查到账")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:create')")
    public CommonResult<Long> create(@Valid @RequestBody ChannelFinanceInstructionService.Request request) {
        return success(instructionService.create(request));
    }

    @GetMapping("/weekly-throughput")
    @Operation(summary = "财务本周处理量：本周 / 上周开票与查账数、平均处理小时数")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:handle')")
    public CommonResult<java.util.Map<String, Object>> weeklyThroughput() {
        return success(instructionService.weeklyThroughput());
    }

    @GetMapping("/pending")
    @Operation(summary = "财务待办双队列（instructionType 不传则两类都返回）")
    @Parameter(name = "instructionType", description = "issue_invoice 待开票 / check_receipt 待查账")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:handle')")
    public CommonResult<List<Map<String, Object>>> pending(
            @RequestParam(value = "instructionType", required = false) String instructionType) {
        return success(instructionService.pending(instructionType));
    }

    @GetMapping("/mine")
    @Operation(summary = "我发起的指令与回执（商务工作台）")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:create')")
    public CommonResult<List<Map<String, Object>>> mine() {
        return success(instructionService.mine());
    }

    @PutMapping("/confirm-receipt")
    @Operation(summary = "确认已到账：一步完成创建到账、确认、顺位核销")
    @Parameter(name = "id", description = "指令编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:handle')")
    public CommonResult<Map<String, Object>> confirmReceipt(@RequestParam("id") Long id,
            @Valid @RequestBody ChannelFinanceInstructionService.ReceiptConfirmRequest request) {
        var result = instructionService.confirmReceipt(id, request);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receiptId", result.receiptId());
        data.put("bankFee", result.bankFee());
        return success(data);
    }

    @PutMapping("/not-arrived")
    @Operation(summary = "暂未到账：退回发起人")
    @Parameter(name = "id", description = "指令编号", required = true)
    @Parameter(name = "note", description = "回执说明，如「截至今日 16:00 未见入账」")
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:handle')")
    public CommonResult<Boolean> notArrived(@RequestParam("id") Long id,
            @RequestParam(value = "note", required = false) String note) {
        instructionService.notArrived(id, note);
        return success(true);
    }

    @PutMapping("/issue-invoice")
    @Operation(summary = "已开出并回传：创建并签发发票，按期次顺位分摊")
    @Parameter(name = "id", description = "指令编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:finance:instruction:handle')")
    public CommonResult<Long> issueInvoice(@RequestParam("id") Long id,
            @Valid @RequestBody ChannelFinanceInstructionService.InvoiceIssuedRequest request) {
        return success(instructionService.issueInvoice(id, request));
    }
}
