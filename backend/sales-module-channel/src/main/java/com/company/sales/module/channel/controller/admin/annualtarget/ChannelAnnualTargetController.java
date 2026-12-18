package com.company.sales.module.channel.controller.admin.annualtarget;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetProgressRespVO;
import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetRespVO;
import com.company.sales.module.channel.controller.admin.annualtarget.vo.AnnualTargetSaveReqVO;
import com.company.sales.module.channel.service.annualtarget.ChannelAnnualTargetService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 年度目标")
@RestController
@RequestMapping("/channel/annual-target")
@Validated
public class ChannelAnnualTargetController {

    @Resource
    private ChannelAnnualTargetService targetService;

    @GetMapping("/progress")
    @Operation(summary = "年度目标进度：目标 vs 实际（签约、回款、追欠）与完成率")
    @PreAuthorize("@ss.hasPermission('channel:annual-target:query')")
    public CommonResult<List<AnnualTargetProgressRespVO>> progress(@RequestParam(value = "year", required = false) Integer year) {
        return success(targetService.progress(year));
    }

    @GetMapping("/list")
    @Operation(summary = "年度目标列表")
    @PreAuthorize("@ss.hasPermission('channel:annual-target:query')")
    public CommonResult<List<AnnualTargetRespVO>> list(@RequestParam(value = "year", required = false) Integer year) {
        return success(targetService.list(year));
    }

    @PostMapping("/create")
    @Operation(summary = "新增年度目标")
    @PreAuthorize("@ss.hasPermission('channel:annual-target:create')")
    public CommonResult<Long> create(@Valid @RequestBody AnnualTargetSaveReqVO request) {
        return success(targetService.create(request));
    }

    @PutMapping("/update")
    @Operation(summary = "修改年度目标")
    @PreAuthorize("@ss.hasPermission('channel:annual-target:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody AnnualTargetSaveReqVO request) {
        targetService.update(request);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除年度目标")
    @PreAuthorize("@ss.hasPermission('channel:annual-target:delete')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        targetService.delete(id);
        return success(true);
    }
}
