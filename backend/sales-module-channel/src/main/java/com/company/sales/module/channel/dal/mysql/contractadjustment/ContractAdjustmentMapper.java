package com.company.sales.module.channel.dal.mysql.contractadjustment;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.contractadjustment.ContractAdjustmentDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.contractadjustment.vo.*;

/**
 * 合同金额调整确认记录 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ContractAdjustmentMapper extends BaseMapperX<ContractAdjustmentDO> {

    default ContractAdjustmentDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ContractAdjustmentDO>().eq(ContractAdjustmentDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<ContractAdjustmentDO> selectPage(ContractAdjustmentPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ContractAdjustmentDO>()
                .eqIfPresent(ContractAdjustmentDO::getContractId, reqVO.getContractId())
                .eqIfPresent(ContractAdjustmentDO::getCode, reqVO.getCode())
                .eqIfPresent(ContractAdjustmentDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ContractAdjustmentDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ContractAdjustmentDO::getId));
    }

}
