package com.company.sales.module.channel.dal.dataobject.partycontact;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 主体联系人 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_party_contact")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PartyContactDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 所属主体编号
     */
    private Long partyId;
    /**
     * 联系人姓名
     */
    private String name;
    /**
     * 职务
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String position;
    /**
     * 电话
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String phone;
    /**
     * 邮箱
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String email;
    /**
     * 是否主要联系人
     *
     */
    private Boolean isPrimary;
    /**
     * 备注
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;


}
