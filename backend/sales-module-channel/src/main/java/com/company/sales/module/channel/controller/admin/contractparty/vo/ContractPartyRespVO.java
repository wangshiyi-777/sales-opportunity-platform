package com.company.sales.module.channel.controller.admin.contractparty.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import java.time.LocalDateTime;
import cn.idev.excel.annotation.*;
import com.company.sales.framework.excel.core.annotations.DictFormat;
import com.company.sales.framework.excel.core.convert.DictConvert;

@Schema(description = "管理后台 - 合同参与主体 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ContractPartyRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("编号")
    private Long id;

    @Schema(description = "合同编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同编号")
    private Long contractId;

    @Schema(description = "合同参与主体编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("合同参与主体编号")
    private Long partyId;

    @Schema(description = "角色", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty(value = "角色", converter = DictConvert.class)
    @DictFormat("channel_contract_party_role")
    private String role;

    @Schema(description = "签署主体名称快照", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("签署主体名称快照")
    private String nameSnapshot;

    @Schema(description = "经办联系人")
    @ExcelProperty("经办联系人")
    private Long contactId;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
