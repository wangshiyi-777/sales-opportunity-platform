package com.company.sales.module.channel.service.quoteitem;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.quoteitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.quoteitem.QuoteItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.quoteitem.QuoteItemMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 分层报价明细快照 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class QuoteItemServiceImpl implements QuoteItemService {

    @Resource
    private QuoteItemMapper quoteItemMapper;

    @Override
    public QuoteItemDO getQuoteItem(Long id) {
        return quoteItemMapper.selectById(id);
    }

    @Override
    public PageResult<QuoteItemDO> getQuoteItemPage(QuoteItemPageReqVO pageReqVO) {
        return quoteItemMapper.selectPage(pageReqVO);
    }

}
