package com.company.sales.module.agent.controller.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * 全局模型选择器：单个接入配置（供应商）下的可用模型分组
 */
@Schema(description = "可用模型分组（按供应商）")
@Data
public class AvailableModelGroupVO {

    /** 接入配置编号 */
    private Long configId;

    /** 接入配置名称（供应商名） */
    private String configName;

    /** 平台标识 */
    private String platform;

    /** API 地址 */
    private String apiUrl;

    /** 该供应商是否拉取成功 */
    private Boolean ok;

    /** 拉取失败时的错误信息（截断的人话），成功时为 null */
    private String error;

    /** 可用模型列表 */
    private List<RemoteModelVO> models;
}
