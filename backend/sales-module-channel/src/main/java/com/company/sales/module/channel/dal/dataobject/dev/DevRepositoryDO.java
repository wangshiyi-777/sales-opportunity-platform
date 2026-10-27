package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 代码仓库目录 DO：全量同步进来的仓库，独立于项目存在；匹配后才挂到项目。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_repository")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevRepositoryDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** Codeup 仓库编号 */
    private Long codeupRepositoryId;
    private String name;
    /** 完整路径（代码组/仓库） */
    private String pathWithNamespace;
    private String description;
    private String webUrl;
    private String defaultBranch;
    private Boolean archived;
    private String visibility;
    private LocalDateTime lastActivityAt;
    /** Codeup 上已删除（本地保留） */
    private Boolean remoteDeleted;
    /** unanalyzed / pending / matched / shelved / ignored / internal */
    private String matchStatus;
    private Long projectId;
    /** 冗余商机编号，用于可见范围 */
    private Long opportunityId;
    private String webhookSecret;
    private LocalDateTime lastCommitSyncedAt;
    /** AI 是否已判定过（判定为「都不是」也算） */
    private Boolean aiJudged;
    /** AI 判定的理由（判定为「都不是」时也有） */
    private String aiJudgeReason;
    /** none 未分析 / queued 排队 / running 分析中 / done 已分析 / failed 失败 */
    private String analysisStatus;
    /** 自动分析尝试次数，最多 2 次 */
    private Integer analysisAttempts;
    /** 手动点了分析，队列优先处理 */
    private Boolean manualQueued;
    /** 角色：前端/后端/小程序/管理后台/接口服务/组件库/脚手架 */
    private String role;
    /** 本地副本状态：none/cloning/ready/failed/too_large/evicted/archived */
    private String mirrorStatus;
    /** 本地副本大小（字节） */
    private Long mirrorSize;
    private LocalDateTime mirrorSyncedAt;
    private String mirrorError;

    /** 列表用：AI 一句话（联表查出来，不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String oneLine;
    /** 列表用：已挂项目名（联表查出来，不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String projectName;
    /** 列表用：推荐项目名（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recommendName;
    /** 列表用：推荐是否来自 AI（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Boolean recommendByAi;
    /** 列表用：AI 置信度（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private java.math.BigDecimal recommendConfidence;
    /** 列表用：同组标识与同组数量（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String groupKey;
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Integer groupSize;
    /** 列表用：推荐候选类型 project/opportunity（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recommendType;
    /** 列表用：推荐候选编号（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Long recommendId;
    /** 列表用：推荐候选的客户（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recommendCustomer;
    /** 列表用：推荐的依据标签（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String recommendHits;
    /** 列表用：分析排队位次，1 表示下一个（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Integer analysisQueuePos;
    /** 列表用：最后提交人（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String lastCommitter;
    /** 列表用：打分依据明细里分最高的两条（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private java.util.List<java.util.Map<String, Object>> recommendBreakdownTop;
    /** 列表用：能不能批量确认（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private Boolean autoConfirmable;
    /** 列表用：分析进度「已读/计划读」（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private String analysisProgress;
    /** 列表用：组内角色（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private java.util.List<String> groupRoles;
    /** 列表用：组内已挂成员名 + 项目名（不落库） */
    @com.baomidou.mybatisplus.annotation.TableField(exist = false)
    private java.util.List<String> groupAttached;

}
