package com.company.sales.module.channel.controller.admin.partyhierarchy.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Schema(description = "管理后台 - 渠道上级汇总树节点 Response VO")
@Data
public class PartyHierarchyNodeRespVO {

    @Schema(description = "渠道主体编号")
    private Long id;
    @Schema(description = "渠道主体名称")
    private String name;
    @Schema(description = "上级渠道主体编号")
    private Long parentId;
    @Schema(description = "状态：0正常、1停用")
    private Integer status;
    @Schema(description = "下级渠道")
    private List<PartyHierarchyNodeRespVO> children = new ArrayList<>();
}
