package com.company.sales.module.channel.dal.mysql.contractparty;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.contractparty.ContractPartyDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.contractparty.vo.*;

/**
 * 合同参与主体 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ContractPartyMapper extends BaseMapperX<ContractPartyDO> {

    default PageResult<ContractPartyDO> selectPage(ContractPartyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ContractPartyDO>()
                .eqIfPresent(ContractPartyDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ContractPartyDO::getPartyId, reqVO.getPartyId())
                .eqIfPresent(ContractPartyDO::getRole, reqVO.getRole())
                .betweenIfPresent(ContractPartyDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ContractPartyDO::getId));
    }

}
