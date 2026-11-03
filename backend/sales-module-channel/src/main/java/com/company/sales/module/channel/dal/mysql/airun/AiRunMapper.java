package com.company.sales.module.channel.dal.mysql.airun;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.airun.vo.*;

/**
 * AI业务运行与人工采纳 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AiRunMapper extends BaseMapperX<AiRunDO> {

    default PageResult<AiRunDO> selectPage(AiRunPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiRunDO>()
                .eqIfPresent(AiRunDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(AiRunDO::getStatus, reqVO.getStatus())
                .eqIfPresent(AiRunDO::getAgentCode, reqVO.getAgentCode())
                .betweenIfPresent(AiRunDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AiRunDO::getId));
    }

}
