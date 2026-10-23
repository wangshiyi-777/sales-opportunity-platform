package com.company.sales.module.channel.controller.admin.importexcel;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.Map;

@Schema(description = "管理后台 - 草稿行更新")
@Data
public class DraftRowUpdateReqVO {

    @NotNull(message = "行编号不能为空")
    private Long rowId;

    @Schema(description = "最终结果（整行）")
    private Map<String, Object> finalJson;

    @Schema(description = "改了哪个字段，用于记 feedback")
    private String field;
    private Object aiValue;
    private Object finalValue;
    private String rawText;

}
