package com.company.sales.module.channel.controller.admin.party.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 主体 Excel 别名")
@Data
public class PartyAliasRespVO {

    private Long id;
    private String alias;
    private String canonicalName;

}
