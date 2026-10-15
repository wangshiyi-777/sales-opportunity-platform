package com.company.sales.module.channel.controller.admin.importexcel;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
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

    @PostMapping("/preview")
    @Operation(summary = "预览导入：列出每个项目将新建/更新/跳过的内容，不写数据")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ExcelImportResultVO> preview(@RequestParam("file") MultipartFile file) throws IOException {
        try (InputStream input = file.getInputStream()) {
            return success(importService.importExcel(input, true));
        }
    }

    @PostMapping("/apply")
    @Operation(summary = "执行导入：按项目新建或更新，每行独立事务")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<ExcelImportResultVO> apply(@RequestParam("file") MultipartFile file) throws IOException {
        try (InputStream input = file.getInputStream()) {
            return success(importService.importExcel(input, false));
        }
    }

    @PostMapping("/remark-fix")
    @Operation(summary = "修正备注解析（类型或日期），下次导入同一条按修正处理")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> remarkFix(@jakarta.validation.Valid @RequestBody com.company.sales.module.channel.controller.admin.importexcel.vo.RemarkFixReqVO request) {
        importService.saveRemarkFix(request);
        return success(true);
    }
}
