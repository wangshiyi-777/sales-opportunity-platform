package com.company.sales.module.agent.controller.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 全局模型选择器响应：所有启用接入配置下的可用模型，按供应商分组
 */
@Schema(description = "所有供应商的可用模型（分组）")
@Data
public class AvailableModelsRespVO {

    /** 供应商分组列表 */
    private List<AvailableModelGroupVO> groups;
}
