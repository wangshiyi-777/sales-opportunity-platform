package com.company.sales.module.channel.controller.admin.dev.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 手动挂仓库 / 解除")
@Data
public class DevAttachReqVO {

    @Schema(description = "仓库编号，可多个（同组一起挂）")
    private List<Long> repositoryIds;

    @Schema(description = "项目编号；candidateType=opportunity 时传商机编号")
    private Long candidateId;

    @Schema(description = "project 项目 / opportunity 商机（确认后自动转项目）")
    private String candidateType;

}
