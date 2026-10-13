package com.company.sales.module.channel.controller.admin.quoteitem.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;

@Schema(description = "管理后台 - 分层报价明细快照 Response VO")
@Data
@ExcelIgnoreUnannotated
public class QuoteItemRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "报价版本编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("报价版本编号")
    private Long quoteVersionId;

    @Schema(description = "对应功能明细，费用项可为空")
    @ExcelProperty("对应功能明细，费用项可为空")
    private Long solutionItemId;

    @Schema(description = "报价内明细序号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("报价内明细序号")
    private Integer itemNo;

    @Schema(description = "功能或费用名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("功能或费用名称快照")
    private String name;

    @Schema(description = "报价范围快照")
    @ExcelProperty("报价范围快照")
    private String description;

    @Schema(description = "本项我方成本估算")
    @ExcelProperty("本项我方成本估算")
    private BigDecimal ourCostAmount;

    @Schema(description = "本项给渠道结算报价")
    @ExcelProperty("本项给渠道结算报价")
    private BigDecimal channelSettlementAmount;

    @Schema(description = "本项渠道对外报价，未知为空")
    @ExcelProperty("本项渠道对外报价，未知为空")
    private BigDecimal channelExternalAmount;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
