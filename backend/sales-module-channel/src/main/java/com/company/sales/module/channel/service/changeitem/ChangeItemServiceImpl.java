package com.company.sales.module.channel.service.changeitem;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.changeitem.vo.*;
import com.company.sales.module.channel.dal.dataobject.changeitem.ChangeItemDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.changeitem.ChangeItemMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 项目变更明细 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ChangeItemServiceImpl implements ChangeItemService {

    @Resource
    private ChangeItemMapper changeItemMapper;

    @Override
    public ChangeItemDO getChangeItem(Long id) {
        return changeItemMapper.selectById(id);
    }

    @Override
    public PageResult<ChangeItemDO> getChangeItemPage(ChangeItemPageReqVO pageReqVO) {
        return changeItemMapper.selectPage(pageReqVO);
    }

}
