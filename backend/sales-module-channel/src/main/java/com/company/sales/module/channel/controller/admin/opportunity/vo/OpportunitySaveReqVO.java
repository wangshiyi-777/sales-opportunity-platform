package com.company.sales.module.channel.controller.admin.opportunity.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;

@Schema(description = "管理后台 - 渠道商机新增/修改 Request VO")
@Data
public class OpportunitySaveReqVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long id;

    @Schema(description = "更新时使用的并发版本")
    private Integer lockVersion;

    @Schema(description = "商机编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "商机编码不能为空")
    @Size(max = 64, message = "商机编码长度超限")
    private String code;

    @Schema(description = "商机名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "商机名称不能为空")
    @Size(max = 200, message = "商机名称长度超限")
    private String name;

    @Schema(description = "商机负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "商机负责人不能为空")
    @Positive(message = "关联编号必须大于零")
    private Long ownerUserId;

    @Schema(description = "负责部门，用于部门数据权限", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long ownerDeptId;

    @Schema(description = "阶段", requiredMode = Schema.RequiredMode.REQUIRED)
    @Size(max = 32, message = "阶段长度超限")
    private String stage;

    @Schema(description = "来源编码，后续配置字典")
    @Size(max = 64, message = "来源编码，后续配置字典长度超限")
    private String source;

    @Schema(description = "主渠道主体，用于商机数量唯一归属")
    private Long primaryChannelPartyId;

    @Schema(description = "客户预算，未知为空")
    private BigDecimal customerBudget;

    @Schema(description = "中标金额，未知为空，不代替客户合同额")
    private BigDecimal awardedAmount;

    @Schema(description = "成本价（我们报的开发成本），未知为空")
    private BigDecimal costPrice;

    @Schema(description = "约定价（电信约定给我们的价格），未知为空")
    private BigDecimal agreedPrice;

    @Schema(description = "预计合同价（接单影响预估用）")
    private BigDecimal expectedContractAmount;

    @Schema(description = "结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总）")
    private String settlementMethod;

    @Schema(description = "回款通道主体编号（如季总），为空表示直接回款")
    private Long collectionPartyId;

    @Schema(description = "币种，首期人民币", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "币种，首期人民币不能为空")
    @Size(max = 3, message = "币种，首期人民币长度超限")
    private String currency;

    @Schema(description = "最后跟进时间，由跟进记录同步")
    private LocalDateTime lastFollowUpTime;

    @Schema(description = "下次跟进时间")
    private LocalDateTime nextFollowUpTime;

    @Schema(description = "下一步动作")
    @Size(max = 1000, message = "下一步动作长度超限")
    private String nextAction;

    @Schema(description = "预计签约日期")
    private LocalDate expectedSignDate;

    @Schema(description = "欠款产生日（补录用）：本方合同签订日，无合同取赢单日")
    private LocalDate debtSinceDate;

    @Schema(description = "赢单或丢单时间")
    private LocalDateTime closedTime;

    @Schema(description = "赢单或丢单说明")
    @Size(max = 1000, message = "赢单或丢单说明长度超限")
    private String closeReason;

    @Schema(description = "备注")
    @Size(max = 65535, message = "备注长度超限")
    private String remark;

}
