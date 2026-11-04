package com.company.sales.module.agent.controller.ai.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 远程 API 返回的可用模型信息
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RemoteModelVO {

    /** 模型 ID（即模型 code） */
    private String id;

    /** 建议展示名称 */
    private String displayName;

    /** 模型拥有者 */
    private String ownedBy;

    /** 远程来源平台 */
    private String providerPlatform;

    /** 模型类型：1-对话 2-图像生成 3-视频生成 */
    private Integer modelType;

    /** 可直接应用的模型能力预设代码 */
    private String capabilityPresetCode;

    /** 模型协议 */
    private String modelProtocol;

    /** 是否由系统推断补全元数据 */
    private Boolean inferredMetadata;

    // ========== models.dev 能力目录补充（查不到时保持 null） ==========

    /** 支持的输入模态：text、image、pdf 等 */
    private List<String> inputModalities;

    /** 上下文窗口（token 数） */
    private Integer contextWindow;

    /** 是否支持深度思考 */
    private Boolean supportReasoning;

    /** 可选的思考等级 */
    private List<String> reasoningEfforts;

    /** 能力目录中的展示名称 */
    private String catalogName;
}
