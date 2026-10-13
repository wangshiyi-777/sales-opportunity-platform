package com.company.sales.module.channel.service.notificationdraft;

import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.notificationdraft.vo.*;
import com.company.sales.module.channel.dal.dataobject.notificationdraft.NotificationDraftDO;
import com.company.sales.module.channel.dal.mysql.notificationdraft.NotificationDraftMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 待人工确认的外部消息 Service 实现类
 *
 * <p>状态机：draft → approved（人工确认）→ sent（人工发送并回执）；draft/approved → cancelled。
 * 修改正文或收件人会使原确认失效（仅草稿态可改，修改后仍为草稿）。
 *
 * @author 渠道经营平台
 */
@Service
@Validated
public class NotificationDraftServiceImpl implements NotificationDraftService {

    @Resource
    private NotificationDraftMapper notificationDraftMapper;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createNotificationDraft(NotificationDraftCreateReqVO req) {
        businessGuard.requirePermission("channel:notification-draft:create");
        businessGuard.lockOpportunity(req.getOpportunityId());
        validateContact(req.getRecipientContactId());
        if (req.getTaskId() != null) {
            businessGuard.task(req.getTaskId(), req.getOpportunityId());
        }
        NotificationDraftDO existing = notificationDraftMapper.selectByRequestKey(req.getRequestKey());
        if (existing != null) {
            return existing.getId();
        }
        NotificationDraftDO draft = new NotificationDraftDO();
        draft.setOpportunityId(req.getOpportunityId());
        draft.setTaskId(req.getTaskId());
        draft.setChannel(req.getChannel());
        draft.setRecipientContactId(req.getRecipientContactId());
        draft.setRecipientSnapshot(req.getRecipientSnapshot());
        draft.setContent(req.getContent());
        draft.setStatus("draft");
        draft.setRequestKey(req.getRequestKey());
        draft.setLockVersion(0);
        try {
            notificationDraftMapper.insert(draft);
        } catch (DuplicateKeyException error) {
            NotificationDraftDO duplicated = notificationDraftMapper.selectByRequestKey(req.getRequestKey());
            if (duplicated != null) {
                return duplicated.getId();
            }
            throw error;
        }
        businessGuard.record(req.getOpportunityId(), "notification_draft", draft.getId(), "create", null,
                Map.of("channel", req.getChannel()), "创建外部消息草稿");
        return draft.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateNotificationDraft(NotificationDraftUpdateReqVO req) {
        businessGuard.requirePermission("channel:notification-draft:update");
        NotificationDraftDO observed = require(req.getId());
        businessGuard.lockOpportunity(observed.getOpportunityId());
        NotificationDraftDO current = require(req.getId());
        int version = businessGuard.version(req.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        validateContact(req.getRecipientContactId());
        int rows = notificationDraftMapper.update(null, new LambdaUpdateWrapper<NotificationDraftDO>()
                .eq(NotificationDraftDO::getId, req.getId()).eq(NotificationDraftDO::getLockVersion, version)
                .set(NotificationDraftDO::getRecipientContactId, req.getRecipientContactId())
                .set(NotificationDraftDO::getRecipientSnapshot, req.getRecipientSnapshot())
                .set(NotificationDraftDO::getContent, req.getContent())
                .set(NotificationDraftDO::getStatus, "draft")
                .set(NotificationDraftDO::getApprovedBy, null)
                .set(NotificationDraftDO::getApprovedTime, null)
                .set(NotificationDraftDO::getApprovedContentHash, null)
                .set(NotificationDraftDO::getLockVersion, version + 1));
        if (rows != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "notification_draft", current.getId(), "update", null, null,
                "修改外部消息草稿");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(ChannelStatusReqVO req) {
        businessGuard.requirePermission("channel:notification-draft:update");
        NotificationDraftDO observed = require(req.getId());
        businessGuard.lockOpportunity(observed.getOpportunityId());
        NotificationDraftDO current = require(req.getId());
        int version = businessGuard.version(req.getLockVersion(), current.getLockVersion());
        String target = req.getStatus();
        String action;
        String summary;
        LambdaUpdateWrapper<NotificationDraftDO> update = new LambdaUpdateWrapper<NotificationDraftDO>()
                .eq(NotificationDraftDO::getId, current.getId()).eq(NotificationDraftDO::getLockVersion, version);
        if ("approved".equals(target)) {
            if (!"draft".equals(current.getStatus())) {
                throw exception(INVALID_STATE);
            }
            update.set(NotificationDraftDO::getStatus, "approved")
                    .set(NotificationDraftDO::getApprovedBy, businessGuard.actor())
                    .set(NotificationDraftDO::getApprovedTime, LocalDateTime.now())
                    .set(NotificationDraftDO::getApprovedContentHash, hash(current));
            action = "approve";
            summary = "人工确认外部消息";
        } else if ("sent".equals(target)) {
            if (!"approved".equals(current.getStatus())) {
                throw exception(INVALID_STATE);
            }
            update.set(NotificationDraftDO::getStatus, "sent")
                    .set(NotificationDraftDO::getSentTime, LocalDateTime.now());
            action = "send";
            summary = "确认发送外部消息";
        } else if ("cancelled".equals(target)) {
            if (!Set.of("draft", "approved").contains(current.getStatus())) {
                throw exception(INVALID_STATE);
            }
            if (req.getReason() == null || req.getReason().isBlank()) {
                throw exception(CONFIRMATION_REQUIRED);
            }
            update.set(NotificationDraftDO::getStatus, "cancelled");
            action = "cancel";
            summary = "取消外部消息";
        } else {
            throw exception(INVALID_STATE);
        }
        update.set(NotificationDraftDO::getLockVersion, version + 1);
        if (notificationDraftMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "notification_draft", current.getId(), action,
                Map.of("status", current.getStatus()), Map.of("status", target), summary);
    }

    @Override
    public NotificationDraftDO getNotificationDraft(Long id) {
        return notificationDraftMapper.selectById(id);
    }

    @Override
    public PageResult<NotificationDraftDO> getNotificationDraftPage(NotificationDraftPageReqVO pageReqVO) {
        return notificationDraftMapper.selectPage(pageReqVO);
    }

    private NotificationDraftDO require(Long id) {
        NotificationDraftDO draft = notificationDraftMapper.selectById(id);
        if (draft == null) {
            throw exception(NOTIFICATION_DRAFT_NOT_EXISTS);
        }
        return draft;
    }

    private void validateContact(Long contactId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_party_contact WHERE id=? AND tenant_id=? AND deleted=b'0'",
                Long.class, contactId, ChannelTenantContext.tenantId());
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private String hash(NotificationDraftDO draft) {
        return DigestUtil.sha256Hex(draft.getContent() + "\n" + draft.getRecipientSnapshot());
    }
}
