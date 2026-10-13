package com.company.sales.module.channel.service.contractadjustment;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.contractadjustment.vo.*;
import com.company.sales.module.channel.dal.dataobject.contractadjustment.ContractAdjustmentDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 合同金额调整确认记录 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ContractAdjustmentService {

    /**
     * 获得合同金额调整确认记录
     *
     * @param id 编号
     * @return 合同金额调整确认记录
     */
    ContractAdjustmentDO getContractAdjustment(Long id);

    /**
     * 获得合同金额调整确认记录分页
     *
     * @param pageReqVO 分页查询
     * @return 合同金额调整确认记录分页
     */
    PageResult<ContractAdjustmentDO> getContractAdjustmentPage(ContractAdjustmentPageReqVO pageReqVO);

}
