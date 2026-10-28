package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 研发设置 DO（每租户一条）：Codeup 连接、AI Review 开关与额度、默认审查要点。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_setting")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevSettingDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** Codeup 服务接入点域名 */
    private String domain;
    /** 云效组织 ID（中心版必填） */
    private String organizationId;
    /** 个人访问令牌（加密存储） */
    private String token;
    private Boolean reviewEnabled;
    private Boolean reviewPushEnabled;
    private Long dailyTokenBudget;
    private String defaultReviewRules;
    /** 本地副本根目录 */
    private String mirrorRoot;
    /** 副本总上限（MB） */
    private Long mirrorQuotaMb;
    /** 深度分析并发数 */
    private Integer deepConcurrency;
    /** 单仓库深度分析 token 上限 */
    private Long deepTokenLimit;
    private LocalDateTime lastFullSyncAt;

}
