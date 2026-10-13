package com.company.sales.module.channel.dal.mysql.change;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.change.ChangeDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.change.vo.*;

/**
 * 项目需求变更单 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ChangeMapper extends BaseMapperX<ChangeDO> {

    default ChangeDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<ChangeDO>().eq(ChangeDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<ChangeDO> selectPage(ChangePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ChangeDO>()
                .eqIfPresent(ChangeDO::getProjectId, reqVO.getProjectId())
                .eqIfPresent(ChangeDO::getCode, reqVO.getCode())
                .eqIfPresent(ChangeDO::getTitle, reqVO.getTitle())
                .eqIfPresent(ChangeDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(ChangeDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(ChangeDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ChangeDO::getId));
    }

}
