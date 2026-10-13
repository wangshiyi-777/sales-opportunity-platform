package com.company.sales.module.channel.dal.mysql.opportunitymember;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.opportunitymember.OpportunityMemberDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.opportunitymember.vo.*;

/**
 * 商机协作成员授权 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface OpportunityMemberMapper extends BaseMapperX<OpportunityMemberDO> {

    default PageResult<OpportunityMemberDO> selectPage(OpportunityMemberPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<OpportunityMemberDO>()
                .eqIfPresent(OpportunityMemberDO::getOpportunityId, reqVO.getOpportunityId())
                .betweenIfPresent(OpportunityMemberDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(OpportunityMemberDO::getId));
    }

}
