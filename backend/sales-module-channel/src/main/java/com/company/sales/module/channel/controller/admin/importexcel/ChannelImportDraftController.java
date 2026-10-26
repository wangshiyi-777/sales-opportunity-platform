package com.company.sales.module.channel.controller.admin.importexcel;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.module.channel.service.importexcel.ChannelImportDraftService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - Excel 导入草稿")
@RestController
@RequestMapping("/channel/import/draft")
@Validated
public class ChannelImportDraftController {

    @Resource
    private ChannelImportDraftService draftService;

    @PostMapping("/create")
    @Operation(summary = "上传文件，建草稿并后台解析")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Long> create(@RequestParam("file") MultipartFile file) throws Exception {
        return success(draftService.create(file.getBytes(), file.getOriginalFilename(), SecurityFrameworkUtils.getLoginUserId()));
    }

    @GetMapping("/list")
    @Operation(summary = "我未提交的草稿")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<List<Map<String, Object>>> list() {
        return success(draftService.list());
    }

    @GetMapping("/get")
    @Operation(summary = "草稿状态、进度、汇总")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Map<String, Object>> get(@RequestParam("id") Long id) {
        return success(draftService.get(id));
    }

    @GetMapping("/rows")
    @Operation(summary = "行列表")
    @Parameter(name = "id", required = true)
    @Parameter(name = "filter", description = "flagged 有标记、pending/accepted/edited/skipped")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<List<Map<String, Object>>> rows(@RequestParam("id") Long id,
                                                        @RequestParam(value = "filter", required = false) String filter) {
        return success(draftService.rows(id, filter));
    }

    @PutMapping("/row/update")
    @Operation(summary = "改最终值，并记 feedback")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> updateRow(@Valid @RequestBody DraftRowUpdateReqVO request) {
        draftService.updateRow(request.getRowId(), request.getFinalJson(), request.getField(),
                request.getAiValue(), request.getFinalValue(), request.getRawText());
        return success(true);
    }

    @PutMapping("/row/status")
    @Operation(summary = "接受 / 跳过 / 恢复")
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> updateRowStatus(@Valid @RequestBody DraftRowStatusReqVO request) {
        draftService.updateRowStatus(request.getRowIds(), request.getStatus());
        return success(true);
    }

    @PutMapping("/row/accept-clean")
    @Operation(summary = "接受所有没有标记的行")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> acceptClean(@RequestParam("id") Long id) {
        draftService.acceptCleanRows(id);
        return success(true);
    }

    @GetMapping("/submit-blockers")
    @Operation(summary = "提交前检查")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<List<String>> submitBlockers(@RequestParam("id") Long id) {
        return success(draftService.submitBlockers(id));
    }

    @PostMapping("/preview")
    @Operation(summary = "用最终结果跑 dryRun，返回现有导入结果")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO> preview(@RequestParam("id") Long id) {
        return success(draftService.preview(id));
    }

    @PostMapping("/supplement-acceptance")
    @Operation(summary = "补验收：把本次导入建出来、停在验收中的项目补上终验并推到已验收")
    @Parameter(name = "id", description = "草稿编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Integer> supplementAcceptance(@RequestParam("id") Long id) {
        return success(draftService.supplementAcceptance(id));
    }

    @PostMapping("/apply")
    @Operation(summary = "提交：用最终结果跑现有写入，草稿记下 batch_id")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO> apply(@RequestParam("id") Long id) {
        return success(draftService.apply(id));
    }

    @PostMapping("/cancel")
    @Operation(summary = "取消草稿")
    @Parameter(name = "id", required = true)
    @PreAuthorize("@ss.hasPermission('channel:opportunity:import')")
    public CommonResult<Boolean> cancel(@RequestParam("id") Long id) {
        draftService.cancel(id);
        return success(true);
    }

}
