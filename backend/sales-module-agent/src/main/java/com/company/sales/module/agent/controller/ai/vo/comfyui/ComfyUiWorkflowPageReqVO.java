package com.company.sales.module.agent.controller.ai.vo.comfyui;

import com.company.sales.module.agent.common.PageParam;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ComfyUiWorkflowPageReqVO extends PageParam {

    private String name;

    private String code;

    private Long apiConfigId;

    private Integer modelType;

    private Integer status;
}
