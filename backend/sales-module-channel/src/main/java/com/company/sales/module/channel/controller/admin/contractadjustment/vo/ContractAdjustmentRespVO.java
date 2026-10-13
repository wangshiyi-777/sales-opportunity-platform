package com.company.sales.module.channel.controller.admin.contractadjustment.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 合同金额调整确认记录 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ContractAdjustmentRespVO {

    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同编号")
    private Long contractId;

    @Schema(description = "来源项目变更编号")
    @ExcelProperty("来源项目变更编号")
    private Long changeId;

    @Schema(description = "调整单编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("调整单编码")
    private String code;

    @Schema(description = "合同增减额，允许负数", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同增减额，允许负数")
    private BigDecimal amountDelta;

    @Schema(description = "调整原因", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("调整原因")
    private String reason;

    @Schema(description = "状态：draft、confirmed、void", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态：draft、confirmed、void", converter = DictConvert.class)
    @DictFormat("channel_contract_adjustment_status")
    private String status;

    @Schema(description = "确认内部用户")
    @ExcelProperty("确认内部用户")
    private Long confirmedBy;

    @Schema(description = "外部确认联系人")
    @ExcelProperty("外部确认联系人")
    private Long confirmedContactId;

    @Schema(description = "确认时间")
    @ExcelProperty("确认时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "补充协议或其他确认依据")
    @ExcelProperty("补充协议或其他确认依据")
    private String confirmationEvidence;

    @Schema(description = "调整依据附件编号数组")
    @ExcelProperty("调整依据附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
