package com.company.sales.module.channel.service.opportunity;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.opportunity.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 渠道商机 Service 接口
 *
 * @author 渠道经营平台
 */
public interface OpportunityService {

    Long createOpportunity(@Valid OpportunitySaveReqVO createReqVO);

    void updateOpportunity(@Valid OpportunitySaveReqVO updateReqVO);

    void deleteOpportunity(Long id, boolean cascade);

    void changeStage(com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request);

    /**
     * 修改成本价、约定价（任意阶段都可改，用于计算电信欠款）
     */
    void updatePrices(com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO request);

    /**
     * 修改结算方式与回款通道（任意阶段可改，写时间线）
     */
    void updateSettlement(com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO request);

    /**
     * 获得渠道商机
     *
     * @param id 编号
     * @return 渠道商机
     */
    OpportunityDO getOpportunity(Long id);

    /**
     * 获得渠道商机分页
     *
     * @param pageReqVO 分页查询
     * @return 渠道商机分页
     */
    PageResult<OpportunityDO> getOpportunityPage(OpportunityPageReqVO pageReqVO);

}
