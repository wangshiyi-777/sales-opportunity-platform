package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

/**
 * 仓库 AI 深度分析 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_repo_analysis")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevRepoAnalysisDO extends TenantBaseDO {

    @TableId
    private Long id;
    private Long repositoryId;
    /** 分析时的默认分支版本；取不到时为空串（唯一键不接受 NULL） */
    private String headSha;
    /** pending/running/completed/failed/skipped */
    private String status;
    private String report;
    /** 分析过程（读了什么、丢了什么） */
    private String traceJson;
    /** quick 速览 / deep 深度分析 */
    private String level;
    /** 侦察结果（纯程序扫出的硬事实） */
    private String scanJson;
    private String oneLine;
    private String projectType;
    private String businessDomain;
    private String customerHints;
    private String techStack;
    private Long modelId;
    private String promptVersion;
    private Integer inputTokens;
    private Integer outputTokens;
    private Long durationMs;
    private Long aiRunId;
    private String error;

    /** 失败原因的中文一句话（P2-A：后端复用 DevErrorHint 直接给出，前端不必再维护一份规则表；不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String errorReason;

}
