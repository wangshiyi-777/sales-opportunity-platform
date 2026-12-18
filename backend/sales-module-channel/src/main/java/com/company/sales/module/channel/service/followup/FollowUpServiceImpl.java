package com.company.sales.module.channel.service.followup;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpPageReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityQuickFollowReqVO;
import com.company.sales.module.channel.dal.dataobject.followup.FollowUpDO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.dal.mysql.followup.FollowUpMapper;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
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
        // 时间截到秒再查重：库里只存到秒，带毫秒的重试按发生时间查不到原记录，会重复插一条
        if (request.getOccurredTime() != null) {
            request.setOccurredTime(request.getOccurredTime().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        }
        if (request.getNextFollowUpTime() != null) {
            request.setNextFollowUpTime(request.getNextFollowUpTime().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        }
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

    /**
     * 看板行内直改「下一步 / 计划跟进日」：一句话就能改，顺手留一条跟进痕。
     *
     * <p>和建跟进是同一把锁（{@code lockOpportunity}）、同一套可见性：
     * 跨单兼职拿到的是 {@code DELIVERY_ONLY}，写权限判断会直接拒绝；
     * 不在这里退回“只读可见”，否则实施/研发点一下反而把商务的下一步覆盖掉。
     *
     * <p>落库顺序：先写一条跟进（不要把用户原文塞进正文，正文只说改了哪一格），
     * 再走 {@link #syncOpportunity} 让商机的 last/next 三字段与最新跟进保持一致，
     * 这样看板刷新后读到的是同一条事实。
     *
     * @return 这次留痕的跟进编号
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long quickFollow(OpportunityQuickFollowReqVO request) {
        businessGuard.requirePermission("channel:follow-up:create");
        // 改两格，或者只补一句说明（速览里的「记一句跟进」），至少有一样
        boolean onlyNote = request.getNote() != null && !request.getNote().trim().isEmpty();
        if (request.getOpportunityId() == null || (!request.hasChange() && !onlyNote)) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.lockOpportunity(request.getOpportunityId());
        OpportunityDO opportunity = opportunityMapper.selectById(request.getOpportunityId());
        if (opportunity == null) {
            throw exception(OPPORTUNITY_NOT_EXISTS);
        }
        LocalDateTime now = LocalDateTime.now();
        String action = request.getNextAction() == null ? null : request.getNextAction().trim();
        LocalDateTime nextTime = request.getNextFollowUpDate() == null
                ? null
                : request.getNextFollowUpDate().atTime(9, 0);
        // 两格都没动就不必留痕；只把日期回填成旧值也算“没动”
        boolean actionChanged = action != null && !Objects.equals(action, nullToEmpty(opportunity.getNextAction()));
        boolean dateChanged = request.getNextFollowUpDate() != null
                && !(opportunity.getNextFollowUpTime() != null
                && opportunity.getNextFollowUpTime().toLocalDate().equals(request.getNextFollowUpDate()));
        // 只补一句话（速览里「记一句跟进」）也要落痕：这时候两格没动是正常的
        if (!actionChanged && !dateChanged && !onlyNote) {
            return null;
        }
        String note = request.getNote() == null ? "" : request.getNote().trim();
        boolean noteOnly = onlyNote && !actionChanged && !dateChanged;
        StringBuilder content = new StringBuilder(noteOnly ? "" : "看板快速更新：");
        if (actionChanged) {
            content.append(action.isEmpty() ? "清空下一步" : "下一步改为「" + action + "」");
        }
        if (dateChanged) {
            if (actionChanged) {
                content.append("，");
            }
            content.append("计划跟进 ").append(request.getNextFollowUpDate());
        }
        if (!note.isEmpty()) {
            content.append(content.length() > 0 ? "；" : "").append(note);
        }
        FollowUpDO followUp = new FollowUpDO();
        followUp.setOpportunityId(request.getOpportunityId());
        followUp.setAuthorUserId(businessGuard.actor());
        followUp.setOccurredTime(now);
        followUp.setMethod("other");
        // 一次跟进没有正文等于没留痕；兜底成说明本身
        followUp.setContent(content.length() == 0 ? "看板记了一句跟进" : content.toString());
        followUp.setNextAction(action == null || action.isEmpty() ? null : action);
        followUp.setNextFollowUpTime(nextTime);
        followUpMapper.insert(followUp);
        syncOpportunity(request.getOpportunityId());
        businessGuard.record(request.getOpportunityId(), "follow_up", followUp.getId(), "create", null,
                Map.of("quick", true), "看板快速更新下一步");
        return followUp.getId();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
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
