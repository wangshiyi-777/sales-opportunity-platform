package com.company.sales.module.channel.dal.mysql.aitoolcall;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.aitoolcall.vo.*;

/**
 * AI受限工具调用及确认留痕 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AiToolCallMapper extends BaseMapperX<AiToolCallDO> {

    default PageResult<AiToolCallDO> selectPage(AiToolCallPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AiToolCallDO>()
                .eqIfPresent(AiToolCallDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AiToolCallDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AiToolCallDO::getId));
    }

}
