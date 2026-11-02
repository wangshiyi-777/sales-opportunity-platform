package com.company.sales.module.channel.dal.mysql.receipt;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.receipt.ReceiptDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.receipt.vo.*;

/**
 * 实际到账流水 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ReceiptMapper extends BaseMapperX<ReceiptDO> {

    default ReceiptDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ReceiptDO>().eq(ReceiptDO::getId, id).last("FOR UPDATE"));
    }

    default ReceiptDO selectByRequestKey(String requestKey) {
        return selectOne(new LambdaQueryWrapperX<ReceiptDO>().eq(ReceiptDO::getRequestKey, requestKey).last("FOR UPDATE"));
    }

    default PageResult<ReceiptDO> selectPage(ReceiptPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ReceiptDO>()
                .eqIfPresent(ReceiptDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(ReceiptDO::getCode, reqVO.getCode())
                .eqIfPresent(ReceiptDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ReceiptDO::getCreateTime, reqVO.getCreateTime())
                .betweenIfPresent(ReceiptDO::getReceivedTime, reqVO.getReceivedTime())
                .orderByDesc(ReceiptDO::getId));
    }

}
