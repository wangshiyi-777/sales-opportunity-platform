package com.company.sales.module.channel.controller.admin.costcalibration;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.costcalibration.vo.CostCalibrationRespVO;
import com.company.sales.module.channel.service.costcalibration.ChannelCostCalibrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 成本价校准")
@RestController
@RequestMapping("/channel/cost-calibration")
@Validated
public class ChannelCostCalibrationController {

    @Resource
    private ChannelCostCalibrationService costCalibrationService;

    @GetMapping
    @Operation(summary = "报价成本价与实际成本对比，统计偏差")
    @PreAuthorize("@ss.hasPermission('channel:debt:query')")
    public CommonResult<CostCalibrationRespVO> calibrate(@RequestParam("channelPartyId") Long channelPartyId) {
        return success(costCalibrationService.calibrate(channelPartyId));
    }
}
