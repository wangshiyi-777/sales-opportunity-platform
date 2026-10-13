package com.company.sales.module.channel.controller.admin.quoteversion.vo;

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

@Schema(description = "管理后台 - 分层报价版本 Response VO")
@Data
@ExcelIgnoreUnannotated
public class QuoteVersionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "对应方案及功能清单版本", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("对应方案及功能清单版本")
    private Long solutionVersionId;

    @Schema(description = "面向的渠道主体，直客可为空")
    @ExcelProperty("面向的渠道主体，直客可为空")
    private Long channelPartyId;

    @Schema(description = "商机内报价版本号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机内报价版本号")
    private Integer versionNo;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_quote_version_status")
    private String status;

    @Schema(description = "我方成本估算，由业务代码汇总")
    @ExcelProperty("我方成本估算，由业务代码汇总")
    private BigDecimal ourCostAmount;

    @Schema(description = "给渠道的结算报价，直客为本方报价")
    @ExcelProperty("给渠道的结算报价，直客为本方报价")
    private BigDecimal channelSettlementAmount;

    @Schema(description = "渠道对外报价，如不可获知则为空")
    @ExcelProperty("渠道对外报价，如不可获知则为空")
    private BigDecimal channelExternalAmount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("币种")
    private String currency;

    @Schema(description = "报价有效期")
    @ExcelProperty("报价有效期")
    private LocalDate validUntil;

    @Schema(description = "报价发出时间")
    @ExcelProperty("报价发出时间")
    private LocalDateTime sentTime;

    @Schema(description = "反馈截止时间")
    @ExcelProperty("反馈截止时间")
    private LocalDateTime feedbackDueTime;

    @Schema(description = "录入确认的内部用户")
    @ExcelProperty("录入确认的内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    @ExcelProperty("外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "确认依据")
    @ExcelProperty("确认依据")
    private String confirmationEvidence;

    @Schema(description = "报价及确认附件编号数组")
    @ExcelProperty("报价及确认附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "报价口径与税费说明")
    @ExcelProperty("报价口径与税费说明")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
