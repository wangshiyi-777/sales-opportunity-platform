package com.company.sales.module.channel.service.solutionitem;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.solutionitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.solutionitem.SolutionItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.solutionitem.SolutionItemMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 版本化功能清单明细 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class SolutionItemServiceImpl implements SolutionItemService {

    @Resource
    private SolutionItemMapper solutionItemMapper;

    @Override
    public SolutionItemDO getSolutionItem(Long id) {
        return solutionItemMapper.selectById(id);
    }

    @Override
    public PageResult<SolutionItemDO> getSolutionItemPage(SolutionItemPageReqVO pageReqVO) {
        return solutionItemMapper.selectPage(pageReqVO);
    }

}
