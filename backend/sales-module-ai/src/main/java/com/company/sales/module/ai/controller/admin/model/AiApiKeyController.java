package com.company.sales.module.ai.controller.admin.model;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.ai.controller.admin.model.vo.apikey.AiApiKeyPageReqVO;
import com.company.sales.module.ai.controller.admin.model.vo.apikey.AiApiKeyRespVO;
import com.company.sales.module.ai.controller.admin.model.vo.apikey.AiApiKeySaveReqVO;
import com.company.sales.module.ai.controller.admin.model.vo.model.AiModelRespVO;
import com.company.sales.module.ai.dal.dataobject.model.AiApiKeyDO;
import com.company.sales.module.ai.service.model.AiApiKeyService;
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
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - AI API 密钥")
@RestController
@RequestMapping("/ai/api-key")
@Validated
public class AiApiKeyController {

    @Resource
    private AiApiKeyService apiKeyService;

    @PostMapping("/create")
    @Operation(summary = "创建 API 密钥")
    @PreAuthorize("@ss.hasPermission('ai:api-key:create')")
    public CommonResult<Long> createApiKey(@Valid @RequestBody AiApiKeySaveReqVO createReqVO) {
        return success(apiKeyService.createApiKey(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 API 密钥")
    @PreAuthorize("@ss.hasPermission('ai:api-key:update')")
    public CommonResult<Boolean> updateApiKey(@Valid @RequestBody AiApiKeySaveReqVO updateReqVO) {
        // 提交空值或打码值视为不修改密钥（updateById 忽略 null）
        updateReqVO.setApiKey(unchanged(updateReqVO.getApiKey()));
        apiKeyService.updateApiKey(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 API 密钥")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:api-key:delete')")
    public CommonResult<Boolean> deleteApiKey(@RequestParam("id") Long id) {
        apiKeyService.deleteApiKey(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获得 API 密钥")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:api-key:query')")
    public CommonResult<AiApiKeyRespVO> getApiKey(@RequestParam("id") Long id) {
        AiApiKeyDO apiKey = apiKeyService.getApiKey(id);
        return success(convert(apiKey));
    }

    @GetMapping("/page")
    @Operation(summary = "获得 API 密钥分页")
    @PreAuthorize("@ss.hasPermission('ai:api-key:query')")
    public CommonResult<PageResult<AiApiKeyRespVO>> getApiKeyPage(@Valid AiApiKeyPageReqVO pageReqVO) {
        PageResult<AiApiKeyDO> pageResult = apiKeyService.getApiKeyPage(pageReqVO);
        PageResult<AiApiKeyRespVO> result = BeanUtils.toBean(pageResult, AiApiKeyRespVO.class);
        result.getList().forEach(this::maskResp);
        return success(result);
    }

    @GetMapping("/simple-list")
    @Operation(summary = "获得 API 密钥分页列表")
    public CommonResult<List<AiModelRespVO>> getApiKeySimpleList() {
        List<AiApiKeyDO> list = apiKeyService.getApiKeyList();
        return success(convertList(list, key -> new AiModelRespVO().setId(key.getId()).setName(key.getName())));
    }

    private static final String MASK = "****";

    private AiApiKeyRespVO convert(AiApiKeyDO apiKey) {
        AiApiKeyRespVO vo = BeanUtils.toBean(apiKey, AiApiKeyRespVO.class);
        maskResp(vo);
        return vo;
    }

    /** 密钥不回传明文：列表/详情只给打码后的值；编辑时原样提交打码值视为不修改 */
    private AiApiKeyRespVO maskResp(AiApiKeyRespVO vo) {
        vo.setApiKey(mask(vo.getApiKey()));
        return vo;
    }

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

    /** 留空或提交的仍是打码值 → 返回 null，服务层保留原值 */
    static String unchanged(String submitted) {
        return submitted == null || submitted.isBlank() || submitted.contains(MASK) ? null : submitted;
    }

}