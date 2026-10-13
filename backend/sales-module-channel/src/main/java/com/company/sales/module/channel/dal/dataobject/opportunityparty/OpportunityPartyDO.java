package com.company.sales.module.channel.dal.dataobject.opportunityparty;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 商机参与方与角色 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_opportunity_party")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpportunityPartyDO extends TenantBaseDO {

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
     * 参与主体编号
     */
    private Long partyId;
    /**
     * 角色
     *
     */
    private String role;
    /**
     * 关联该主体的联系人
     */
    private Long contactId;
    /**
     * 合作关系说明
     */
    private String remark;


}
