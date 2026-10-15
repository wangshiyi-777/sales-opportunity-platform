package com.company.sales.module.channel.controller.admin.importexcel;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportBatchRespVO;
import org.springframework.web.bind.annotation.GetMapping;
import com.company.sales.module.channel.service.importexcel.ChannelExcelImportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - Excel 项目进展导入")
@RestController
@RequestMapping("/channel/import/excel")
public class ChannelExcelImportController {

    @Resource
    private ChannelExcelImportService importService;
    @Resource
    private com.company.sales.module.channel.service.importexcel.ChannelImportBatchService batchService;

    @PostMapping("/preview")
    @Operation(summary = "预览导入：列出每个项目将新建/更新/跳过的内容，不写数据")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ExcelImportResultVO> preview(@RequestParam("file") MultipartFile file) throws IOException {
        return success(importService.importExcel(file.getBytes(), file.getOriginalFilename(), true));
    }

    @PostMapping("/apply")
    @Operation(summary = "执行导入：按项目新建或更新，每行独立事务")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ExcelImportResultVO> apply(@RequestParam("file") MultipartFile file) throws IOException {
        return success(importService.importExcel(file.getBytes(), file.getOriginalFilename(), false));
    }

    @PostMapping("/remark-fix")
    @Operation(summary = "修正备注解析（类型或日期），下次导入同一条按修正处理")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> remarkFix(@jakarta.validation.Valid @RequestBody com.company.sales.module.channel.controller.admin.importexcel.vo.RemarkFixReqVO request) {
        importService.saveRemarkFix(request);
        return success(true);
    }

    @GetMapping("/batch/list")
    @Operation(summary = "导入记录（最近 50 次）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<java.util.List<ImportBatchRespVO>> batches() {
        return success(batchService.list());
    }

    @GetMapping("/batch/get")
    @Operation(summary = "导入记录详情（逐项变化）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ImportBatchRespVO> batch(@RequestParam("id") Long id) {
        return success(batchService.get(id));
    }

    @GetMapping("/batch/revert-check")
    @Operation(summary = "撤回前检查：只能撤回最近一次；列出导入后又改过的商机")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ImportBatchRespVO.RevertCheck> revertCheck(@RequestParam("id") Long id) {
        return success(batchService.revertCheck(id));
    }

    @PostMapping("/batch/revert")
    @Operation(summary = "撤回导入（倒序恢复）；skipConflicts=true 时跳过导入后又改过的商机")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ImportBatchRespVO.RevertResult> revert(@RequestParam("id") Long id,
                                                              @RequestParam(value = "skipConflicts", defaultValue = "false") boolean skipConflicts) {
        return success(batchService.revert(id, skipConflicts));
    }

    @PostMapping("/alias")
    @Operation(summary = "确认两个名称是同一个客户/渠道，以后导入时自动合并")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> alias(@RequestParam("alias") String alias, @RequestParam("canonicalName") String canonicalName) {
        importService.saveAlias(alias, canonicalName);
        return success(true);
    }

    @PostMapping("/mark-lost")
    @Operation(summary = "表里已没有的项目标记丢单（已赢单的跳过）")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Integer> markLost(@RequestBody java.util.List<Long> ids,
                                          @RequestParam(value = "reason", required = false) String reason) {
        return success(importService.markLost(ids, reason));
    }
}
