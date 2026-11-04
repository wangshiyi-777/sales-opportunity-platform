package com.company.sales.module.agent.controller.admin.ai;

import cn.hutool.json.JSONObject;
import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.agent.common.PageResult;
import com.company.sales.module.agent.controller.ai.vo.*;
import com.company.sales.module.agent.entity.ai.AiModel;
import com.company.sales.module.agent.service.ai.AiModelService;
import com.company.sales.module.agent.service.ai.ModelPresetService;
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

@Tag(name = "管理后台 - AI 模型")
@RestController("channelAgentAiModelController")
@RequestMapping("/channel/ai/model")
@Validated
public class AiModelController {

    @Resource
    private AiModelService aiModelService;
    @Resource
    private ModelPresetService modelPresetService;
    @Resource
    private com.company.sales.module.agent.service.ai.AiModelStructuredOutputProbe structuredOutputProbe;
    @Resource
    private com.company.sales.module.agent.service.ai.AiModelVisionProbe visionProbe;

    @PostMapping("/probe-structured-output")
    @Operation(summary = "探测模型的结构化输出能力（从严到松，结果写回模型）")
    @Parameter(name = "id", description = "模型编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<AiModelStructuredOutputProbeRespVO> probeStructuredOutput(
            @RequestParam("id") Long id) {
        com.company.sales.module.agent.service.ai.AiModelStructuredOutputProbe.ProbeResult result =
                structuredOutputProbe.probeAndSave(id);
        AiModelStructuredOutputProbeRespVO vo = new AiModelStructuredOutputProbeRespVO();
        vo.setLevel(result.level());
        vo.setAccepted(result.accepted());
        vo.setDetail(result.detail());
        return success(vo);
    }

    @PostMapping("/probe-vision")
    @Operation(summary = "探测模型的看图能力（发一张纯色图，结果写回模型）")
    @Parameter(name = "id", description = "模型编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<AiModelVisionProbeRespVO> probeVision(@RequestParam("id") Long id) {
        com.company.sales.module.agent.service.ai.AiModelVisionProbe.VisionProbeResult result =
                visionProbe.probeAndSave(id);
        AiModelVisionProbeRespVO vo = new AiModelVisionProbeRespVO();
        vo.setAccepted(result.accepted());
        vo.setDetail(result.detail());
        vo.setMultimodalInputTypes(result.multimodalInputTypes());
        return success(vo);
    }

    @PostMapping("/create")
    @Operation(summary = "创建 AI 模型")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Long> create(@Valid @RequestBody AiModelCreateReqVO reqVO) {
        AiModel model = AiModel.builder()
                .name(reqVO.getName()).code(reqVO.getCode())
                .modelProtocol(reqVO.getModelProtocol()).capabilityPresetCode(reqVO.getCapabilityPresetCode())
                .modelType(reqVO.getModelType())
                .icon(reqVO.getIcon()).description(reqVO.getDescription())
                .sort(reqVO.getSort() != null ? reqVO.getSort() : 0)
                .config(reqVO.getConfig())
                .maxConcurrency(reqVO.getMaxConcurrency() != null && reqVO.getMaxConcurrency() > 0
                        ? reqVO.getMaxConcurrency() : 5)
                .defaultModel(reqVO.getDefaultModel() != null ? reqVO.getDefaultModel() : false)
                .supportVision(Boolean.TRUE.equals(reqVO.getSupportVision()))
                .multimodalInputTypes(reqVO.getMultimodalInputTypes())
                .multimodalInputTransports(reqVO.getMultimodalInputTransports())
                .supportReasoning(Boolean.TRUE.equals(reqVO.getSupportReasoning()))
                .reasoningEffortLevels(reqVO.getReasoningEffortLevels())
                .contextWindow(reqVO.getContextWindow() != null && reqVO.getContextWindow() > 0
                        ? reqVO.getContextWindow() : null)
                .structuredOutputLevel(reqVO.getStructuredOutputLevel() != null
                        ? reqVO.getStructuredOutputLevel() : "prompt_only")
                .apiConfigId(reqVO.getApiConfigId())
                .comfyuiWorkflowId(reqVO.getComfyuiWorkflowId())
                .build();
        return success(aiModelService.createAiModel(model));
    }

    @PutMapping("/update")
    @Operation(summary = "更新 AI 模型")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Boolean> update(@Valid @RequestBody AiModelUpdateReqVO reqVO) {
        aiModelService.updateAiModel(reqVO.getId(), reqVO.getName(), reqVO.getCode(),
                reqVO.getModelProtocol(), reqVO.getCapabilityPresetCode(), reqVO.getModelType(),
                reqVO.getIcon(), reqVO.getDescription(), reqVO.getSort(), reqVO.getStatus(),
                reqVO.getConfig(), reqVO.getDefaultModel(), reqVO.getApiConfigId(),
                reqVO.getMaxConcurrency(), reqVO.getMultimodalInputTypes(),
                reqVO.getMultimodalInputTransports(), reqVO.getSupportReasoning(),
                reqVO.getReasoningEffortLevels(), reqVO.getContextWindow(),
                reqVO.getStructuredOutputLevel(), reqVO.getComfyuiWorkflowId());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除 AI 模型")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:update')")
    public CommonResult<Boolean> delete(@RequestParam("id") Long id) {
        aiModelService.deleteAiModel(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "获取 AI 模型详情")
    @Parameter(name = "id", description = "模型编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<AiModelRespVO> get(@RequestParam("id") Long id) {
        AiModel model = aiModelService.getById(id);
        return success(model == null ? null : convert(model));
    }

    @GetMapping("/page")
    @Operation(summary = "AI 模型分页列表")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<PageResult<AiModelRespVO>> page(@Valid AiModelPageReqVO reqVO) {
        return success(aiModelService.getPage(reqVO.getName(), reqVO.getCode(), reqVO.getModelType(),
                reqVO.getStatus(), reqVO.getPageNo(), reqVO.getPageSize()).map(AiModelController::convert));
    }

    @GetMapping("/list")
    @Operation(summary = "获取启用的 AI 模型列表")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<List<AiModelRespVO>> list() {
        return success(aiModelService.getEnabledList().stream().map(AiModelController::convert).toList());
    }

    @GetMapping("/list-by-type")
    @Operation(summary = "按类型获取 AI 模型列表")
    @Parameter(name = "type", description = "模型类型：1 文本、2 图片、3 视频", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<List<AiModelRespVO>> listByType(@RequestParam("type") Integer type) {
        return success(aiModelService.getListByType(type).stream().map(AiModelController::convert).toList());
    }

    @GetMapping("/presets")
    @Operation(summary = "获取模型能力预设列表")
    @Parameter(name = "type", description = "模型类型（可选）")
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<List<JSONObject>> presets(@RequestParam(value = "type", required = false) Integer type) {
        return success(type != null ? modelPresetService.getPresetsByType(type) : modelPresetService.getAllPresets());
    }

    @GetMapping("/preset-config")
    @Operation(summary = "获取模型能力预设配置")
    @Parameter(name = "code", description = "能力预设代码", required = true)
    @PreAuthorize("@ss.hasPermission('channel:ai-provider:query')")
    public CommonResult<String> presetConfig(@RequestParam("code") String code) {
        return success(modelPresetService.getPresetConfig(code));
    }

    private static AiModelRespVO convert(AiModel model) {
        AiModelRespVO vo = new AiModelRespVO();
        vo.setId(model.getId());
        vo.setName(model.getName());
        vo.setCode(model.getCode());
        vo.setModelProtocol(model.getModelProtocol());
        vo.setCapabilityPresetCode(model.getCapabilityPresetCode());
        vo.setModelType(model.getModelType());
        vo.setIcon(model.getIcon());
        vo.setDescription(model.getDescription());
        vo.setSort(model.getSort());
        vo.setStatus(model.getStatus());
        vo.setConfig(model.getConfig());
        vo.setMaxConcurrency(model.getMaxConcurrency());
        vo.setDefaultModel(model.getDefaultModel());
        vo.setSupportVision(model.getSupportVision());
        vo.setMultimodalInputTypes(model.getMultimodalInputTypes());
        vo.setMultimodalInputTransports(model.getMultimodalInputTransports());
        vo.setSupportReasoning(model.getSupportReasoning());
        vo.setReasoningEffortLevels(model.getReasoningEffortLevels());
        vo.setContextWindow(model.getContextWindow());
        vo.setStructuredOutputLevel(model.getStructuredOutputLevel());
        vo.setApiConfigId(model.getApiConfigId());
        vo.setComfyuiWorkflowId(model.getComfyuiWorkflowId());
        vo.setCreateTime(model.getCreateTime());
        vo.setUpdateTime(model.getUpdateTime());
        return vo;
    }
}
