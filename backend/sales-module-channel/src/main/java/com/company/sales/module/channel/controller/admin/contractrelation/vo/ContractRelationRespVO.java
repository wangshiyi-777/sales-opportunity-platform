package com.company.sales.module.channel.controller.admin.contractrelation.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;

@Schema(description = "管理后台 - 上游合同与本方合同对应关系 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ContractRelationRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "上游合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("上游合同编号")
    private Long upstreamContractId;

    @Schema(description = "本方合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("本方合同编号")
    private Long ownContractId;

    @Schema(description = "对应关系说明")
    @ExcelProperty("对应关系说明")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
