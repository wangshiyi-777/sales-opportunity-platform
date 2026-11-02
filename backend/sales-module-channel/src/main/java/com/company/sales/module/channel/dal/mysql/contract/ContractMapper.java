package com.company.sales.module.channel.dal.mysql.contract;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.contract.vo.*;

/**
 * 上游与本方合同 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ContractMapper extends BaseMapperX<ContractDO> {

    default ContractDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ContractDO>().eq(ContractDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<ContractDO> selectPage(ContractPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ContractDO>()
                .eqIfPresent(ContractDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(ContractDO::getCode, reqVO.getCode())
                .likeIfPresent(ContractDO::getName, reqVO.getName())
                .eqIfPresent(ContractDO::getKind, reqVO.getKind())
                .eqIfPresent(ContractDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(ContractDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ContractDO::getCreateTime, reqVO.getCreateTime())
                .betweenIfPresent(ContractDO::getSignedDate, reqVO.getSignedTime())
                .orderByDesc(ContractDO::getId));
    }

}
