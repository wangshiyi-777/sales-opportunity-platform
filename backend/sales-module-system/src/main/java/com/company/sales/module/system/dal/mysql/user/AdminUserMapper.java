package com.company.sales.module.system.dal.mysql.user;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.system.controller.admin.user.vo.user.UserPageReqVO;
import com.company.sales.module.system.dal.dataobject.user.AdminUserDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface AdminUserMapper extends BaseMapperX<AdminUserDO> {

    default AdminUserDO selectByUsername(String username) {
        return selectOne(AdminUserDO::getUsername, username);
    }

    default AdminUserDO selectByEmail(String email) {
        return selectOne(AdminUserDO::getEmail, email);
    }

    /**
     * 按手机号查用户（**登录用**）：只返回唯一一个启用的账号。
     *
     * <p>多账号共用同一手机号时返回 null，调用方按「账号不存在」处理——
     * 不能默认取编号最小的那个，那个可能是超管，等于把高权账号交给知道这个手机号的人。
     *
     * <p>唯一性校验请用 {@link #selectAnyByMobile}，它不按状态过滤，避免停用账号的号被复用。
     */
    default AdminUserDO selectByMobile(String mobile) {
        List<AdminUserDO> users = selectList(new LambdaQueryWrapperX<AdminUserDO>()
                .eq(AdminUserDO::getMobile, mobile)
                .eq(AdminUserDO::getStatus, com.company.sales.framework.common.enums.CommonStatusEnum.ENABLE.getStatus())
                .orderByAsc(AdminUserDO::getId)
                .last("LIMIT 2"));
        return users.size() == 1 ? users.get(0) : null;
    }

    /**
     * 按手机号查用户（**唯一性校验用**）：不按状态过滤，返回任意一条。
     *
     * <p>停用账号占着的手机号也算「已被占用」，否则新建用户复用这个号后，
     * 再把停用账号启用就会出现两个账号共用一个手机号。
     */
    default AdminUserDO selectAnyByMobile(String mobile) {
        List<AdminUserDO> users = selectList(new LambdaQueryWrapperX<AdminUserDO>()
                .eq(AdminUserDO::getMobile, mobile)
                .orderByAsc(AdminUserDO::getId)
                .last("LIMIT 1"));
        return users.isEmpty() ? null : users.get(0);
    }

    default PageResult<AdminUserDO> selectPage(UserPageReqVO reqVO, Collection<Long> deptIds, Collection<Long> userIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AdminUserDO>()
                .likeIfPresent(AdminUserDO::getUsername, reqVO.getUsername())
                .likeIfPresent(AdminUserDO::getMobile, reqVO.getMobile())
                .eqIfPresent(AdminUserDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AdminUserDO::getCreateTime, reqVO.getCreateTime())
                .inIfPresent(AdminUserDO::getDeptId, deptIds)
                .inIfPresent(AdminUserDO::getId, userIds)
                .orderByDesc(AdminUserDO::getId));
    }

    default List<AdminUserDO> selectListByNickname(String nickname) {
        return selectList(new LambdaQueryWrapperX<AdminUserDO>().like(AdminUserDO::getNickname, nickname));
    }

    default List<AdminUserDO> selectListByStatus(Integer status) {
        return selectList(AdminUserDO::getStatus, status);
    }

    default List<AdminUserDO> selectListByDeptIds(Collection<Long> deptIds) {
        return selectList(AdminUserDO::getDeptId, deptIds);
    }

}
