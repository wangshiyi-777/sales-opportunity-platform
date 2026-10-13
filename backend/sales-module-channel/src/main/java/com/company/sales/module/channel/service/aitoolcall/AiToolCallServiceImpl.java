package com.company.sales.module.channel.service.aitoolcall;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.aitoolcall.vo.*;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.aitoolcall.AiToolCallMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * AI受限工具调用及确认留痕 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class AiToolCallServiceImpl implements AiToolCallService {

    @Resource
    private AiToolCallMapper aiToolCallMapper;

    @Override
    public AiToolCallDO getAiToolCall(Long id) {
        return aiToolCallMapper.selectById(id);
    }

    @Override
    public PageResult<AiToolCallDO> getAiToolCallPage(AiToolCallPageReqVO pageReqVO) {
        return aiToolCallMapper.selectPage(pageReqVO);
    }

}
