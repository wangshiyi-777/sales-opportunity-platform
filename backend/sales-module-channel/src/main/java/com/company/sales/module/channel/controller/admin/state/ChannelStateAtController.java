package com.company.sales.module.channel.controller.admin.state;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.state.vo.StateAtRespVO;
import com.company.sales.module.channel.service.state.ChannelStateAtService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 按日期回看")
@RestController
@RequestMapping("/channel/state-at")
@Validated
public class ChannelStateAtController {

    @Resource
    private ChannelStateAtService stateAtService;

    @GetMapping
    @Operation(summary = "按日期重建：各阶段商机数量与合同额")
    @PreAuthorize("@ss.hasPermission('channel:state-at:query')")
    public CommonResult<StateAtRespVO> stateAt(
            @RequestParam(value = "date", required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date) {
        return success(stateAtService.stateAt(date));
    }
}
