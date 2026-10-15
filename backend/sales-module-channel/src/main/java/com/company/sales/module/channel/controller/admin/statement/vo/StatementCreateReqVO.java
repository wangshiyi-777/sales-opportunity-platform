package com.company.sales.module.channel.controller.admin.statement.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Schema(description = "管理后台 - 生成/预览渠道对账单")
@Data
public class StatementCreateReqVO {

    @Schema(description = "对账渠道；0 为未指定渠道；为空表示全部渠道")
    private Long channelPartyId;

    @Schema(description = "对账截至日，默认今天；还款只算截至日之前的")
    private LocalDate asOfDate;

    @Schema(description = "我方名称（抬头）")
    @Size(max = 100)
    private String ourName;

    @Size(max = 100)
    private String requestKey;
}
