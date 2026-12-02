package com.company.sales.module.channel.controller.admin.change.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 项目需求变更单 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ChangeRespVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "项目编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("项目编号")
    private Long projectId;

    @Schema(description = "变更单编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("变更单编码")
    private String code;

    @Schema(description = "变更标题", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("变更标题")
    private String title;

    @Schema(description = "提出人对应联系人")
    @ExcelProperty("提出人对应联系人")
    private Long requestedContactId;

    @Schema(description = "提出时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("提出时间")
    private LocalDateTime requestedTime;

    @Schema(description = "评估负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("评估负责人")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_change_status")
    private String status;

    @Schema(description = "变更需求说明", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("变更需求说明")
    private String description;

    @Schema(description = "范围、交期与依赖影响")
    @ExcelProperty("范围、交期与依赖影响")
    private String impactSummary;

    @Schema(description = "工期增减天数，未知为空")
    @ExcelProperty("工期增减天数，未知为空")
    private Integer scheduleDeltaDays;

    @Schema(description = "我方成本增减评估")
    @ExcelProperty("我方成本增减评估")
    private BigDecimal ourCostDelta;

    @Schema(description = "我方结算报价增减评估")
    @ExcelProperty("我方结算报价增减评估")
    private BigDecimal settlementQuoteDelta;

    @Schema(description = "渠道对外报价增减，未知为空")
    @ExcelProperty("渠道对外报价增减，未知为空")
    private BigDecimal externalQuoteDelta;

    @Schema(description = "评估人")
    @ExcelProperty("评估人")
    private Long assessedBy;

    @Schema(description = "评估完成时间")
    @ExcelProperty("评估完成时间")
    private LocalDateTime assessedTime;

    @Schema(description = "录入外部确认的内部用户")
    @ExcelProperty("录入外部确认的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    @ExcelProperty("外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "客户确认依据")
    @ExcelProperty("客户确认依据")
    private String confirmationEvidence;

    @Schema(description = "变更及确认附件编号数组")
    @ExcelProperty("变更及确认附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    private BigDecimal estimatedManDays;
    private String settleMode;
    private BigDecimal settledAmount;
    private Long adjustmentId;
    private Boolean scheduleShifted;
    private Boolean priceApplied;
}
