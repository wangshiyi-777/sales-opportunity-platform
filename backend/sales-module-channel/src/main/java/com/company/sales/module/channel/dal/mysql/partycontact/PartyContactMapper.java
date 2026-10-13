package com.company.sales.module.channel.dal.mysql.partycontact;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.partycontact.PartyContactDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.partycontact.vo.*;

/**
 * 主体联系人 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface PartyContactMapper extends BaseMapperX<PartyContactDO> {

    default PageResult<PartyContactDO> selectPage(PartyContactPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<PartyContactDO>()
                .eqIfPresent(PartyContactDO::getPartyId, reqVO.getPartyId())
                .likeIfPresent(PartyContactDO::getName, reqVO.getName())
                .betweenIfPresent(PartyContactDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(PartyContactDO::getId));
    }

}
