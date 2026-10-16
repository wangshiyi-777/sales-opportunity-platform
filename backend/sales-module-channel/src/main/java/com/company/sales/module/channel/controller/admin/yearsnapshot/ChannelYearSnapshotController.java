package com.company.sales.module.channel.controller.admin.yearsnapshot;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.yearsnapshot.vo.YearSnapshotRespVO;
import com.company.sales.module.channel.service.yearsnapshot.ChannelYearSnapshotService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 年度结账快照")
@RestController
@RequestMapping("/channel/year-snapshot")
@Validated
public class ChannelYearSnapshotController {

    @Resource
    private ChannelYearSnapshotService yearSnapshotService;

    @PostMapping("/freeze")
    @Operation(summary = "冻结指定年度结账快照（合同、回款、欠款）")
    @PreAuthorize("@ss.hasPermission('channel:year-snapshot:freeze')")
    public CommonResult<YearSnapshotRespVO> freeze(@RequestParam("year") Integer year) {
        return success(yearSnapshotService.freeze(year));
    }

    @GetMapping("/get")
    @Operation(summary = "查询指定年度结账快照")
    @PreAuthorize("@ss.hasPermission('channel:year-snapshot:query')")
    public CommonResult<YearSnapshotRespVO> get(@RequestParam("year") Integer year) {
        return success(yearSnapshotService.get(year));
    }

    @GetMapping("/list")
    @Operation(summary = "年度结账快照列表")
    @PreAuthorize("@ss.hasPermission('channel:year-snapshot:query')")
    public CommonResult<List<YearSnapshotRespVO>> list() {
        return success(yearSnapshotService.list());
    }
}
