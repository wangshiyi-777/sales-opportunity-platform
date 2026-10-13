package com.company.sales.module.channel.dal.mysql.changeitem;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.changeitem.ChangeItemDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.changeitem.vo.*;

/**
 * 项目变更明细 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ChangeItemMapper extends BaseMapperX<ChangeItemDO> {

    default PageResult<ChangeItemDO> selectPage(ChangeItemPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ChangeItemDO>()
                .eqIfPresent(ChangeItemDO::getChangeId, reqVO.getChangeId())
                .likeIfPresent(ChangeItemDO::getName, reqVO.getName())
                .betweenIfPresent(ChangeItemDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ChangeItemDO::getId));
    }

}
