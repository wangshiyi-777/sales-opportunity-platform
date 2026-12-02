package com.company.sales.module.channel.controller.admin.backup;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.servlet.ServletUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.company.sales.module.channel.service.backup.ChannelExcelBackupService;
import com.company.sales.module.channel.service.backup.ChannelReconcileService;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 管理后台 - 导入与备份：全量 Excel 备份的导出 / 下载，以及 Excel 迁移对账。
 */
@Tag(name = "管理后台 - 渠道导入与备份")
@RestController
@RequestMapping("/channel/backup")
@Validated
public class ChannelBackupController {

    @Resource
    private ChannelExcelBackupService backupService;
    @Resource
    private ChannelReconcileService reconcileService;

    @GetMapping("/list")
    @Operation(summary = "备份文件列表（新的在前，服务器只留最近 8 份）")
    @PreAuthorize("@ss.hasPermission('channel:backup:query')")
    public CommonResult<List<Map<String, Object>>> list() {
        return success(backupService.list());
    }

    @PostMapping("/export")
    @Operation(summary = "立即导出一份全量 Excel")
    @PreAuthorize("@ss.hasPermission('channel:backup:export')")
    public CommonResult<String> export() {
        return success(backupService.export());
    }

    @GetMapping("/download")
    @Operation(summary = "下载某份备份")
    @Parameter(name = "name", description = "备份文件名", required = true)
    // 四期（P-18）：备份是全量账目（含成本、约定价、还欠），与「老板私账」同级别，
    // 单有 backup:query 不够，还需要 finance:secret。
    @PreAuthorize("@ss.hasPermission('channel:backup:query') and @ss.hasPermission('channel:finance:secret')")
    public void download(@RequestParam("name") @NotBlank String name, HttpServletResponse response)
            throws IOException {
        byte[] bytes = backupService.load(name);
        if (bytes == null) {
            ServletUtils.writeJSON(response, CommonResult.error(400, "备份文件不存在"));
            return;
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode(name, StandardCharsets.UTF_8));
        response.getOutputStream().write(bytes);
        response.getOutputStream().flush();
    }

    @GetMapping("/reconcile")
    @Operation(summary = "迁移对账：Excel 合计 vs 系统合计（合同额 / 已收 / 还欠，按渠道）")
    @PreAuthorize("@ss.hasPermission('channel:backup:query')")
    public CommonResult<Map<String, Object>> reconcile() {
        return success(reconcileService.compare());
    }
}
