package com.company.sales.module.channel.service.receivableplan;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.*;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 本方合同应收计划 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ReceivablePlanService {

    Long createReceivablePlan(ReceivablePlanSaveReqVO reqVO);

    /**
     * 按分期模板一次生成本方合同的多期应收计划（同一事务）。
     *
     * @return 生成的应收计划数
     */
    int applyTemplate(ReceivablePlanTemplateReqVO reqVO);

    void updateReceivablePlan(ReceivablePlanSaveReqVO reqVO);

    void cancelReceivablePlan(Long id, Integer lockVersion, String reason);

    /**
     * 获得本方合同应收计划
     *
     * @param id 编号
     * @return 本方合同应收计划
     */
    ReceivablePlanDO getReceivablePlan(Long id);

    /**
     * 获得本方合同应收计划分页
     *
     * @param pageReqVO 分页查询
     * @return 本方合同应收计划分页
     */
    PageResult<ReceivablePlanDO> getReceivablePlanPage(ReceivablePlanPageReqVO pageReqVO);

}
