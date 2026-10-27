package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 仓库合并请求 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_change_request")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevChangeRequestDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    private Long crId;
    private String title;
    private String sourceBranch;
    private String targetBranch;
    /** opened / merged / closed */
    private String state;
    private String authorName;
    private String authorEmail;
    private String headSha;
    private String baseSha;
    private String url;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime mergedAt;

    /** 列表用：最新审查任务状态 pending/running/completed/failed/skipped（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String reviewStatus;
    /** 列表用：问题总数 / 严重数（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Integer issueCount;
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Integer blockerCount;
    /** 列表用：最新审查任务的编号（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Long reviewTaskId;

}
