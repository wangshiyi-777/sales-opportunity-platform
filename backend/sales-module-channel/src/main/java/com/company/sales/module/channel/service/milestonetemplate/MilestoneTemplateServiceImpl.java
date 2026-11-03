package com.company.sales.module.channel.service.milestonetemplate;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import com.company.sales.module.channel.controller.admin.milestonetemplate.vo.*;
import com.company.sales.module.channel.dal.dataobject.milestonetemplate.MilestoneTemplateDO;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;

import com.company.sales.module.channel.dal.mysql.milestonetemplate.MilestoneTemplateMapper;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 里程碑模板 Service 实现类
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class MilestoneTemplateServiceImpl implements MilestoneTemplateService {

    @Resource
    private MilestoneTemplateMapper milestoneTemplateMapper;

    @Override
    public List<MilestoneTemplateDO> getList() {
        return milestoneTemplateMapper.selectList(new LambdaQueryWrapperX<MilestoneTemplateDO>()
                .orderByDesc(MilestoneTemplateDO::getIsDefault)
                .orderByAsc(MilestoneTemplateDO::getId));
    }

    @Override
    public MilestoneTemplateDO get(Long id) {
        return milestoneTemplateMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long create(MilestoneTemplateSaveReqVO createReqVO) {
        validate(createReqVO);
        MilestoneTemplateDO template = new MilestoneTemplateDO();
        template.setName(createReqVO.getName());
        template.setSteps(JSONUtil.toJsonStr(createReqVO.getSteps()));
        template.setIsDefault(Boolean.TRUE.equals(createReqVO.getIsDefault()));
        template.setRemark(createReqVO.getRemark());
        milestoneTemplateMapper.insert(template);
        if (Boolean.TRUE.equals(template.getIsDefault())) {
            setDefault(template.getId());
        }
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(MilestoneTemplateSaveReqVO updateReqVO) {
        if (updateReqVO.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        validate(updateReqVO);
        requireExists(updateReqVO.getId());
        MilestoneTemplateDO update = new MilestoneTemplateDO();
        update.setId(updateReqVO.getId());
        update.setName(updateReqVO.getName());
        update.setSteps(JSONUtil.toJsonStr(updateReqVO.getSteps()));
        update.setRemark(updateReqVO.getRemark());
        milestoneTemplateMapper.updateById(update);
        if (Boolean.TRUE.equals(updateReqVO.getIsDefault())) {
            setDefault(updateReqVO.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        requireExists(id);
        milestoneTemplateMapper.deleteById(id);
        // 删掉的正好是默认模板时，把最早的一套顶上，避免一个租户没有任何默认模板
        List<MilestoneTemplateDO> remaining = milestoneTemplateMapper.selectList(
                new LambdaQueryWrapperX<MilestoneTemplateDO>().orderByAsc(MilestoneTemplateDO::getId));
        boolean hasDefault = remaining.stream().anyMatch(item -> Boolean.TRUE.equals(item.getIsDefault()));
        if (!hasDefault && !remaining.isEmpty()) {
            setDefault(remaining.get(0).getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setDefault(Long id) {
        requireExists(id);
        // 先清空该租户全部默认标记（租户条件由多租户插件自动追加）
        milestoneTemplateMapper.update(null, new LambdaUpdateWrapper<MilestoneTemplateDO>()
                .set(MilestoneTemplateDO::getIsDefault, false));
        // 再把指定模板置为默认
        milestoneTemplateMapper.update(null, new LambdaUpdateWrapper<MilestoneTemplateDO>()
                .eq(MilestoneTemplateDO::getId, id)
                .set(MilestoneTemplateDO::getIsDefault, true));
    }

    private void requireExists(Long id) {
        if (milestoneTemplateMapper.selectById(id) == null) {
            throw exception(INVALID_CONFIGURATION);
        }
    }

    private void validate(MilestoneTemplateSaveReqVO reqVO) {
        if (reqVO.getName() == null || reqVO.getName().isBlank()) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (reqVO.getSteps() == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        String stepsJson = JSONUtil.toJsonStr(reqVO.getSteps());
        if (!JSONUtil.isTypeJSONArray(stepsJson) || JSONUtil.parseArray(stepsJson).isEmpty()) {
            throw exception(INVALID_CONFIGURATION);
        }
    }

}
