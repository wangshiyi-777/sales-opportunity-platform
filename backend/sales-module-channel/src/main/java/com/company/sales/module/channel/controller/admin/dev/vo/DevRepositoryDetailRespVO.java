package com.company.sales.module.channel.controller.admin.dev.vo;

import com.company.sales.module.channel.dal.dataobject.dev.DevRepoAnalysisDO;

import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 代码仓库详情（分析报告 + 匹配推荐）")
@Data
public class DevRepositoryDetailRespVO {

    private DevRepositoryDO repository;

    /** 最近一次分析；没分析过为空 */
    private DevRepoAnalysisDO analysis;

    private List<DevRepoMatchRespVO> suggestions;

    /** 活跃度：本周提交、最后提交人、打开的合并请求、待处理问题、分析是否过时 */
    private java.util.Map<String, Object> activity;

    /** 最近一次推荐的流程数字（候选池 → 打分 → 交给 AI → 选中 → 能否批量确认） */
    private java.util.Map<String, Object> suggestTrace;

}
