package com.company.sales.module.channel.controller.admin.reviewnote;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.reviewnote.vo.ReviewNoteRespVO;
import com.company.sales.module.channel.controller.admin.reviewnote.vo.ReviewNoteSaveReqVO;
import com.company.sales.module.channel.service.reviewnote.ChannelReviewNoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 复盘笔记")
@RestController
@RequestMapping("/channel/review-note")
@Validated
public class ChannelReviewNoteController {

    @Resource
    private ChannelReviewNoteService reviewNoteService;

    @GetMapping("/get")
    @Operation(summary = "读取复盘笔记（当前登录人 + 周期）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<ReviewNoteRespVO> get(@RequestParam("periodType") String periodType,
                                              @RequestParam("periodKey") String periodKey) {
        return success(reviewNoteService.get(periodType, periodKey));
    }

    @PostMapping("/save")
    @Operation(summary = "保存复盘笔记（不存在则新建）")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<Boolean> save(@Valid @RequestBody ReviewNoteSaveReqVO request) {
        reviewNoteService.save(request);
        return success(true);
    }

}
