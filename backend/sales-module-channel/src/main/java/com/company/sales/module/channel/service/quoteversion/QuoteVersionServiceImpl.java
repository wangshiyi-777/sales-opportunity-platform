package com.company.sales.module.channel.service.quoteversion;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.quoteversion.QuoteVersionMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 分层报价版本 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class QuoteVersionServiceImpl implements QuoteVersionService {

    @Resource
    private QuoteVersionMapper quoteVersionMapper;

    @Override
    public QuoteVersionDO getQuoteVersion(Long id) {
        return quoteVersionMapper.selectById(id);
    }

    @Override
    public PageResult<QuoteVersionDO> getQuoteVersionPage(QuoteVersionPageReqVO pageReqVO) {
        return quoteVersionMapper.selectPage(pageReqVO);
    }

}
