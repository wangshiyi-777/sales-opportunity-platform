package com.company.sales.module.channel.dal.dataobject.inbox;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

import java.time.LocalDateTime;

/**
 * 个人随手记入站令牌：一人一条，供手机快捷指令带 {@code Authorization: Bearer cit_xxx} 直接投递。
 *
 * <p>明文绝不落库，只存 {@code SHA-256(明文)} hex 与「前 8 位...后 4 位」脱敏提示。
 */
@TableName("channel_inbox_token")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InboxTokenDO extends TenantBaseDO {

    @TableId
    private Long id;
    /** 持有人 */
    private Long userId;
    /** SHA-256(明文) hex，明文不落库 */
    private String tokenHash;
    /** 前 8 位...后 4 位 */
    private String tokenHint;
    /** 是否启用 */
    private Boolean enabled;
    /** 最近一次使用时间 */
    private LocalDateTime lastUsedTime;
    /** 累计使用次数 */
    private Integer useCount;
    /** 并发版本，更新时条件比较并递增 */
    private Integer lockVersion;
}
