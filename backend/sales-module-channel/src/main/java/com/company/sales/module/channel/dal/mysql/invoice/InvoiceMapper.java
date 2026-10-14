package com.company.sales.module.channel.dal.mysql.invoice;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoicePageReqVO;
import com.company.sales.module.channel.dal.dataobject.invoice.InvoiceDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 开票记录 Mapper
 */
@Mapper
public interface InvoiceMapper extends BaseMapperX<InvoiceDO> {

    default InvoiceDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<InvoiceDO>().eq(InvoiceDO::getId, id).last("FOR UPDATE"));
    }

    default InvoiceDO selectByRequestKey(String requestKey) {
        return selectOne(new LambdaQueryWrapperX<InvoiceDO>().eq(InvoiceDO::getRequestKey, requestKey).last("FOR UPDATE"));
    }

    default PageResult<InvoiceDO> selectPage(InvoicePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<InvoiceDO>()
                .eqIfPresent(InvoiceDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(InvoiceDO::getContractId, reqVO.getContractId())
                .eqIfPresent(InvoiceDO::getReceivablePlanId, reqVO.getReceivablePlanId())
                .eqIfPresent(InvoiceDO::getStatus, reqVO.getStatus())
                .likeIfPresent(InvoiceDO::getInvoiceNo, reqVO.getInvoiceNo())
                .betweenIfPresent(InvoiceDO::getIssuedDate, reqVO.getIssuedDate())
                .orderByDesc(InvoiceDO::getId));
    }
}
