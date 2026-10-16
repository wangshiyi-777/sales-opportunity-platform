package com.company.sales.module.channel.controller.admin.negotiation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 谈判陪练策略提示 Response VO")
@Data
public class NegotiationReplyRespVO {

    @Schema(description = "识别到的策略主题")
    private String strategy;
    @Schema(description = "策略提示")
    private String hint;
    @Schema(description = "具体建议")
    private List<String> tips;
}
