package com.company.sales.module.channel.dal.mysql.push;

import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.push.PushRoleGroupDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * 角色群推送端点 Mapper。
 */
@Mapper
public interface PushRoleGroupMapper extends BaseMapperX<PushRoleGroupDO> {

    default List<PushRoleGroupDO> selectEnabled() {
        return selectList(new LambdaQueryWrapperX<PushRoleGroupDO>()
                .eq(PushRoleGroupDO::getEnabled, Boolean.TRUE)
                .orderByAsc(PushRoleGroupDO::getId));
    }

    default PushRoleGroupDO selectByRoleAndPlatform(String roleCode, String platform) {
        return selectOne(new LambdaQueryWrapperX<PushRoleGroupDO>()
                .eq(PushRoleGroupDO::getRoleCode, roleCode)
                .eq(PushRoleGroupDO::getPlatform, platform)
                .last("LIMIT 1"));
    }

    default List<PushRoleGroupDO> selectAllOrdered() {
        return selectList(new LambdaQueryWrapperX<PushRoleGroupDO>()
                .orderByAsc(PushRoleGroupDO::getRoleCode)
                .orderByAsc(PushRoleGroupDO::getId));
    }
}
