package com.company.sales.module.infra.dal.mysql.db;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.infra.dal.dataobject.db.DataSourceConfigDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 数据源配置 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface DataSourceConfigMapper extends BaseMapperX<DataSourceConfigDO> {
}
