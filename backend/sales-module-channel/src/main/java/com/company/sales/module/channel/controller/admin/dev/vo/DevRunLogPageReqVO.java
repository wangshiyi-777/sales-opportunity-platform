package com.company.sales.module.channel.controller.admin.dev.vo;

import com.company.sales.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 研发运行记录分页")
@Data
@EqualsAndHashCode(callSuper = true)
public class DevRunLogPageReqVO extends PageParam {

    @Schema(description = "类型：catalog_sync/commit_sync/analysis/suggest/review/attach")
    private String type;

    @Schema(description = "状态：running/success/partial/failed/skipped/deferred")
    private String status;

    @Schema(description = "触发方式：manual/job/auto")
    private String triggerType;

    @Schema(description = "仓库编号")
    private Long repositoryId;

    @Schema(description = "类别：operation 人工操作 / task 系统任务")
    private String category;

    @Schema(description = "动作编码")
    private String action;

    @Schema(description = "动作编码（多个，AI 调用筛选用）")
    private java.util.List<String> actionIn;

    @Schema(description = "商机编号（商机研发页签的「最近动作」）")
    private Long opportunityId;

    @Schema(description = "操作人编号（谁）")
    private Long operator;

    @Schema(description = "对象关键词（搜仓库 / 项目 / 合并请求名）")
    private String targetKeyword;

    @Schema(description = "只看批次和单独运行（没有父记录的）")
    private Boolean parentOnly;

    @Schema(description = "排除例行任务：成功的定时同步（拉取代码 / 同步仓库目录 / 同步提交），默认 false 不过滤")
    private Boolean excludeRoutine;

    @Schema(description = "开始时间")
    private java.time.LocalDateTime startTime;

    @Schema(description = "结束时间")
    private java.time.LocalDateTime endTime;

}
