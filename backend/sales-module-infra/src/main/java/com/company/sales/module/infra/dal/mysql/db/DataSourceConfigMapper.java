package com.company.sales.module.infra.dal.mysql.db;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.infra.dal.dataobject.db.DataSourceConfigDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 数据源配置 Mapper
 *
 * @author 渠道商机管理平台
 */
@Mapper
public interface DataSourceConfigMapper extends BaseMapperX<DataSourceConfigDO> {
}
