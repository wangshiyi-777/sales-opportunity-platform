package com.company.sales.module.channel.service.change;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.change.vo.*;
import com.company.sales.module.channel.dal.dataobject.change.ChangeDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.change.ChangeMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 项目需求变更单 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class ChangeServiceImpl implements ChangeService {

    @Resource
    private ChangeMapper changeMapper;

    @Override
    public ChangeDO getChange(Long id) {
        return changeMapper.selectById(id);
    }

    @Override
    public PageResult<ChangeDO> getChangePage(ChangePageReqVO pageReqVO) {
        return changeMapper.selectPage(pageReqVO);
    }

}
