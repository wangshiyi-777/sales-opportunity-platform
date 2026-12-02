package com.company.sales.module.channel.dal.dataobject.party;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 参与主体（个人或组织） DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_party")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PartyDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 主体编码
     */
    private String code;
    /**
     * 主体名称
     */
    private String name;
    /**
     * 主体形态
     *
     */
    private String kind;
    /**
     * 统一社会信用代码或登记号
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String registrationNo;
    /**
     * 上级渠道主体（如县分公司的上级是市公司），用于欠款按上级汇总；清空即无上级
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long parentId;
    /**
     * 维护负责人，关联system_users
     */
    private Long ownerUserId;
    /**
     * 状态：0正常、1停用
     *
     */
    private Integer status;
    /**
     * 备注
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;


    private String taxNo;
    private String bankName;
    private String bankAccount;
    private String billingAddressPhone;
}
