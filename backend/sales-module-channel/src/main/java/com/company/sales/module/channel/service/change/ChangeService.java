package com.company.sales.module.channel.service.change;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.change.vo.*;
import com.company.sales.module.channel.dal.dataobject.change.ChangeDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 项目需求变更单 Service 接口
 *
 * @author 渠道经营平台
 */
public interface ChangeService {

    /**
     * 获得项目需求变更单
     *
     * @param id 编号
     * @return 项目需求变更单
     */
    ChangeDO getChange(Long id);

    /**
     * 获得项目需求变更单分页
     *
     * @param pageReqVO 分页查询
     * @return 项目需求变更单分页
     */
    PageResult<ChangeDO> getChangePage(ChangePageReqVO pageReqVO);

}
