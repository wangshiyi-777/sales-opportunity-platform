package com.company.sales.module.channel.controller.admin.debtlimitation;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.debtlimitation.vo.DebtLimitationRespVO;
import com.company.sales.module.channel.service.debtlimitation.ChannelDebtLimitationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 诉讼时效提醒")
@RestController
@RequestMapping("/channel/debt-limitation")
@Validated
public class ChannelDebtLimitationController {

    @Resource
    private ChannelDebtLimitationService limitationService;

    @GetMapping("/summary")
    @Operation(summary = "各渠道诉讼时效参考：起点、到期参考日、剩余月数（少于 6 个月标红）")
    @PreAuthorize("@ss.hasPermission('channel:debt-limitation:query')")
    public CommonResult<List<DebtLimitationRespVO>> summary() {
        return success(limitationService.summary());
    }
}
