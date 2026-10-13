package com.company.sales.module.channel.dal.mysql.quoteversion;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.*;

/**
 * 分层报价版本 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface QuoteVersionMapper extends BaseMapperX<QuoteVersionDO> {

    default QuoteVersionDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<QuoteVersionDO>().eq(QuoteVersionDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<QuoteVersionDO> selectPage(QuoteVersionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<QuoteVersionDO>()
                .eqIfPresent(QuoteVersionDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(QuoteVersionDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(QuoteVersionDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(QuoteVersionDO::getId));
    }

}
