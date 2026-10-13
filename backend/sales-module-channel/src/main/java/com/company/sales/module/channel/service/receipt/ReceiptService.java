package com.company.sales.module.channel.service.receipt;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.receipt.vo.*;
import com.company.sales.module.channel.dal.dataobject.receipt.ReceiptDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 实际到账流水 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ReceiptService {

    Long createReceipt(ReceiptSaveReqVO reqVO);

    void updateReceipt(ReceiptSaveReqVO reqVO);

    void confirmReceipt(Long id, Integer lockVersion);

    void voidReceipt(Long id, Integer lockVersion, String reason);

    /**
     * 获得实际到账流水
     *
     * @param id 编号
     * @return 实际到账流水
     */
    ReceiptDO getReceipt(Long id);

    /**
     * 获得实际到账流水分页
     *
     * @param pageReqVO 分页查询
     * @return 实际到账流水分页
     */
    PageResult<ReceiptDO> getReceiptPage(ReceiptPageReqVO pageReqVO);

}
