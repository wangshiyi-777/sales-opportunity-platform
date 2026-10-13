package com.company.sales.module.channel.dal.mysql.solutionversion;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.*;

/**
 * 方案及功能清单版本 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface SolutionVersionMapper extends BaseMapperX<SolutionVersionDO> {

    default SolutionVersionDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<SolutionVersionDO>().eq(SolutionVersionDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<SolutionVersionDO> selectPage(SolutionVersionPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SolutionVersionDO>()
                .eqIfPresent(SolutionVersionDO::getOpportunityId, reqVO.getOpportunityId())
                .eqIfPresent(SolutionVersionDO::getTitle, reqVO.getTitle())
                .eqIfPresent(SolutionVersionDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(SolutionVersionDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(SolutionVersionDO::getId));
    }

}
