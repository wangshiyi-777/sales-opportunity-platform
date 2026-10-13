package com.company.sales.module.channel.service.receiptallocation;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.*;
import com.company.sales.module.channel.dal.dataobject.receiptallocation.ReceiptAllocationDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 到账与应收计划核销 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ReceiptAllocationService {

    Long allocate(ReceiptAllocationSaveReqVO reqVO);

    void reverse(Long id, String reason);

    /**
     * 获得到账与应收计划核销
     *
     * @param id 编号
     * @return 到账与应收计划核销
     */
    ReceiptAllocationDO getReceiptAllocation(Long id);

    /**
     * 获得到账与应收计划核销分页
     *
     * @param pageReqVO 分页查询
     * @return 到账与应收计划核销分页
     */
    PageResult<ReceiptAllocationDO> getReceiptAllocationPage(ReceiptAllocationPageReqVO pageReqVO);

}
