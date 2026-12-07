package com.company.sales.module.channel.service.followup;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.followup.vo.*;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityQuickFollowReqVO;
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

    /**
     * 看板行内直改「下一步 / 计划跟进日」，顺手留一条跟进痕。
     *
     * @return 留痕的跟进编号；两格都没实际变化时返回 {@code null}
     */
    Long quickFollow(@Valid OpportunityQuickFollowReqVO request);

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
