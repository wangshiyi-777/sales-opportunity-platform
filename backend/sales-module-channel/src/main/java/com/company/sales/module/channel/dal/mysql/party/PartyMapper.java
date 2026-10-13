package com.company.sales.module.channel.dal.mysql.party;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.party.PartyDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.party.vo.*;

/**
 * 参与主体（个人或组织） Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface PartyMapper extends BaseMapperX<PartyDO> {

    default PageResult<PartyDO> selectPage(PartyPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<PartyDO>()
                .eqIfPresent(PartyDO::getCode, reqVO.getCode())
                .likeIfPresent(PartyDO::getName, reqVO.getName())
                .eqIfPresent(PartyDO::getKind, reqVO.getKind())
                .eqIfPresent(PartyDO::getOwnerUserId, reqVO.getOwnerUserId())
                .eqIfPresent(PartyDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(PartyDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(PartyDO::getId));
    }

}
