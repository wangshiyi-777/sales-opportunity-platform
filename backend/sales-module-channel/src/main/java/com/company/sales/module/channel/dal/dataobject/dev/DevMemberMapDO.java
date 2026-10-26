package com.company.sales.module.channel.dal.dataobject.dev;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;
import lombok.*;

/**
 * Codeup 成员映射 DO：提交人邮箱 → 系统用户。
 *
 * @author 渠道经营平台
 */
@TableName("channel_dev_member_map")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DevMemberMapDO extends TenantBaseDO {

    @TableId
    private Long id;
    private String authorEmail;
    private Long userId;

}
