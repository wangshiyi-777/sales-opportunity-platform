package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

/**
 * AI Review 任务与报告 DO（任务和报告合一，报告就是任务的结果）。
 *
 * @author 渠道经营平台
 */
@TableName("channel_ai_review_task")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiReviewTaskDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    /** 合并请求编号（本地 channel_dev_change_request.id）；默认分支直接推送为 0 */
    private Long changeRequestId;
    private String headSha;
    private String baseSha;
    /** pending/running/completed/failed/skipped */
    private String status;
    private Integer attempts;
    private String error;
    private String summary;
    private Integer blockerCount;
    private Integer majorCount;
    private Integer minorCount;
    private Long modelId;
    private String promptVersion;
    private Long aiRunId;
    private Integer inputTokens;
    private Integer outputTokens;
    private Long durationMs;
    private Integer diffFiles;
    private Integer diffLines;
    private Integer redacted;

}
