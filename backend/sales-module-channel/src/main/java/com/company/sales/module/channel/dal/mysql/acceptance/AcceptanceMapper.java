package com.company.sales.module.channel.dal.mysql.acceptance;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.acceptance.vo.*;

/**
 * 项目验收记录 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AcceptanceMapper extends BaseMapperX<AcceptanceDO> {

    default AcceptanceDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<AcceptanceDO>().eq(AcceptanceDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<AcceptanceDO> selectPage(AcceptancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AcceptanceDO>()
                .eqIfPresent(AcceptanceDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(AcceptanceDO::getName, reqVO.getName())
                .eqIfPresent(AcceptanceDO::getKind, reqVO.getKind())
                .eqIfPresent(AcceptanceDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AcceptanceDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AcceptanceDO::getId));
    }

}
