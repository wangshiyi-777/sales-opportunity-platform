package com.company.sales.module.channel.dal.mysql.receivableplan;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.*;

/**
 * 本方合同应收计划 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ReceivablePlanMapper extends BaseMapperX<ReceivablePlanDO> {

    default ReceivablePlanDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ReceivablePlanDO>().eq(ReceivablePlanDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<ReceivablePlanDO> selectPage(ReceivablePlanPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ReceivablePlanDO>()
                .eqIfPresent(ReceivablePlanDO::getContractId, reqVO.getContractId())
                .likeIfPresent(ReceivablePlanDO::getName, reqVO.getName())
                .eqIfPresent(ReceivablePlanDO::getStatus, reqVO.getStatus())
                .eqIfPresent(ReceivablePlanDO::getOwnerUserId, reqVO.getOwnerUserId())
                .betweenIfPresent(ReceivablePlanDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ReceivablePlanDO::getId));
    }

}
