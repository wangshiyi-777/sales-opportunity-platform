package com.company.sales.module.agent.controller.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 模型看图能力探测结果")
@Data
public class AiModelVisionProbeRespVO {

    @Schema(description = "是否确认支持看图")
    private Boolean accepted;

    @Schema(description = "说明：成功返回的文本，或失败原因")
    private String detail;

    @Schema(description = "当前（成功时为写回后）的多模态输入类型")
    private List<String> multimodalInputTypes;
}
