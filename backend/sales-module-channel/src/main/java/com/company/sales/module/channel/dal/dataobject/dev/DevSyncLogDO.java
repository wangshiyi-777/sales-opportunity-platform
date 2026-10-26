package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 研发同步日志 DO。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_sync_log")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevSyncLogDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** catalog / repository */
    private String scope;
    private Long repositoryId;
    /** manual / poll / webhook */
    private String triggerType;
    /** running / success / failed */
    private String status;
    private Integer fetched;
    private String error;
    private LocalDateTime startedTime;
    private LocalDateTime endedTime;

}
