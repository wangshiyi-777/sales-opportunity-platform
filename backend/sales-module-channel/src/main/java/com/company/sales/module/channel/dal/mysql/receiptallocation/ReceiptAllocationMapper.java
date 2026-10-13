package com.company.sales.module.channel.dal.mysql.receiptallocation;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.receiptallocation.ReceiptAllocationDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.*;

/**
 * 到账与应收计划核销 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ReceiptAllocationMapper extends BaseMapperX<ReceiptAllocationDO> {

    default ReceiptAllocationDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ReceiptAllocationDO>().eq(ReceiptAllocationDO::getId, id).last("FOR UPDATE"));
    }

    default ReceiptAllocationDO selectByRequestKey(String requestKey) {
        return selectOne(new LambdaQueryWrapperX<ReceiptAllocationDO>().eq(ReceiptAllocationDO::getRequestKey, requestKey).last("FOR UPDATE"));
    }

    default List<ReceiptAllocationDO> selectActiveByReceiptId(Long receiptId) {
        return selectList(new LambdaQueryWrapperX<ReceiptAllocationDO>().eq(ReceiptAllocationDO::getReceiptId, receiptId)
                .eq(ReceiptAllocationDO::getStatus, "active"));
    }

    default List<ReceiptAllocationDO> selectActiveByPlanId(Long planId) {
        return selectList(new LambdaQueryWrapperX<ReceiptAllocationDO>().eq(ReceiptAllocationDO::getReceivablePlanId, planId)
                .eq(ReceiptAllocationDO::getStatus, "active"));
    }

    default PageResult<ReceiptAllocationDO> selectPage(ReceiptAllocationPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ReceiptAllocationDO>()
                .eqIfPresent(ReceiptAllocationDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ReceiptAllocationDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ReceiptAllocationDO::getId));
    }

}
