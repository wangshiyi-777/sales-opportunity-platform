package com.company.sales.module.channel.dal.mysql.quoteitem;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.quoteitem.QuoteItemDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.quoteitem.vo.*;

/**
 * 分层报价明细快照 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface QuoteItemMapper extends BaseMapperX<QuoteItemDO> {

    default PageResult<QuoteItemDO> selectPage(QuoteItemPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<QuoteItemDO>()
                .eqIfPresent(QuoteItemDO::getQuoteVersionId, reqVO.getQuoteVersionId())
                .likeIfPresent(QuoteItemDO::getName, reqVO.getName())
                .betweenIfPresent(QuoteItemDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(QuoteItemDO::getId));
    }

}
