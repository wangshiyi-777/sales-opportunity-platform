package com.company.sales.module.channel.controller.admin.backup;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.util.servlet.ServletUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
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
@Slf4j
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
        // R6-12（B2）：不再把整份备份读进堆内存再写出，改为带 Content-Length 的流式复制——
        // 备份是全库账目，整份读入在大库上会把堆顶满。
        java.nio.file.Path path = backupService.resolve(name);
        if (path == null) {
            ServletUtils.writeJSON(response, CommonResult.error(400, "备份文件不存在"));
            return;
        }
        // 先确认文件存在、可读并拿到大小，再设置下载响应头。
        // 否则文件已被 prune / 并发删除时，浏览器会把后面的 400 JSON 当成 .xlsx 附件下载。
        long size;
        try {
            size = java.nio.file.Files.size(path);
        } catch (java.nio.file.NoSuchFileException | java.nio.file.InvalidPathException missing) {
            ServletUtils.writeJSON(response, CommonResult.error(400, "备份文件不存在"));
            return;
        } catch (java.io.IOException error) {
            log.warn("[download][备份文件不可读：{}]", error.getMessage());
            ServletUtils.writeJSON(response, CommonResult.error(400, "备份文件不存在"));
            return;
        }
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename*=utf-8''"
                + URLEncoder.encode(name, StandardCharsets.UTF_8));
        // P2-7：取大小到真正复制之间文件仍可能被 prune，复制阶段的 IO 异常按「文件不存在」回 400；
        // 写 400 JSON 前先 reset，清掉已经写出的下载头，避免浏览器把错误 JSON 当备份下载。
        try {
            response.setContentLengthLong(size);
            java.nio.file.Files.copy(path, response.getOutputStream());
            response.getOutputStream().flush();
        } catch (java.nio.file.NoSuchFileException | java.nio.file.InvalidPathException missing) {
            writeMissing(response);
        } catch (java.io.IOException error) {
            log.warn("[download][备份下载失败：{}]", error.getMessage());
            if (!response.isCommitted()) {
                writeMissing(response);
            }
        }
    }

    /** 清掉已写出的下载头与缓冲，再回 400 JSON（避免浏览器把错误 JSON 当作 .xlsx 下载）。 */
    private static void writeMissing(HttpServletResponse response) {
        if (!response.isCommitted()) {
            response.reset();
        }
        ServletUtils.writeJSON(response, CommonResult.error(400, "备份文件不存在"));
    }

    @GetMapping("/reconcile")
    @Operation(summary = "迁移对账：Excel 合计 vs 系统合计（合同额 / 已收 / 还欠，按渠道）")
    // R6-14：对账同样是全量账目（含成本、约定价、还欠），与 /download 同级，必须叠加 finance:secret，
    // 不能只凭 backup:query 就放行。
    @PreAuthorize("@ss.hasPermission('channel:backup:query') and @ss.hasPermission('channel:finance:secret')")
    public CommonResult<Map<String, Object>> reconcile() {
        return success(reconcileService.compare());
    }
}
