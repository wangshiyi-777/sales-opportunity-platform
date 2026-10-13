package com.company.sales.module.channel.service.party;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.party.vo.*;
import com.company.sales.module.channel.dal.dataobject.party.PartyDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 参与主体（个人或组织） Service 接口
 *
 * @author 渠道经营平台
 */
public interface PartyService {

    /**
     * 创建参与主体（个人或组织）
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createParty(@Valid PartySaveReqVO createReqVO);

    /**
     * 更新参与主体（个人或组织）
     *
     * @param updateReqVO 更新信息
     */
    void updateParty(@Valid PartySaveReqVO updateReqVO);

    /**
     * 删除参与主体（个人或组织）
     *
     * @param id 编号
     */
    void deleteParty(Long id);


    /**
     * 获得参与主体（个人或组织）
     *
     * @param id 编号
     * @return 参与主体（个人或组织）
     */
    PartyDO getParty(Long id);

    /**
     * 获得参与主体（个人或组织）分页
     *
     * @param pageReqVO 分页查询
     * @return 参与主体（个人或组织）分页
     */
    PageResult<PartyDO> getPartyPage(PartyPageReqVO pageReqVO);

}
