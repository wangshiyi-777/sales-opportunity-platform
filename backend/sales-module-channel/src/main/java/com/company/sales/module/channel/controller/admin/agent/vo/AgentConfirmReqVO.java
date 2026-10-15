package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - 业务助手确认写操作（可带修改后的字段）")
@Data
public class AgentConfirmReqVO {

    @NotBlank
    private String runId;

    @NotBlank
    private String replyId;

    @NotEmpty
    @Valid
    private List<Decision> decisions;

    @Data
    public static class Decision {
        @NotBlank
        private String toolCallId;

        @NotNull
        private Boolean approved;

        @Schema(description = "用户在卡片上修改过的字段，只接受卡片中可编辑的字段")
        private Map<String, Object> fields;
    }
}
