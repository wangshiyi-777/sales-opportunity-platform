package com.company.sales.module.channel.controller.admin.evidenceproof.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 价格凭证存证")
@Data
public class EvidenceProofRespVO {

    private Long id;

    private Long evidenceId;

    @Schema(description = "凭证内容哈希快照")
    private String contentHash;

    @Schema(description = "存证哈希 = SHA-256(content_hash + evidence_id + stamped_time)")
    private String proofHash;

    private LocalDateTime stampedTime;

    private String remark;

    private String creator;
}
