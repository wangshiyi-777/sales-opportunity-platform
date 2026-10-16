package com.company.sales.module.channel.controller.admin.readonly;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.readonly.vo.ReadonlySummaryRespVO;
import com.company.sales.module.channel.service.readonly.ChannelReadonlyViewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 老板只读视图")
@RestController
@RequestMapping("/channel/readonly-view")
@Validated
public class ChannelReadonlyViewController {

    @Resource
    private ChannelReadonlyViewService readonlyViewService;

    @GetMapping("/summary")
    @Operation(summary = "老板只读视图：四个数与电信欠我们")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<ReadonlySummaryRespVO> summary() {
        return success(readonlyViewService.summary());
    }
}
