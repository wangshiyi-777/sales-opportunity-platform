package com.company.sales.module.channel.service.contractparty;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.contractparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractparty.ContractPartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 合同参与主体 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ContractPartyService {

    /**
     * 获得合同参与主体
     *
     * @param id 编号
     * @return 合同参与主体
     */
    ContractPartyDO getContractParty(Long id);

    /**
     * 获得合同参与主体分页
     *
     * @param pageReqVO 分页查询
     * @return 合同参与主体分页
     */
    PageResult<ContractPartyDO> getContractPartyPage(ContractPartyPageReqVO pageReqVO);

}
