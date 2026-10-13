package com.company.sales.module.channel.service.opportunityparty;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunityparty.OpportunityPartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 商机参与方与角色 Service 接口
 *
 * @author 渠道经营平台
 */
public interface OpportunityPartyService {

    /**
     * 获得商机参与方与角色
     *
     * @param id 编号
     * @return 商机参与方与角色
     */
    OpportunityPartyDO getOpportunityParty(Long id);

    /**
     * 获得商机参与方与角色分页
     *
     * @param pageReqVO 分页查询
     * @return 商机参与方与角色分页
     */
    PageResult<OpportunityPartyDO> getOpportunityPartyPage(OpportunityPartyPageReqVO pageReqVO);

}
