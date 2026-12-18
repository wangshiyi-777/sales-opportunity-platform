package com.company.sales.module.channel.controller.admin.inbox;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.service.inbox.ChannelInboxAdoptService;
import com.company.sales.module.channel.service.inbox.ChannelInboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

/**
 * 全局「随手丢」收件箱（二期 §2.1）。
 *
 * <p>只收不写账：投递后返回 AI 拆出的候选卡片，人点确认才由采纳接口落库。
 */
@Tag(name = "管理后台 - 随手丢收件箱")
@RestController
@RequestMapping("/channel/inbox")
@Validated
public class ChannelInboxController {

    @Resource
    private ChannelInboxService inboxService;

    @Resource
    private ChannelInboxAdoptService inboxAdoptService;

    /** 四期（M-6）：上传附件用 */
    @Resource
    private com.company.sales.module.infra.service.file.FileService fileService;

    @PostMapping("/submit")
    @Operation(summary = "投递一条（粘贴文本或拖入文件），返回 AI 拆出的候选卡片")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    public CommonResult<Map<String, Object>> submit(@Valid @RequestBody ChannelInboxService.SubmitRequest request) {
        return success(inboxService.submit(request));
    }

    /**
     * 四期（M-6）：上传附件并直接返回 {@code infra_file} 编号。
     *
     * <p>H5 原来上传后要翻 {@code /infra/file/page} 按 URL 找回编号，
     * 业务角色通常没有 {@code infra:file:query} 权限；给它授权又能浏览全租户文件。
     * 这里由后端一次完成「上传 + 入库 + 返回编号」，调用方只需要 {@code inbox:create}。
     */
    @PostMapping("/upload")
    @Operation(summary = "上传附件并返回文件编号（收件箱 / 验收单用）")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create')")
    public CommonResult<Map<String, Object>> upload(
            @org.springframework.web.bind.annotation.RequestParam("file")
            org.springframework.web.multipart.MultipartFile file) throws java.io.IOException {
        if (file == null || file.isEmpty()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(), "请选择要上传的文件");
        }
        // 安全（F-08）：与 /infra/file/upload 同一套黑名单，拒绝 html / svg / xml / js 等可执行或可执行标记类型
        if (com.company.sales.module.infra.framework.file.core.utils.FileTypeUtils.isForbiddenUpload(
                file.getBytes(), file.getOriginalFilename())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "该文件类型不被允许（如 html、svg、xml、js 等可执行文件），请改为图片、PDF、Office 文档、文本或压缩包");
        }
        var stored = fileService.createFileReturning(file.getBytes(), file.getOriginalFilename(), null,
                file.getContentType());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("id", stored.getId());
        result.put("name", stored.getName());
        result.put("url", stored.getUrl());
        result.put("size", stored.getSize());
        return success(result);
    }

    @PostMapping("/extract")
    @Operation(summary = "只把附件转成文字，不落库（对话输入框上传附件时先调这个）")
    @PreAuthorize("@ss.hasPermission('channel:inbox:create') or @ss.hasPermission('channel:assistant:query')")
    public CommonResult<Map<String, Object>> extract(@Valid @RequestBody ExtractRequest request) {
        return success(inboxService.extract(request.fileIds()));
    }

    @GetMapping("/list")
    @Operation(summary = "待确认收件箱列表")
    @Parameter(name = "status", description = "pending_confirm（默认）/ adopted / ignored")
    @PreAuthorize("@ss.hasPermission('channel:inbox:query')")
    public CommonResult<List<Map<String, Object>>> list(
            @RequestParam(value = "status", required = false) String status) {
        return success(inboxService.list(status));
    }

    @GetMapping("/handled")
    @Operation(summary = "最近处理过的收件（已入库 / 已忽略），只读")
    @Parameter(name = "limit", description = "最多几条，默认 10，上限 50")
    @PreAuthorize("@ss.hasPermission('channel:inbox:query')")
    public CommonResult<List<Map<String, Object>>> handled(
            @RequestParam(value = "limit", required = false) Integer limit) {
        return success(inboxService.handled(limit == null ? 10 : limit));
    }

    @PutMapping("/ignore")
    @Operation(summary = "忽略一条收件")
    @Parameter(name = "id", description = "收件编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:inbox:ignore')")
    public CommonResult<Boolean> ignore(@RequestParam("id") Long id) {
        inboxService.ignore(id);
        return success(true);
    }

    @PutMapping("/adopt")
    @Operation(summary = "确认入库：把勾选的卡片写进对应业务表（整批一个事务）")
    @PreAuthorize("@ss.hasPermission('channel:inbox:adopt')")
    public CommonResult<Integer> adopt(@Valid @RequestBody ChannelInboxAdoptService.AdoptRequest request) {
        return success(inboxAdoptService.adopt(request));
    }

    /** 只转写附件的入参 */
    public record ExtractRequest(
            @io.swagger.v3.oas.annotations.media.Schema(description = "infra_file 编号数组 JSON，如 [1,2]")
            String fileIds) {
    }
}
