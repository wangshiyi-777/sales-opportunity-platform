package com.company.sales.module.agent.controller.ai.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 模型结构化输出能力探测结果")
@Data
public class AiModelStructuredOutputProbeRespVO {

    @Schema(description = "探测出的档位：json_schema / json_object / prompt_only")
    private String level;

    @Schema(description = "这一档位是否可用（prompt_only 恒为可用）")
    private Boolean accepted;

    @Schema(description = "说明：可用原因，或为什么降级")
    private String detail;
}
