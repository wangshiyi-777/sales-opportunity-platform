package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 研发运行记录 DO：同步 / 分析 / 推荐 / 审查 / 挂项目 各一次运行一条。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_run_log")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevRunLogDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** catalog_sync/commit_sync/analysis/suggest/review/attach */
    private String type;
    /** manual/job/auto */
    private String triggerType;
    /** 操作人；定时任务为 0 */
    private Long operator;
    /** 批次记录编号 */
    private Long parentId;
    private Long repositoryId;
    private Long changeRequestId;
    /** running/success/partial/failed/skipped/deferred */
    private String status;
    private Integer progressDone;
    private Integer progressTotal;
    private String summary;
    private String detailJson;
    private String error;
    private String aiRunIds;
    private Integer inputTokens;
    private Integer outputTokens;
    private LocalDateTime startedTime;
    private LocalDateTime endedTime;
    private Long durationMs;

    /** operation 人工操作 / task 系统任务 */
    private String category;
    /** 动作编码，见研发日志动作表 */
    private String action;
    /** 对象列表：[{type,id,name}] */
    private String targetsJson;
    /** 内容键值：[{label,value}] */
    private String contentJson;
    /** 变化明细：[{target,field,before,after}] */
    private String changesJson;
    /** 怎么办（中文） */
    private String errorHint;
    /** 由哪条记录触发 */
    private Long triggerRunId;

    /** 列表用：仓库名（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String repositoryName;
    /** 列表用：操作人昵称（不落库）；F-34「谁」列显示姓名而不是编号 */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String operatorName;
    /** 列表用：子记录条数（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Long childCount;

}
