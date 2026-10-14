package com.company.sales.module.channel.service.followup;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpPageReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.followup.FollowUpDO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.dal.mysql.followup.FollowUpMapper;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Objects;
import java.util.Set;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
public class FollowUpServiceImpl implements FollowUpService {
    @Resource private FollowUpMapper followUpMapper;
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private ChannelBusinessGuard businessGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createFollowUp(FollowUpSaveReqVO request) {
        businessGuard.requirePermission("channel:follow-up:create");
        businessGuard.lockOpportunity(request.getOpportunityId());
        validate(request, null);
        Long author = businessGuard.actor();
        FollowUpDO existing = followUpMapper.selectIdempotent(request.getOpportunityId(), author,
                request.getOccurredTime(), request.getMethod(), request.getContent());
        if (existing != null) {
            if (!Objects.equals(existing.getNextAction(), request.getNextAction())
                    || !Objects.equals(existing.getNextFollowUpTime(), request.getNextFollowUpTime())
                    || !Objects.equals(existing.getContactId(), request.getContactId())
                    || !Objects.equals(existing.getTaskId(), request.getTaskId())
                    || !Objects.equals(existing.getAttachmentFileIds(), request.getAttachmentFileIds())) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return existing.getId();
        }
        FollowUpDO followUp = BeanUtils.toBean(request, FollowUpDO.class);
        followUp.setId(null);
        followUp.setAuthorUserId(author);
        followUpMapper.insert(followUp);
        syncOpportunity(request.getOpportunityId());
        businessGuard.record(request.getOpportunityId(), "follow_up", followUp.getId(), "create", null,
                Map.of("occurredTime", followUp.getOccurredTime()), "录入跟进记录");
        return followUp.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateFollowUp(FollowUpSaveReqVO request) {
        businessGuard.requirePermission("channel:follow-up:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        FollowUpDO observed = require(request.getId());
        businessGuard.lockOpportunity(observed.getOpportunityId());
        FollowUpDO current = followUpMapper.selectForUpdate(observed.getId());
        requireAuthorOrOwner(current);
        if (!Objects.equals(current.getOpportunityId(), request.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        validate(request, current.getAttachmentFileIds());
        LambdaUpdateWrapper<FollowUpDO> update = new LambdaUpdateWrapper<FollowUpDO>()
                .eq(FollowUpDO::getId, current.getId()).set(FollowUpDO::getOccurredTime, request.getOccurredTime())
                .set(FollowUpDO::getMethod, request.getMethod()).set(FollowUpDO::getContent, request.getContent())
                .set(FollowUpDO::getContactId, request.getContactId()).set(FollowUpDO::getNextAction, request.getNextAction())
                .set(FollowUpDO::getNextFollowUpTime, request.getNextFollowUpTime())
                .set(FollowUpDO::getTaskId, request.getTaskId()).set(FollowUpDO::getAttachmentFileIds, request.getAttachmentFileIds());
        followUpMapper.update(null, update);
        syncOpportunity(current.getOpportunityId());
        businessGuard.record(current.getOpportunityId(), "follow_up", current.getId(), "update", null, null, "修改跟进记录");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFollowUp(Long id) {
        businessGuard.requirePermission("channel:follow-up:delete");
        FollowUpDO observed = require(id);
        businessGuard.lockOpportunity(observed.getOpportunityId());
        FollowUpDO current = followUpMapper.selectForUpdate(id);
        requireAuthorOrOwner(current);
        businessGuard.referenceCount("channel_requirement", "follow_up_id", id);
        followUpMapper.deleteById(id);
        syncOpportunity(current.getOpportunityId());
        businessGuard.record(current.getOpportunityId(), "follow_up", id, "delete", null, null, "删除未被需求引用的跟进");
    }

    @Override
    public FollowUpDO getFollowUp(Long id) {
        return followUpMapper.selectById(id);
    }

    @Override
    public PageResult<FollowUpDO> getFollowUpPage(FollowUpPageReqVO request) {
        return followUpMapper.selectPage(request);
    }

    private FollowUpDO require(Long id) {
        FollowUpDO result = followUpMapper.selectById(id);
        if (result == null) {
            throw exception(FOLLOW_UP_NOT_EXISTS);
        }
        return result;
    }

    /** 跟进是个人记录：只有记录人本人或商机负责人可以修改、删除，协作者不能改写他人的沟通记录 */
    private void requireAuthorOrOwner(FollowUpDO current) {
        Long actor = businessGuard.actor();
        if (Objects.equals(actor, current.getAuthorUserId())) {
            return;
        }
        OpportunityDO opportunity = opportunityMapper.selectById(current.getOpportunityId());
        if (opportunity == null || !Objects.equals(actor, opportunity.getOwnerUserId())) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
    }

    private void validate(FollowUpSaveReqVO request, String existingAttachments) {
        if (!Set.of("meeting", "phone", "chat", "email", "other").contains(request.getMethod())
                || request.getOccurredTime() == null || request.getContent() == null || request.getContent().isBlank()
                || (request.getNextFollowUpTime() != null && request.getNextFollowUpTime().isBefore(request.getOccurredTime()))) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.contact(request.getContactId(), request.getOpportunityId());
        businessGuard.task(request.getTaskId(), request.getOpportunityId());
        businessGuard.attachments(request.getAttachmentFileIds(), existingAttachments);
    }

    private void syncOpportunity(Long opportunityId) {
        OpportunityDO opportunity = opportunityMapper.selectForUpdate(opportunityId);
        FollowUpDO latest = followUpMapper.selectLatest(opportunityId);
        int version = opportunity.getLockVersion();
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, opportunityId).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getLastFollowUpTime, latest == null ? null : latest.getOccurredTime())
                .set(OpportunityDO::getNextFollowUpTime, latest == null ? null : latest.getNextFollowUpTime())
                .set(OpportunityDO::getNextAction, latest == null ? null : latest.getNextAction())
                .set(OpportunityDO::getLockVersion, version + 1);
        if (opportunityMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
    }
}
