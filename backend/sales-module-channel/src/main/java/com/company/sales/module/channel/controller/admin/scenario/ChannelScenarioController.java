package com.company.sales.module.channel.controller.admin.scenario;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioSimulateReqVO;
import com.company.sales.module.channel.controller.admin.scenario.vo.ScenarioSimulateRespVO;
import com.company.sales.module.channel.service.scenario.ChannelScenarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 情景推演")
@RestController
@RequestMapping("/channel/scenario")
@Validated
public class ChannelScenarioController {

    @Resource
    private ChannelScenarioService scenarioService;

    @PostMapping("/simulate")
    @Operation(summary = "多项目情景推演（只读）：各项目差额 + 渠道欠款接单前后")
    @PreAuthorize("@ss.hasPermission('channel:scenario:query')")
    public CommonResult<ScenarioSimulateRespVO> simulate(@Valid @RequestBody ScenarioSimulateReqVO request) {
        return success(scenarioService.simulate(request));
    }
}
