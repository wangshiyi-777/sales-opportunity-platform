package com.company.sales.module.channel.service.requirement;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementPageReqVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.requirement.RequirementDO;
import com.company.sales.module.channel.dal.mysql.requirement.RequirementMapper;
import com.company.sales.module.channel.dal.mysql.followup.FollowUpMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
public class RequirementServiceImpl implements RequirementService {
    @Resource private RequirementMapper requirementMapper;
    @Resource private FollowUpMapper followUpMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createRequirement(RequirementSaveReqVO request) {
        businessGuard.requirePermission("channel:requirement:create");
        businessGuard.lockOpportunity(request.getOpportunityId());
        validate(request, null);
        RequirementDO requirement = BeanUtils.toBean(request, RequirementDO.class);
        requirement.setId(null);
        requirement.setStatus("pending");
        requirement.setConfirmedBy(null);
        requirement.setConfirmedContactId(null);
        requirement.setConfirmedTime(null);
        requirement.setConfirmationEvidence(null);
        requirement.setLockVersion(0);
        requirementMapper.insert(requirement);
        businessGuard.record(request.getOpportunityId(), "requirement", requirement.getId(), "create", null,
                Map.of("status", "pending"), "录入需求或待确认问题");
        return requirement.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateRequirement(RequirementSaveReqVO request) {
        businessGuard.requirePermission("channel:requirement:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        RequirementDO current = lock(request.getId());
        validate(request, current.getAttachmentFileIds());
        if (!Objects.equals(current.getOpportunityId(), request.getOpportunityId()) || !"pending".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        LambdaUpdateWrapper<RequirementDO> update = new LambdaUpdateWrapper<RequirementDO>()
                .eq(RequirementDO::getId, current.getId()).eq(RequirementDO::getLockVersion, version)
                .set(RequirementDO::getKind, request.getKind()).set(RequirementDO::getTitle, request.getTitle())
                .set(RequirementDO::getContent, request.getContent()).set(RequirementDO::getFollowUpId, request.getFollowUpId())
                .set(RequirementDO::getOwnerUserId, request.getOwnerUserId())
                .set(RequirementDO::getAttachmentFileIds, request.getAttachmentFileIds())
                .set(RequirementDO::getLockVersion, version + 1);
        if (requirementMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "requirement", current.getId(), "update", null, null, "修改待确认需求");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRequirement(Long id) {
        businessGuard.requirePermission("channel:requirement:delete");
        RequirementDO current = lock(id);
        if (!"pending".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        businessGuard.referenceCount("channel_solution_item", "requirement_id", id);
        requirementMapper.deleteById(id);
        businessGuard.record(current.getOpportunityId(), "requirement", id, "delete", null, null, "删除未确认需求");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmRequirement(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:requirement:confirm");
        RequirementDO current = lock(request.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"pending".equals(current.getStatus()) || !Set.of("confirmed", "rejected").contains(request.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getConfirmationEvidence() == null || request.getConfirmationEvidence().isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        businessGuard.contact(request.getConfirmedContactId(), current.getOpportunityId());
        RequirementDO update = new RequirementDO();
        update.setStatus(request.getStatus());
        update.setConfirmedBy(businessGuard.actor());
        update.setConfirmedContactId(request.getConfirmedContactId());
        update.setConfirmedTime(LocalDateTime.now());
        update.setConfirmationEvidence(request.getConfirmationEvidence());
        update.setLockVersion(version + 1);
        if (requirementMapper.update(update, new LambdaUpdateWrapper<RequirementDO>()
                .eq(RequirementDO::getId, current.getId()).eq(RequirementDO::getLockVersion, version)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "requirement", current.getId(), "confirm",
                Map.of("status", "pending"), Map.of("status", request.getStatus()), "记录需求或问题确认结果");
    }

    @Override
    public RequirementDO getRequirement(Long id) {
        return requirementMapper.selectById(id);
    }

    @Override
    public PageResult<RequirementDO> getRequirementPage(RequirementPageReqVO request) {
        return requirementMapper.selectPage(request);
    }

    private RequirementDO lock(Long id) {
        RequirementDO observed = requirementMapper.selectById(id);
        if (observed == null) {
            throw exception(REQUIREMENT_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        RequirementDO current = requirementMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(REQUIREMENT_NOT_EXISTS);
        }
        return current;
    }

    private void validate(RequirementSaveReqVO request, String existingAttachments) {
        if (!Set.of("requirement", "question").contains(request.getKind())
                || (request.getStatus() != null && !"pending".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        basicDataGuard.validateOwner(request.getOwnerUserId());
        businessGuard.attachments(request.getAttachmentFileIds(), existingAttachments);
        if (request.getFollowUpId() != null) {
            var followUp = followUpMapper.selectForUpdate(request.getFollowUpId());
            if (followUp == null || !Objects.equals(followUp.getOpportunityId(), request.getOpportunityId())) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }
}
