package com.company.sales.module.channel.service.acceptance;

import cn.hutool.core.collection.CollUtil;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.acceptance.vo.*;
import com.company.sales.module.channel.dal.dataobject.acceptance.AcceptanceDO;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.pojo.PageParam;
import com.company.sales.framework.common.util.object.BeanUtils;

import com.company.sales.module.channel.dal.mysql.acceptance.AcceptanceMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.framework.common.util.collection.CollectionUtils.convertList;
import static com.company.sales.framework.common.util.collection.CollectionUtils.diffList;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 项目验收记录 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class AcceptanceServiceImpl implements AcceptanceService {

    @Resource
    private AcceptanceMapper acceptanceMapper;

    @Override
    public AcceptanceDO getAcceptance(Long id) {
        return acceptanceMapper.selectById(id);
    }

    @Override
    public PageResult<AcceptanceDO> getAcceptancePage(AcceptancePageReqVO pageReqVO) {
        return acceptanceMapper.selectPage(pageReqVO);
    }

    @Override
    public List<AcceptanceDO> getAcceptanceListByProject(Long projectId) {
        return acceptanceMapper.selectListByProject(projectId);
    }

    @Override
    public List<AcceptanceDO> getAcceptanceListByContract(Long contractId) {
        return acceptanceMapper.selectListByContract(contractId);
    }

}
