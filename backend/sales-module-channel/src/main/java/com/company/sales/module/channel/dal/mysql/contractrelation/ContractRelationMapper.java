package com.company.sales.module.channel.dal.mysql.contractrelation;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.contractrelation.ContractRelationDO;
import org.apache.ibatis.annotations.Mapper;
import com.company.sales.module.channel.controller.admin.contractrelation.vo.*;

/**
 * 上游合同与本方合同对应关系 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface ContractRelationMapper extends BaseMapperX<ContractRelationDO> {

    default PageResult<ContractRelationDO> selectPage(ContractRelationPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<ContractRelationDO>()
                .betweenIfPresent(ContractRelationDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(ContractRelationDO::getId));
    }

}
