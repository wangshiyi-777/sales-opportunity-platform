package com.company.sales.module.channel.service.solutionitem;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.solutionitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 版本化功能清单明细 Service 接口
 *
 * @author 渠道经营平台
 */
public interface SolutionItemService {

    /**
     * 获得版本化功能清单明细
     *
     * @param id 编号
     * @return 版本化功能清单明细
     */
    SolutionItemDO getSolutionItem(Long id);

    /**
     * 获得版本化功能清单明细分页
     *
     * @param pageReqVO 分页查询
     * @return 版本化功能清单明细分页
     */
    PageResult<SolutionItemDO> getSolutionItemPage(SolutionItemPageReqVO pageReqVO);

}
