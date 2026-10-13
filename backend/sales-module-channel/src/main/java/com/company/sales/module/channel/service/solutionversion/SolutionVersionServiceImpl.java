package com.company.sales.module.channel.service.solutionversion;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 方案及功能清单版本 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class SolutionVersionServiceImpl implements SolutionVersionService {

    @Resource
    private SolutionVersionMapper solutionVersionMapper;

    @Override
    public SolutionVersionDO getSolutionVersion(Long id) {
        return solutionVersionMapper.selectById(id);
    }

    @Override
    public PageResult<SolutionVersionDO> getSolutionVersionPage(SolutionVersionPageReqVO pageReqVO) {
        return solutionVersionMapper.selectPage(pageReqVO);
    }

}
