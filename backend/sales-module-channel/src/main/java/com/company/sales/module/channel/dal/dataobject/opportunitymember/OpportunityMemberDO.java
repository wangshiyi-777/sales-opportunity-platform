package com.company.sales.module.channel.dal.dataobject.opportunitymember;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 商机协作成员授权 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_opportunity_member")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpportunityMemberDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 商机编号
     */
    private Long opportunityId;
    /**
     * 协作用户编号
     */
    private Long userId;
    /**
     * 访问级别：read只读、write编辑
     *
     */
    private String accessLevel;
    /**
     * 授权人
     */
    private Long grantedBy;
    /**
     * 授权时间
     */
    private LocalDateTime grantedTime;


}
