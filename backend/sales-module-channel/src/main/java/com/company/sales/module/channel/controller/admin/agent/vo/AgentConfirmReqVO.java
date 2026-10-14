package com.company.sales.module.channel.controller.admin.agent.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 确认或取消助手生成的待确认操作")
@Data
public class AgentConfirmReqVO {

    @Schema(description = "待确认操作编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "操作编号不能为空")
    private Long actionId;

    @Schema(description = "true 确认执行，false 取消", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "请选择确认或取消")
    private Boolean accept;

    @Schema(description = "用户在卡片上修改后的字段值（只接受该操作定义过的字段）")
    private Map<String, Object> fields;
}
