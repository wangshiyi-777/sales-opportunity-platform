package com.company.sales.module.channel.service.partycontact;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.partycontact.vo.*;
import com.company.sales.module.channel.dal.dataobject.partycontact.PartyContactDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 主体联系人 Service 接口
 *
 * @author 渠道经营平台
 */
public interface PartyContactService {

    /**
     * 创建主体联系人
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createPartyContact(@Valid PartyContactSaveReqVO createReqVO);

    /**
     * 更新主体联系人
     *
     * @param updateReqVO 更新信息
     */
    void updatePartyContact(@Valid PartyContactSaveReqVO updateReqVO);

    /**
     * 删除主体联系人
     *
     * @param id 编号
     */
    void deletePartyContact(Long id);


    /**
     * 获得主体联系人
     *
     * @param id 编号
     * @return 主体联系人
     */
    PartyContactDO getPartyContact(Long id);

    /**
     * 获得主体联系人分页
     *
     * @param pageReqVO 分页查询
     * @return 主体联系人分页
     */
    PageResult<PartyContactDO> getPartyContactPage(PartyContactPageReqVO pageReqVO);

}
