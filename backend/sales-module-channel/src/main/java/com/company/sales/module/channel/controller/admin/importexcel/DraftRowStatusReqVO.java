package com.company.sales.module.channel.controller.admin.importexcel;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 草稿行状态更新")
@Data
public class DraftRowStatusReqVO {

    @NotEmpty(message = "行编号不能为空")
    private List<Long> rowIds;

    @Schema(description = "accepted 接受、skipped 跳过、pending 恢复")
    @NotEmpty(message = "状态不能为空")
    private String status;

}
