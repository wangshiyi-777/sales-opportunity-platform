package com.company.sales.module.channel.service.requirement;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.requirement.vo.*;
import com.company.sales.module.channel.dal.dataobject.requirement.RequirementDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 需求与待确认问题 Service 接口
 *
 * @author 渠道经营平台
 */
public interface RequirementService {

    Long createRequirement(RequirementSaveReqVO reqVO);

    void updateRequirement(RequirementSaveReqVO reqVO);

    void deleteRequirement(Long id);

    void confirmRequirement(com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO request);

    /**
     * 获得需求与待确认问题
     *
     * @param id 编号
     * @return 需求与待确认问题
     */
    RequirementDO getRequirement(Long id);

    /**
     * 获得需求与待确认问题分页
     *
     * @param pageReqVO 分页查询
     * @return 需求与待确认问题分页
     */
    PageResult<RequirementDO> getRequirementPage(RequirementPageReqVO pageReqVO);

}
