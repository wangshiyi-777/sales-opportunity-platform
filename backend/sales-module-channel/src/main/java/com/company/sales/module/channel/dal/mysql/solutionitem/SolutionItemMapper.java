package com.company.sales.module.channel.dal.mysql.solutionitem;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.solutionitem.vo.*;

/**
 * 版本化功能清单明细 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface SolutionItemMapper extends BaseMapperX<SolutionItemDO> {

    default PageResult<SolutionItemDO> selectPage(SolutionItemPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SolutionItemDO>()
                .eqIfPresent(SolutionItemDO::getSolutionVersionId, reqVO.getSolutionVersionId())
                .likeIfPresent(SolutionItemDO::getName, reqVO.getName())
                .betweenIfPresent(SolutionItemDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(SolutionItemDO::getId));
    }

}
