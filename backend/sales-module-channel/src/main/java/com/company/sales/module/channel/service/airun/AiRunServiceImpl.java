package com.company.sales.module.channel.service.airun;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.airun.vo.*;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * AI业务运行与人工采纳 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class AiRunServiceImpl implements AiRunService {

    @Resource
    private AiRunMapper aiRunMapper;

    @Override
    public AiRunDO getAiRun(Long id) {
        return aiRunMapper.selectById(id);
    }

    @Override
    public PageResult<AiRunDO> getAiRunPage(AiRunPageReqVO pageReqVO) {
        return aiRunMapper.selectPage(pageReqVO);
    }

}
