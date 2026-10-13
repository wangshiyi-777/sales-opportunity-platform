package com.company.sales.module.channel.dal.dataobject.contractrelation;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 上游合同与本方合同对应关系 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_contract_relation")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractRelationDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 上游合同编号
     */
    private Long upstreamContractId;
    /**
     * 本方合同编号
     */
    private Long ownContractId;
    /**
     * 对应关系说明
     */
    private String remark;


}
