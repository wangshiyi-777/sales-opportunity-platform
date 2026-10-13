package com.company.sales.module.channel.dal.dataobject.contractparty;

import lombok.*;
import java.util.*;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.*;
import com.company.sales.framework.tenant.core.db.TenantBaseDO;

/**
 * 合同参与主体 DO
 *
 * @author 渠道经营平台
 */
@TableName("channel_contract_party")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ContractPartyDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 合同编号
     */
    private Long contractId;
    /**
     * 合同参与主体编号
     */
    private Long partyId;
    /**
     * 角色
     *
     */
    private String role;
    /**
     * 签署主体名称快照
     */
    private String nameSnapshot;
    /**
     * 经办联系人
     */
    private Long contactId;


}
