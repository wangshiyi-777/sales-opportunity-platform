package com.company.sales.module.channel.service.solutionversion;

import java.util.*;
import jakarta.validation.*;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;

/**
 * 方案及功能清单版本 Service 接口
 *
 * @author 渠道经营平台
 */
public interface SolutionVersionService {

    /**
     * 获得方案及功能清单版本
     *
     * @param id 编号
     * @return 方案及功能清单版本
     */
    SolutionVersionDO getSolutionVersion(Long id);

    /**
     * 获得方案及功能清单版本分页
     *
     * @param pageReqVO 分页查询
     * @return 方案及功能清单版本分页
     */
    PageResult<SolutionVersionDO> getSolutionVersionPage(SolutionVersionPageReqVO pageReqVO);

}
