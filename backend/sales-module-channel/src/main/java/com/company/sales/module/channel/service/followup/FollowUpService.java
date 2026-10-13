package com.company.sales.module.channel.service.followup;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.followup.vo.*;
import com.company.sales.module.channel.dal.dataobject.followup.FollowUpDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 商机跟进记录 Service 接口
 *
 * @author 渠道经营平台
 */
public interface FollowUpService {

    Long createFollowUp(@Valid FollowUpSaveReqVO createReqVO);

    void updateFollowUp(@Valid FollowUpSaveReqVO updateReqVO);

    void deleteFollowUp(Long id);

    /**
     * 获得商机跟进记录
     *
     * @param id 编号
     * @return 商机跟进记录
     */
    FollowUpDO getFollowUp(Long id);

    /**
     * 获得商机跟进记录分页
     *
     * @param pageReqVO 分页查询
     * @return 商机跟进记录分页
     */
    PageResult<FollowUpDO> getFollowUpPage(FollowUpPageReqVO pageReqVO);

}
