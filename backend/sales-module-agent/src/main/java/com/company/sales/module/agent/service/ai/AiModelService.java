package com.company.sales.module.agent.service.ai;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.common.PageResult;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.mapper.ai.AiModelMapper;
import com.company.sales.module.agent.service.ai.model.AiModelMetadataResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import cn.hutool.core.util.StrUtil;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Service("agentAiModelService")
@RequiredArgsConstructor
public class AiModelService {

    private final AiModelMapper aiModelMapper;
    private final ApiConfigService apiConfigService;
    private final ModelPresetService modelPresetService;
    private final AiModelMetadataResolver aiModelMetadataResolver;

    @Transactional
    public Long createAiModel(AiModel aiModel) {
        validateApiConfig(aiModel.getApiConfigId(), true);
        validateUniqueCode(null, aiModel.getApiConfigId(), aiModel.getCode());
        normalizeMetadata(aiModel);
        validateRequestProtocol(aiModel);
        validateCapabilityPreset(aiModel);
        try {
            aiModelMapper.insert(aiModel);
        } catch (DuplicateKeyException e) {
            throwDuplicateCodeException(aiModel.getApiConfigId(), e);
        }
        if (Boolean.TRUE.equals(aiModel.getDefaultModel())) {
            clearOtherDefaults(aiModel.getModelType(), aiModel.getId());
        }
        return aiModel.getId();
    }

    @Transactional
    public void updateAiModel(Long id, String name, String code, String modelProtocol,
                               String capabilityPresetCode, Integer modelType, String icon,
                               String description, Integer sort, Integer status,
                               String config, Boolean defaultModel, Long apiConfigId,
                               Integer maxConcurrency, List<String> multimodalInputTypes,
                               Map<String, List<String>> multimodalInputTransports,
                               Boolean supportReasoning, List<String> reasoningEffortLevels,
                               Integer contextWindow, String structuredOutputLevel,
                               Long comfyuiWorkflowId) {
        AiModel model = aiModelMapper.selectById(id);
        if (model == null) throw new BusinessException(404, "AI模型不存在");
        Long nextApiConfigId = apiConfigId != null ? apiConfigId : model.getApiConfigId();
        String nextCode = code != null ? code : model.getCode();
        validateApiConfig(apiConfigId, false);
        validateUniqueCode(id, nextApiConfigId, nextCode);
        if (name != null) model.setName(name);
        if (code != null) model.setCode(code);
        if (modelProtocol != null) model.setModelProtocol(aiModelMetadataResolver.normalizeProtocol(modelProtocol));
        if (capabilityPresetCode != null) model.setCapabilityPresetCode(normalizeCapabilityPresetCode(capabilityPresetCode));
        if (modelType != null) model.setModelType(modelType);
        if (icon != null) model.setIcon(icon);
        if (description != null) model.setDescription(description);
        if (sort != null) model.setSort(sort);
        if (status != null) model.setStatus(status);
        if (config != null) model.setConfig(config);
        if (maxConcurrency != null) model.setMaxConcurrency(maxConcurrency > 0 ? maxConcurrency : 5);
        if (defaultModel != null) model.setDefaultModel(defaultModel);
        if (multimodalInputTypes != null) model.setMultimodalInputTypes(multimodalInputTypes);
        if (multimodalInputTransports != null) model.setMultimodalInputTransports(multimodalInputTransports);
        if (supportReasoning != null) model.setSupportReasoning(supportReasoning);
        if (reasoningEffortLevels != null) model.setReasoningEffortLevels(reasoningEffortLevels);
        if (contextWindow != null) model.setContextWindow(contextWindow > 0 ? contextWindow : null);
        if (structuredOutputLevel != null) model.setStructuredOutputLevel(structuredOutputLevel);
        if (apiConfigId != null) model.setApiConfigId(apiConfigId);
        if (comfyuiWorkflowId != null) {
            model.setComfyuiWorkflowId(comfyuiWorkflowId > 0 ? comfyuiWorkflowId : null);
        }
        normalizeMetadata(model);
        validateRequestProtocol(model);
        validateCapabilityPreset(model);
        try {
            aiModelMapper.updateById(model);
        } catch (DuplicateKeyException e) {
            throwDuplicateCodeException(nextApiConfigId, e);
        }
        if (Boolean.TRUE.equals(model.getDefaultModel())) {
            clearOtherDefaults(model.getModelType(), model.getId());
        }
    }

    /** 只更新结构化输出能力档位（给「测一下」探测用）。 */
    @Transactional
    public void updateStructuredOutputLevel(Long id, String level) {
        AiModel model = aiModelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(404, "AI模型不存在");
        }
        model.setStructuredOutputLevel(
                com.company.sales.module.agent.enums.ai.StructuredOutputLevel
                        .parse(level).getCode());
        aiModelMapper.updateById(model);
    }

    /** 只更新多模态输入能力（给「探测看图」用）。 */
    @Transactional
    public void updateMultimodalCapabilities(Long id, List<String> types,
                                             Map<String, List<String>> transports,
                                             boolean supportVision) {
        AiModel model = aiModelMapper.selectById(id);
        if (model == null) {
            throw new BusinessException(404, "AI模型不存在");
        }
        model.setMultimodalInputTypes(types == null ? List.of() : types);
        model.setMultimodalInputTransports(transports == null ? Map.of() : transports);
        model.setSupportVision(supportVision);
        aiModelMapper.updateById(model);
    }

    @Transactional
    public void deleteAiModel(Long id) {        aiModelMapper.softDeleteById(id);
    }

    public AiModel getById(Long id) {
        return aiModelMapper.selectById(id);
    }

    public AiModel getByCodeAndApiConfig(String code, Long apiConfigId) {
        if (StrUtil.isBlank(code) || apiConfigId == null) {
            return null;
        }
        return aiModelMapper.selectOne(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getCode, code)
                .eq(AiModel::getApiConfigId, apiConfigId)
                .eq(AiModel::getStatus, 1)
                .last("LIMIT 1"));
    }

    /**
     * 按模型标识取第一条启用的文本对话模型（供「按助手绑定模型标识」使用）。
     *
     * <p>与后台列表排序口径一致（sort 升序、id 升序），只认 {@code model_type = 1} 且启用、未删除的记录。
     * 查不到返回 null，由调用方决定回退到默认模型还是报错。
     */
    public AiModel getEnabledChatByCode(String code) {
        if (StrUtil.isBlank(code)) {
            return null;
        }
        return aiModelMapper.getEnabledChatByCode(code.trim());
    }

    public PageResult<AiModel> getPage(String name, String code, Integer modelType, Integer status,
                                        int pageNo, int pageSize) {
        LambdaQueryWrapper<AiModel> wrapper = new LambdaQueryWrapper<>();
        wrapper.like(name != null, AiModel::getName, name)
                .like(code != null, AiModel::getCode, code)
                .eq(modelType != null, AiModel::getModelType, modelType)
                .eq(status != null, AiModel::getStatus, status)
                .orderByAsc(AiModel::getSort)
                .orderByDesc(AiModel::getId);
        return PageResult.of(aiModelMapper.selectPage(new Page<>(pageNo, pageSize), wrapper));
    }

    public List<AiModel> getEnabledList() {
        return aiModelMapper.selectList(new LambdaQueryWrapper<AiModel>().eq(AiModel::getStatus, 1));
    }

    public List<AiModel> getListByType(Integer modelType) {
        return aiModelMapper.selectList(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getStatus, 1)
                .eq(AiModel::getModelType, modelType));
    }

    public AiModel getDefaultByType(Integer modelType) {
        return aiModelMapper.selectOne(new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getDefaultModel, true)
                .eq(AiModel::getModelType, modelType)
                .eq(AiModel::getStatus, 1)
                .orderByAsc(AiModel::getSort)
                .last("LIMIT 1"));
    }

    private void validateApiConfig(Long apiConfigId, boolean required) {
        if (apiConfigId == null) {
            if (required) {
                throw new BusinessException(400, "请选择 API 配置");
            }
            return;
        }
        if (apiConfigService.getById(apiConfigId) == null) {
            throw new BusinessException(404, "API 配置不存在");
        }
    }

    private void validateUniqueCode(Long currentId, Long apiConfigId, String code) {
        if (StrUtil.isBlank(code)) {
            return;
        }
        LambdaQueryWrapper<AiModel> wrapper = new LambdaQueryWrapper<AiModel>()
                .eq(AiModel::getCode, code);
        if (apiConfigId != null) {
            wrapper.eq(AiModel::getApiConfigId, apiConfigId);
        } else {
            wrapper.isNull(AiModel::getApiConfigId);
        }
        if (currentId != null) {
            wrapper.ne(AiModel::getId, currentId);
        }
        if (aiModelMapper.exists(wrapper)) {
            throw new BusinessException(400,
                    apiConfigId != null ? "同一 API 配置下模型标识已存在" : "未绑定 API 配置的模型标识已存在");
        }
    }

    private void throwDuplicateCodeException(Long apiConfigId, DuplicateKeyException e) {
        throw new BusinessException(400,
                apiConfigId != null ? "同一 API 配置下模型标识已存在" : "未绑定 API 配置的模型标识已存在");
    }

    private void normalizeMetadata(AiModel model) {
        if (model == null) {
            return;
        }
        normalizeReasoningEffortLevels(model);
        model.setModelProtocol(aiModelMetadataResolver.normalizeProtocol(model.getModelProtocol()));
        model.setCapabilityPresetCode(normalizeCapabilityPresetCode(model.getCapabilityPresetCode()));
        AiModelMultimodalCapabilities.normalizeModel(model);
    }

    private void normalizeReasoningEffortLevels(AiModel model) {
        if (!Boolean.TRUE.equals(model.getSupportReasoning())) {
            model.setReasoningEffortLevels(List.of());
            return;
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        if (model.getReasoningEffortLevels() != null) {
            model.getReasoningEffortLevels().stream()
                    .filter(StrUtil::isNotBlank)
                    .map(String::trim)
                    .forEach(normalized::add);
        }
        model.setReasoningEffortLevels(List.copyOf(normalized));
    }

    private String normalizeCapabilityPresetCode(String code) {
        return StrUtil.isBlank(code) ? null : code.trim();
    }

    private void validateCapabilityPreset(AiModel model) {
        if (model == null || StrUtil.isBlank(model.getCapabilityPresetCode())) {
            return;
        }
        var preset = modelPresetService.getPreset(model.getCapabilityPresetCode());
        if (preset == null) {
            throw new BusinessException(400, "模型能力预设不存在: " + model.getCapabilityPresetCode());
        }
        Integer presetModelType = preset.getInt("modelType");
        if (presetModelType != null && !presetModelType.equals(model.getModelType())) {
            throw new BusinessException(400, "模型能力预设与模型类型不匹配");
        }
    }

    private void validateRequestProtocol(AiModel model) {
        if (model == null || model.getModelType() == null || model.getModelType() < 1 || model.getModelType() > 3) {
            return;
        }
        var metadata = aiModelMetadataResolver.resolve(model);
        if (StrUtil.isBlank(metadata.modelProtocol()) || "generic".equals(metadata.modelProtocol())) {
            String capability = switch (model.getModelType()) {
                case 1 -> "文本";
                case 2 -> "图片";
                case 3 -> "视频";
                default -> "当前";
            };
            throw new BusinessException(400, capability
                    + "模型未配置有效请求协议：请在模型中设置覆盖协议，或在 API 配置中设置对应的默认协议");
        }
    }

    private void clearOtherDefaults(Integer modelType, Long excludeId) {
        if (modelType == null || excludeId == null) {
            return;
        }
        aiModelMapper.update(null, new LambdaUpdateWrapper<AiModel>()
                .set(AiModel::getDefaultModel, false)
                .eq(AiModel::getDefaultModel, true)
                .eq(AiModel::getModelType, modelType)
                .ne(AiModel::getId, excludeId));
    }
}
