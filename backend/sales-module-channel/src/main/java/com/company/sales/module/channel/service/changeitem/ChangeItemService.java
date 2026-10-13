package com.company.sales.module.channel.service.changeitem;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.changeitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.changeitem.ChangeItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 项目变更明细 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ChangeItemService {

    /**
     * 获得项目变更明细
     *
     * @param id 编号
     * @return 项目变更明细
     */
    ChangeItemDO getChangeItem(Long id);

    /**
     * 获得项目变更明细分页
     *
     * @param pageReqVO 分页查询
     * @return 项目变更明细分页
     */
    PageResult<ChangeItemDO> getChangeItemPage(ChangeItemPageReqVO pageReqVO);

}
