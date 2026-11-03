package com.company.sales.module.channel.dal.mysql.acceptance;

import java.util.*;

import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.framework.mybatis.core.mapper.BaseMapperX;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import com.company.sales.module.channel.controller.admin.acceptance.vo.*;

/**
 * 项目验收记录 Mapper
 *
 * @author 渠道经营平台
 */
@Mapper
public interface AcceptanceMapper extends BaseMapperX<AcceptanceDO> {

    default AcceptanceDO selectForUpdate(Long id) {
        return selectOne(new LambdaQueryWrapperX<AcceptanceDO>().eq(AcceptanceDO::getId, id).last("FOR UPDATE"));
    }

    default PageResult<AcceptanceDO> selectPage(AcceptancePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<AcceptanceDO>()
                .eqIfPresent(AcceptanceDO::getProjectId, reqVO.getProjectId())
                .likeIfPresent(AcceptanceDO::getName, reqVO.getName())
                .eqIfPresent(AcceptanceDO::getKind, reqVO.getKind())
                .eqIfPresent(AcceptanceDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(AcceptanceDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(AcceptanceDO::getId));
    }

    /**
     * 某个项目的全部里程碑，按 sort_no、id 升序。
     */
    default List<AcceptanceDO> selectListByProject(Long projectId) {
        return selectList(new LambdaQueryWrapperX<AcceptanceDO>()
                .eq(AcceptanceDO::getProjectId, projectId)
                .orderByAsc(AcceptanceDO::getSortNo)
                .orderByAsc(AcceptanceDO::getId));
    }

    /**
     * 某个本方合同（经项目关联）下的全部里程碑，按 sort_no、id 升序。
     *
     * @param contractId 本方合同编号
     * @return 里程碑列表
     */
    @Select("SELECT acceptance.* FROM channel_acceptance acceptance"
            + " JOIN channel_project project ON project.id=acceptance.project_id"
            + " WHERE project.own_contract_id=#{contractId} AND project.deleted=0 AND acceptance.deleted=0"
            + " ORDER BY acceptance.sort_no, acceptance.id")
    List<AcceptanceDO> selectListByContract(@Param("contractId") Long contractId);

}
