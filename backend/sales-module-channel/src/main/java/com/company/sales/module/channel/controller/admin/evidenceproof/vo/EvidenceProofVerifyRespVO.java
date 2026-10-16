package com.company.sales.module.channel.controller.admin.evidenceproof.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 价格凭证存证校验")
@Data
public class EvidenceProofVerifyRespVO {

    private Long evidenceId;

    @Schema(description = "是否存在存证记录")
    private Boolean stamped;

    @Schema(description = "当前凭证内容哈希")
    private String contentHash;

    @Schema(description = "存证哈希")
    private String proofHash;

    @Schema(description = "重算后的存证哈希")
    private String recomputedHash;

    @Schema(description = "是否一致")
    private Boolean matched;

    private LocalDateTime stampedTime;
}
