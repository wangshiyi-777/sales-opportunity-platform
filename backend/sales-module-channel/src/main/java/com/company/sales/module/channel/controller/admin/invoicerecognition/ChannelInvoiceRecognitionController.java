package com.company.sales.module.channel.controller.admin.invoicerecognition;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionConfirmReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionCreateReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionRespVO;
import com.company.sales.module.channel.service.invoicerecognition.ChannelInvoiceRecognitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 发票照片识别")
@RestController
@RequestMapping("/channel/invoice-recognition")
@Validated
public class ChannelInvoiceRecognitionController {

    @Resource
    private ChannelInvoiceRecognitionService recognitionService;

    @GetMapping("/list")
    @Operation(summary = "发票照片识别记录列表")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<InvoiceRecognitionRespVO>> list() {
        return success(recognitionService.list());
    }

    @PostMapping("/create")
    @Operation(summary = "上传发票照片，登记待确认记录（无 OCR 模型，需人工填写）")
    @PreAuthorize("@ss.hasPermission('channel:invoice:create')")
    public CommonResult<Long> create(@Valid @RequestBody InvoiceRecognitionCreateReqVO request) {
        return success(recognitionService.create(request));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认识别结果并生成开票记录")
    @PreAuthorize("@ss.hasPermission('channel:invoice:create')")
    public CommonResult<Long> confirm(@Valid @RequestBody InvoiceRecognitionConfirmReqVO request) {
        return success(recognitionService.confirm(request));
    }

    @PostMapping("/reject")
    @Operation(summary = "拒绝识别记录")
    @PreAuthorize("@ss.hasPermission('channel:invoice:create')")
    public CommonResult<Boolean> reject(@RequestParam("id") Long id) {
        recognitionService.reject(id);
        return success(true);
    }
}
