package com.company.sales.module.channel.dal.mysql.dev;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 研发设置 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface DevSettingMapper extends BaseMapperX<DevSettingDO> {

    default DevSettingDO selectOne() {
        return selectOne(new LambdaQueryWrapperX<DevSettingDO>().orderByAsc(DevSettingDO::getId).last("LIMIT 1"));
    }

}
