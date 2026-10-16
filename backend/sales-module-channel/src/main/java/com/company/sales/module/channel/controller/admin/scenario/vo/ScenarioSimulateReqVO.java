package com.company.sales.module.channel.controller.admin.scenario.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 情景推演 Request VO")
@Data
public class ScenarioSimulateReqVO {

    @Schema(description = "参与推演的项目列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "至少填写一个项目")
    @Valid
    private List<ScenarioProjectReqVO> projects;
}
