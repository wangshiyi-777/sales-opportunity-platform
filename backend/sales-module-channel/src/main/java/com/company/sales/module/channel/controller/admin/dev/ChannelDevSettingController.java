package com.company.sales.module.channel.controller.admin.dev;

import com.company.sales.framework.common.pojo.CommonResult;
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
    public CommonResult<Boolean> update(@RequestBody DevSettingDO request) {
        settingService.update(request);
        return success(true);
    }

    @PostMapping("/test-connection")
    @Operation(summary = "测试 Codeup 连接：返回能看到几个仓库；带参数就用页面上刚填的值（不必先保存）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Integer> testConnection(
            @RequestParam(value = "domain", required = false) String domain,
            @RequestParam(value = "organizationId", required = false) String organizationId,
            @RequestParam(value = "token", required = false) String token) {
        if (org.apache.commons.lang3.StringUtils.isNotBlank(organizationId) && org.apache.commons.lang3.StringUtils.isNotBlank(token)) {
            return success(codeupClient.testConnection(domain, organizationId, token));
        }
        return success(codeupClient.testConnection());
    }

}
