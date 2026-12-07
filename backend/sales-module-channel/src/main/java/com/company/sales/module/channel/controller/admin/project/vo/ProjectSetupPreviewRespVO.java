package com.company.sales.module.channel.controller.admin.project.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 立项向导的「预检」：打开抽屉时一次性告诉用户
 *  ① 哪一份方案会被带入、带多少条交付范围；
 *  ② 哪套标准里程碑会预填、几步、各多少天；
 *  ③ 这份合同是不是已经立过项（防重复派单）。
 */
@Schema(description = "管理后台 - 立项派单预检 Response VO")
@Data
public class ProjectSetupPreviewRespVO {

    @Schema(description = "是否已经有交付项目（已立过项）")
    private Boolean hasProject;
    @Schema(description = "已有项目编号")
    private Long projectId;

    @Schema(description = "会被带入的方案版本；没有有效方案时为 null")
    private Solution solution;
    @Schema(description = "已有范围条数；>0 时不会再从方案带入")
    private Integer existingScopeCount;

    @Schema(description = "推荐预填的里程碑模板与步骤")
    private MilestoneTemplate milestone;

    @Data
    public static class Solution {
        private Long versionId;
        private Integer versionNo;
        private String title;
        @Schema(description = "状态：confirmed 已确认，其他为最新草稿/已发送")
        private String status;
        @Schema(description = "功能条数")
        private Integer itemCount;
    }

    @Data
    public static class MilestoneTemplate {
        private Long templateId;
        private String name;
        @Schema(description = "每步：名称 + 相对签约日的累计天数；天数可能为空（模板没写）")
        private List<Step> steps;
    }

    @Data
    public static class Step {
        private String name;
        private Integer days;
        private BigDecimal weight;
    }
}
