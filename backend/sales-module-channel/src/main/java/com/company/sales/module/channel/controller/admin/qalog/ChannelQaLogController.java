package com.company.sales.module.channel.controller.admin.qalog;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.qalog.vo.QaLogRespVO;
import com.company.sales.module.channel.controller.admin.qalog.vo.QaLogSaveReqVO;
import com.company.sales.module.channel.service.qalog.ChannelQaLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 问答留痕")
@RestController
@RequestMapping("/channel/qa-log")
@Validated
public class ChannelQaLogController {

    @Resource
    private ChannelQaLogService qaLogService;

    @GetMapping("/list")
    @Operation(summary = "问答留痕列表（可按关键词筛选）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<List<QaLogRespVO>> list(@RequestParam(value = "keyword", required = false) String keyword,
                                                @RequestParam(value = "limit", required = false) Integer limit) {
        return success(qaLogService.list(keyword, limit));
    }

    @PostMapping("/create")
    @Operation(summary = "记录问答（问题、答案、当时的数）")
    @PreAuthorize("@ss.hasPermission('channel:debt:create')")
    public CommonResult<Long> create(@Valid @RequestBody QaLogSaveReqVO request) {
        return success(qaLogService.create(request));
    }
}
