package com.company.sales.module.channel.controller.admin.receipt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 实际到账流水 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ReceiptRespVO {

    @Schema(description = "并发版本")
    private Integer lockVersion;

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "商机编号，首期一笔到账只核销同一商机款项", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("商机编号，首期一笔到账只核销同一商机款项")
    private Long opportunityId;

    @Schema(description = "到账记录编码", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("到账记录编码")
    private String code;

    @Schema(description = "录入或导入幂等键", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("录入或导入幂等键")
    private String requestKey;

    @Schema(description = "实际付款主体", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("实际付款主体")
    private Long payerPartyId;

    @Schema(description = "实际到账金额", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("实际到账金额")
    private BigDecimal amount;

    @Schema(description = "币种", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("币种")
    private String currency;

    @Schema(description = "实际到账时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("实际到账时间")
    private LocalDateTime receivedTime;

    @Schema(description = "银行交易参考号")
    @ExcelProperty("银行交易参考号")
    private String bankReference;

    @Schema(description = "状态", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat("channel_receipt_status")
    private String status;

    @Schema(description = "到账核验用户")
    @ExcelProperty("到账核验用户")
    private Long confirmedBy;

    @Schema(description = "到账核验时间")
    @ExcelProperty("到账核验时间")
    private LocalDateTime confirmedTime;

    @Schema(description = "到账凭证附件编号数组")
    @ExcelProperty("到账凭证附件编号数组")
    private String attachmentFileIds;

    @Schema(description = "到账备注")
    @ExcelProperty("到账备注")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
