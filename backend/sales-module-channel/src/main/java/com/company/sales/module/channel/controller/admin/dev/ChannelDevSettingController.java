package com.company.sales.module.channel.controller.admin.dev;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.channel.controller.admin.dev.vo.DevSettingSaveReqVO;
import com.company.sales.module.channel.controller.admin.dev.vo.DevSettingTestReqVO;
import jakarta.validation.Valid;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import com.company.sales.module.channel.service.dev.ChannelDevSettingService;
import com.company.sales.module.channel.service.dev.CodeupClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 研发设置")
@RestController
@RequestMapping("/channel/dev-setting")
@Validated
public class ChannelDevSettingController {

    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private CodeupClient codeupClient;

    @GetMapping("/get")
    @Operation(summary = "获得研发设置（令牌只返回打码值）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:query')")
    public CommonResult<DevSettingDO> get() {
        return success(settingService.view());
    }

    @PutMapping("/update")
    @Operation(summary = "更新研发设置（提交打码值视为不修改，清空表示删除令牌）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody DevSettingSaveReqVO request) {
        DevSettingDO setting = DevSettingDO.builder()
                .domain(request.getDomain())
                .organizationId(request.getOrganizationId())
                .token(request.getToken())
                .reviewEnabled(request.getReviewEnabled())
                .reviewPushEnabled(request.getReviewPushEnabled())
                .dailyTokenBudget(request.getDailyTokenBudget())
                .defaultReviewRules(request.getDefaultReviewRules())
                .mirrorRoot(request.getMirrorRoot())
                .mirrorQuotaMb(request.getMirrorQuotaMb())
                .deepConcurrency(request.getDeepConcurrency())
                .deepTokenLimit(request.getDeepTokenLimit())
                .build();
        settingService.update(setting);
        return success(true);
    }

    @PostMapping("/test-connection")
    @Operation(summary = "测试 Codeup 连接：参数放请求体，不必先保存；令牌是打码值时用已保存的")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Integer> testConnection(@RequestBody(required = false) DevSettingTestReqVO request) {
        return success(settingService.testConnection(request));
    }

    @GetMapping("/labor-config")
    @Operation(summary = "Codeup 折算全局参数：活跃天折算系数与内部人力单价（只影响之后的新立项）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:query')")
    public CommonResult<java.util.Map<String, Object>> laborConfig() {
        return success(settingService.laborConfig());
    }

    @PutMapping("/labor-config")
    @Operation(summary = "修改 Codeup 折算全局参数（不传的那项保持不变；只影响之后的新立项，历史项目走立项快照）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Boolean> updateLaborConfig(
            @RequestParam(value = "activeDayFactor", required = false) java.math.BigDecimal activeDayFactor,
            @RequestParam(value = "manDayCost", required = false) java.math.BigDecimal manDayCost) {
        settingService.updateLaborConfig(activeDayFactor, manDayCost);
        return success(true);
    }

}
