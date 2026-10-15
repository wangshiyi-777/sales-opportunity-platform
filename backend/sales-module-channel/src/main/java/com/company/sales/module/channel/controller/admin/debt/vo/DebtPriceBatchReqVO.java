package com.company.sales.module.channel.controller.admin.debt.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO;

@Schema(description = "管理后台 - 批量保存成本价/约定价")
@Data
public class DebtPriceBatchReqVO {

    @NotEmpty(message = "至少一个项目")
    @Size(max = 200, message = "一次最多 200 个项目")
    @Valid
    private List<OpportunityPriceReqVO> items;
}
