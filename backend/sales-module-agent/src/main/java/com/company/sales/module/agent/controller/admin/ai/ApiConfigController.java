package com.company.sales.module.agent.controller.admin.ai;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.agent.common.PageResult;
import com.company.sales.module.agent.controller.ai.vo.ApiConfigPageReqVO;
import com.company.sales.module.agent.controller.ai.vo.ApiConfigRespVO;
import com.company.sales.module.agent.controller.ai.vo.ApiConfigSaveReqVO;
import com.company.sales.module.agent.controller.ai.vo.AvailableModelsRespVO;
import com.company.sales.module.agent.controller.ai.vo.RemoteModelVO;
import com.company.sales.module.agent.entity.ai.ApiConfig;
import com.company.sales.module.agent.service.ai.ApiConfigService;
import com.company.sales.module.agent.service.ai.AvailableModelService;
import com.company.sales.module.agent.service.ai.provider.AiProviderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - AI 供应商（API 配置）")
@RestController("channelAgentApiConfigController")
@RequestMapping("/channel/ai/api-config")
@Validated
public class ApiConfigController {

    @Resource
    private ApiConfigService apiConfigService;
    @Resource
    private AiProviderService aiProviderService;
    @Resource
    private AvailableModelService availableModelService;

    @PostMapping("/create")
    @Operation(summary = "创建 API 配置")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Long> create(@Valid @RequestBody ApiConfigSaveReqVO reqVO) {
        ApiConfig config = ApiConfig.builder()
                .name(reqVO.getName()).platform(reqVO.getPlatform())
                .textProtocol(reqVO.getTextProtocol())
                .imageProtocol(reqVO.getImageProtocol())
                .videoProtocol(reqVO.getVideoProtocol())
                .apiUrl(reqVO.getApiUrl())
                .autoAppendV1Path(reqVO.getAutoAppendV1Path() != null ? reqVO.getAutoAppendV1Path() : true)
                .proxyType(reqVO.getProxyType()).proxyHost(reqVO.getProxyHost()).proxyPort(reqVO.getProxyPort())
                .proxyUsername(reqVO.getProxyUsername()).proxyPassword(reqVO.getProxyPassword())
                .apiKey(reqVO.getApiKey()).appId(reqVO.getAppId()).appSecret(reqVO.getAppSecret())
                .modelId(reqVO.getModelId()).status(reqVO.getStatus() != null ? reqVO.getStatus() : 1)
                .remark(reqVO.getRemark())
                .build();
        Long id = apiConfigService.createApiConfig(config);
        availableModelService.invalidate(id);
        return success(id);
    }
    @PutMapping("/update")
    @Operation(summary = "更新 API 配置")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody ApiConfigSaveReqVO reqVO) {
        apiConfigService.updateApiConfig(reqVO.getId(), reqVO.getName(), reqVO.getPlatform(),
                reqVO.getTextProtocol(), reqVO.getImageProtocol(), reqVO.getVideoProtocol(),
                reqVO.getApiUrl(), reqVO.getAutoAppendV1Path(), reqVO.getProxyType(),
                reqVO.getProxyHost(), reqVO.getProxyPort(), reqVO.getProxyUsername(),
                unchanged(reqVO.getProxyPassword()), unchanged(reqVO.getApiKey()), reqVO.getAppId(), unchanged(reqVO.getAppSecret()),
                reqVO.getModelId(), reqVO.getStatus(), reqVO.getRemark());
        availableModelService.invalidate(reqVO.getId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 API 配置")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        apiConfigService.deleteApiConfig(id);
        availableModelService.invalidate(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获取 API 配置详情")
    @Parameter(name = "id", description = "配置编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<ApiConfigRespVO> get(@RequestParam("id") Long id) {
        ApiConfig config = apiConfigService.getById(id);
        return success(config == null ? null : convert(config));
    }

    @GetMapping("/page")
    @Operation(summary = "API 配置分页列表")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<PageResult<ApiConfigRespVO>> page(@Valid ApiConfigPageReqVO reqVO) {
        return success(apiConfigService.getPage(reqVO.getName(), reqVO.getPlatform(), reqVO.getStatus(),
                reqVO.getPageNo(), reqVO.getPageSize()).map(ApiConfigController::convert));
    }

    @GetMapping("/list")
    @Operation(summary = "获取启用的 API 配置列表")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<List<ApiConfigRespVO>> list() {
        return success(apiConfigService.getEnabledList().stream().map(ApiConfigController::convert).toList());
    }

    @GetMapping("/remote-models")
    @Operation(summary = "拉取该接入配置下的远端可用模型")
    @Parameter(name = "id", description = "配置编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<List<RemoteModelVO>> remoteModels(@RequestParam("id") Long id) {
        return success(aiProviderService.listRemoteModels(id));
    }

    @GetMapping("/available-models")
    @Operation(summary = "一次性获取所有启用接入配置下的可用模型（按供应商分组，带缓存）")
    @Parameter(name = "refresh", description = "是否强制刷新缓存，默认 false")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<AvailableModelsRespVO> availableModels(
            @RequestParam(value = "refresh", required = false, defaultValue = "false") boolean refresh) {
        return success(availableModelService.listAvailableModels(refresh));
    }

    private static ApiConfigRespVO convert(ApiConfig config) {
        ApiConfigRespVO vo = new ApiConfigRespVO();
        vo.setId(config.getId());
        vo.setName(config.getName());
        vo.setPlatform(config.getPlatform());
        vo.setTextProtocol(config.getTextProtocol());
        vo.setImageProtocol(config.getImageProtocol());
        vo.setVideoProtocol(config.getVideoProtocol());
        vo.setApiUrl(config.getApiUrl());
        vo.setAutoAppendV1Path(config.getAutoAppendV1Path());
        vo.setProxyType(config.getProxyType());
        vo.setProxyHost(config.getProxyHost());
        vo.setProxyPort(config.getProxyPort());
        vo.setProxyUsername(config.getProxyUsername());
        // 密钥不回传明文：列表、详情只给打码后的值；编辑时原样提交打码值视为不修改
        vo.setApiKey(mask(config.getApiKey()));
        vo.setAppId(config.getAppId());
        vo.setAppSecret(mask(config.getAppSecret()));
        vo.setModelId(config.getModelId());
        vo.setStatus(config.getStatus());
        vo.setRemark(config.getRemark());
        vo.setCreateTime(config.getCreateTime());
        vo.setUpdateTime(config.getUpdateTime());
        return vo;
    }

    private static final String MASK = "****";

    /** sk-abcdef123456 → sk-a****3456；过短的整段打码 */
    static String mask(String secret) {
        if (secret == null || secret.isEmpty()) {
            return secret;
        }
        if (secret.length() <= 8) {
            return MASK;
        }
        return secret.substring(0, 4) + MASK + secret.substring(secret.length() - 4);
    }

    /** 编辑时留空或提交的仍是打码值 → 返回 null，服务层保留原值 */
    static String unchanged(String submitted) {
        return submitted == null || submitted.isBlank() || submitted.contains(MASK) ? null : submitted;
    }
}
