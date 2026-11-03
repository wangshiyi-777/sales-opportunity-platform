package com.company.sales.module.channel.service.acceptance;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.acceptance.vo.*;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 项目验收记录 Service 接口
 *
 * @author 渠道经营平台
 */
public interface AcceptanceService {

    /**
     * 获得项目验收记录
     *
     * @param id 编号
     * @return 项目验收记录
     */
    AcceptanceDO getAcceptance(Long id);

    /**
     * 获得项目验收记录分页
     *
     * @param pageReqVO 分页查询
     * @return 项目验收记录分页
     */
    PageResult<AcceptanceDO> getAcceptancePage(AcceptancePageReqVO pageReqVO);

    /**
     * 获得某个项目的全部里程碑（按 sortNo 升序）
     *
     * @param projectId 项目编号
     * @return 里程碑列表
     */
    List<AcceptanceDO> getAcceptanceListByProject(Long projectId);

    /**
     * 获得某个本方合同（经项目关联）下的全部里程碑（按 sortNo 升序）
     *
     * @param contractId 本方合同编号
     * @return 里程碑列表
     */
    List<AcceptanceDO> getAcceptanceListByContract(Long contractId);

}
