package com.company.sales.module.channel.service.opportunitymember;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.opportunitymember.vo.*;
import com.company.sales.module.channel.dal.dataobject.opportunitymember.OpportunityMemberDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 商机协作成员授权 Service 接口
 *
 * @author 渠道经营平台
 */
public interface OpportunityMemberService {

    /**
     * 获得商机协作成员授权
     *
     * @param id 编号
     * @return 商机协作成员授权
     */
    OpportunityMemberDO getOpportunityMember(Long id);

    /**
     * 获得商机协作成员授权分页
     *
     * @param pageReqVO 分页查询
     * @return 商机协作成员授权分页
     */
    PageResult<OpportunityMemberDO> getOpportunityMemberPage(OpportunityMemberPageReqVO pageReqVO);

}
