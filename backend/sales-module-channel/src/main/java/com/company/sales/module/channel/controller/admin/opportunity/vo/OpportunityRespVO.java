package com.company.sales.module.channel.controller.admin.opportunity.vo;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 渠道商机 Response VO")
@Data
@ExcelIgnoreUnannotated
public class OpportunityRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "商机编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编码")
    private String code;

    @Schema(description = "商机名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机名称")
    private String name;

    @Schema(description = "商机负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机负责人")
    private Long ownerUserId;

    @Schema(description = "负责部门，用于部门数据权限", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("负责部门，用于部门数据权限")
    private Long ownerDeptId;

    @Schema(description = "阶段", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "阶段", converter = DictConvert.class)
    @DictFormat("channel_opportunity_stage")
    private String stage;

    @Schema(description = "来源编码，后续配置字典")
    @ExcelProperty("来源编码，后续配置字典")
    private String source;

    @Schema(description = "主渠道主体，用于商机数量唯一归属")
    @ExcelProperty("主渠道主体，用于商机数量唯一归属")
    private Long primaryChannelPartyId;

    @Schema(description = "客户预算，未知为空")
    @ExcelProperty("客户预算，未知为空")
    private BigDecimal customerBudget;

    @Schema(description = "中标金额，未知为空，不代替客户合同额")
    @ExcelProperty("中标金额，未知为空，不代替客户合同额")
    private BigDecimal awardedAmount;

    private BigDecimal expectedContractAmount;

    @Schema(description = "成本价（我们报的开发成本）")
    @ExcelProperty("成本价")
    private BigDecimal costPrice;

    @Schema(description = "约定价（电信约定给我们的价格）")
    @ExcelProperty("约定价")
    private BigDecimal agreedPrice;
    /**
     * 四期（W-7）：当前账号与这条商机的有效关系 COMMERCIAL / FINANCE / DELIVERY_ONLY。
     * 前端据此隐藏「谈 / 签 / 收」页签——非商务关系的人看这些只会看到脱敏后的空值。
     */
    private String relation;
    /** 四期：能否编辑本单商务资料 */
    private Boolean canEditCommercial;
    /** R7-09：本单商务类写操作行级许可位（与写守卫一致，供列表按钮按行点亮/隐藏） */
    private Boolean canWriteCommercial;
    /** P1#4：纯财务行级「可做财务写操作」许可位（只有已签/已终止合同或 pending 指令时为 true） */
    private Boolean canWriteFinance;

    @Schema(description = "结算方式：bidding 招投标、cloud 云公司、selection 甄选（经季总）")
    private String settlementMethod;

    @Schema(description = "回款通道主体编号（如季总）")
    private Long collectionPartyId;

    @Schema(description = "不计入电信欠款")
    private Boolean debtExempt;

    @Schema(description = "不计欠款原因")
    private String debtExemptReason;

    @Schema(description = "留存利润（原表填写的值）")
    private BigDecimal retainedProfit;

    @Schema(description = "币种，首期人民币", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("币种，首期人民币")
    private String currency;

    @Schema(description = "最后跟进时间，由跟进记录同步")
    @ExcelProperty("最后跟进时间，由跟进记录同步")
    private LocalDateTime lastFollowUpTime;

    @Schema(description = "下次跟进时间")
    @ExcelProperty("下次跟进时间")
    private LocalDateTime nextFollowUpTime;

    @Schema(description = "下一步动作")
    @ExcelProperty("下一步动作")
    private String nextAction;

    @Schema(description = "预计签约日期")
    @ExcelProperty("预计签约日期")
    private LocalDate expectedSignDate;

    @Schema(description = "欠款产生日：本方合同签订日，无合同取赢单日")
    @ExcelProperty("欠款产生日")
    private LocalDate debtSinceDate;

    @Schema(description = "赢单或丢单时间")
    @ExcelProperty("赢单或丢单时间")
    private LocalDateTime closedTime;

    @Schema(description = "赢单或丢单说明")
    @ExcelProperty("赢单或丢单说明")
    private String closeReason;

    @Schema(description = "拿单作战卡：赢单把握度")
    private Integer winProbability;

    @Schema(description = "拿单作战卡：卡点标签 JSON 数组")
    private String blockerTags;

    @Schema(description = "拿单作战卡：关键决策人")
    private String decisionMaker;

    @Schema(description = "拿单作战卡：竞争对手")
    private String competitorInfo;

    @Schema(description = "丢单主因分类")
    private String lostReasonCode;

    @Schema(description = "备注")
    @ExcelProperty("备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
