package com.company.sales.module.channel.controller.admin.contract.vo;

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

@Schema(description = "管理后台 - 上游与本方合同 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ContractRespVO {

    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号")
    private Long opportunityId;

    @Schema(description = "内部合同编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("内部合同编码")
    private String code;

    @Schema(description = "对方合同编号")
    @ExcelProperty("对方合同编号")
    private String externalNo;

    @Schema(description = "合同名称", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同名称")
    private String name;

    @Schema(description = "类型", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "类型", converter = DictConvert.class)
    @DictFormat("channel_contract_kind")
    private String kind;

    @Schema(description = "对应已确认报价版本")
    @ExcelProperty("对应已确认报价版本")
    private Long quoteVersionId;

    @Schema(description = "金额汇总归属渠道，直客为空")
    @ExcelProperty("金额汇总归属渠道，直客为空")
    private Long settlementChannelPartyId;

    @Schema(description = "合同负责人", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同负责人")
    private Long ownerUserId;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_contract_status")
    private String status;

    @Schema(description = "基础合同总额；本方为应收依据，上游仅为参考")
    @ExcelProperty("基础合同总额；本方为应收依据，上游仅为参考")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("币种")
    private String currency;

    @Schema(description = "预期签署截止日期")
    @ExcelProperty("预期签署截止日期")
    private LocalDate signDueDate;

    @Schema(description = "实际签署日期")
    @ExcelProperty("实际签署日期")
    private LocalDate signedDate;

    @Schema(description = "生效日期")
    @ExcelProperty("生效日期")
    private LocalDate effectiveDate;

    @Schema(description = "约定到期日期")
    @ExcelProperty("约定到期日期")
    private LocalDate endDate;

    @Schema(description = "是否按年（年费/续签合同），到期前提醒续签和开票")
    private Boolean annual;

    @Schema(description = "年费金额（按年合同）")
    private java.math.BigDecimal annualAmount;

    @Schema(description = "合同及签署附件编号数组")
    @ExcelProperty("合同及签署附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "合同备注")
    @ExcelProperty("合同备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

    private java.math.BigDecimal defaultTaxRate;
    private String defaultInvoiceType;
    private java.math.BigDecimal warrantyRatio;
    private Integer warrantyMonths;
}
