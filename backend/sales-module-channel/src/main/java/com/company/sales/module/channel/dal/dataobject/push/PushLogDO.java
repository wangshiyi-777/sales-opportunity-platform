package com.company.sales.module.channel.dal.dataobject.push;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

/**
 * 渠道主动推送流水：{@code (tenant_id, dedup_key)} 唯一，用于当日防重推。
 *
 * <p>dedup_key 形如 {@code digest:{endpointId}:{yyyyMMdd}}。
 */
@TableName("channel_push_log")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PushLogDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** 推送端点编号 */
    private Long endpointId;
    /** 接收人 */
    private Long userId;
    /** 当日去重键：digest:{endpointId}:{yyyyMMdd} */
    private String dedupKey;
    /** 状态：sending、sent、failed */
    private String status;
    /** 已尝试次数，达到 3 次不再重试 */
    private Integer attempts;
    /** 本条摘要包含的待办条数 */
    private Integer itemCount;
    /** 失败原因摘要 */
    private String errorSummary;
}
