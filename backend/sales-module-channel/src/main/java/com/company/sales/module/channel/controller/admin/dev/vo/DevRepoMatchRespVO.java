package com.company.sales.module.channel.controller.admin.dev.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "管理后台 - 仓库匹配推荐（带候选详情，前端不用再拿编号去查）")
@Data
public class DevRepoMatchRespVO {

    private Long id;
    private Long repositoryId;
    /** project / opportunity */
    private String candidateType;
    private Long candidateId;

    @Schema(description = "候选名称")
    private String candidateName;
    @Schema(description = "最终客户")
    private String customer;
    @Schema(description = "渠道")
    private String channel;
    @Schema(description = "阶段或项目状态")
    private String stage;
    @Schema(description = "合同额")
    private BigDecimal amount;
    @Schema(description = "签约日")
    private LocalDate signedDate;
    @Schema(description = "这个候选已挂的仓库，如「已挂 1 个：xxx-web」")
    private String attachedRepos;
    @Schema(description = "依据标签：名称相近 / 拼音缩写一致 / 客户名出现在代码里 / 渠道名出现 / 同组仓库已挂")
    private java.util.List<String> hits;
    @Schema(description = "打分依据明细：哪段文字对上的")
    private java.util.List<java.util.Map<String, Object>> breakdown;
    @Schema(description = "能不能批量确认")
    private Boolean autoConfirmable;
    @Schema(description = "能不能批量确认的原因")
    private String autoConfirmReason;
    @Schema(description = "AI 看法：picked/rejected")
    private String aiVerdict;

    private BigDecimal ruleScore;
    private BigDecimal aiConfidence;
    private String reason;
    @Schema(description = "AI 是否选中的那条")
    private Boolean aiPicked;
    @Schema(description = "是否已确认")
    private Boolean confirmed;

}
