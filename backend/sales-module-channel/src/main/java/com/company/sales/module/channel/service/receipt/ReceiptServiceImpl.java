package com.company.sales.module.channel.service.receipt;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptPageReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.receipt.ReceiptDO;
import com.company.sales.module.channel.dal.mysql.receipt.ReceiptMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ReceiptServiceImpl implements ReceiptService {
    @Resource private ReceiptMapper receiptMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceipt(ReceiptSaveReqVO request) {
        businessGuard.requirePermission("channel:receipt:create");
        businessGuard.lockOpportunityForFinance(request.getOpportunityId());
        // 库里 datetime 只存到秒（毫秒部分会被四舍五入），前端默认时间带毫秒：
        // 不先截到秒，同一笔重试时比对永远不相等，会误报「幂等键已用于不同业务内容」
        if (request.getReceivedTime() != null) {
            request.setReceivedTime(request.getReceivedTime().truncatedTo(java.time.temporal.ChronoUnit.SECONDS));
        }
        validate(request, null);
        ReceiptDO existing = receiptMapper.selectByRequestKey(request.getRequestKey());
        if (existing != null) {
            if (!sameRequest(existing, request)) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return existing.getId();
        }
        basicDataGuard.lockParty(request.getPayerPartyId());
        ReceiptDO receipt = BeanUtils.toBean(request, ReceiptDO.class);
        receipt.setId(null);
        receipt.setStatus("draft");
        receipt.setConfirmedBy(null);
        receipt.setConfirmedTime(null);
        receipt.setLockVersion(0);
        try {
            receiptMapper.insert(receipt);
        } catch (DuplicateKeyException error) {
            ReceiptDO concurrent = receiptMapper.selectByRequestKey(request.getRequestKey());
            if (concurrent != null) {
                if (!sameRequest(concurrent, request)) {
                    throw exception(IDEMPOTENCY_CONFLICT);
                }
                return concurrent.getId();
            }
            log.warn("[createReceipt][商机({}) 到账编码({}) 唯一冲突]", request.getOpportunityId(), request.getCode());
            throw exception(DUPLICATE_BUSINESS_KEY);
        }
        log.info("[createReceipt][商机({}) 创建到账({}) 金额({})]", request.getOpportunityId(), receipt.getId(), receipt.getAmount());
        businessGuard.record(request.getOpportunityId(), "receipt", receipt.getId(), "create", null,
                Map.of("amount", receipt.getAmount(), "status", "draft"), "登记待核验到账");
        return receipt.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceipt(ReceiptSaveReqVO request) {
        businessGuard.requirePermission("channel:receipt:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        ReceiptDO current = lock(request.getId());
        if (!"draft".equals(current.getStatus()) || !Objects.equals(current.getOpportunityId(), request.getOpportunityId())
                || !Objects.equals(current.getRequestKey(), request.getRequestKey()) || !Objects.equals(current.getCode(), request.getCode())) {
            throw exception(INVALID_STATE);
        }
        validate(request, current.getAttachmentFileIds());
        basicDataGuard.lockParty(request.getPayerPartyId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        LambdaUpdateWrapper<ReceiptDO> update = new LambdaUpdateWrapper<ReceiptDO>()
                .eq(ReceiptDO::getId, current.getId()).eq(ReceiptDO::getLockVersion, version)
                .set(ReceiptDO::getAmount, request.getAmount()).set(ReceiptDO::getPayerPartyId, request.getPayerPartyId())
                .set(ReceiptDO::getReceivedTime, request.getReceivedTime()).set(ReceiptDO::getBankReference, request.getBankReference())
                .set(ReceiptDO::getAttachmentFileIds, request.getAttachmentFileIds()).set(ReceiptDO::getRemark, request.getRemark())
                .set(ReceiptDO::getLockVersion, version + 1);
        if (receiptMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "receipt", current.getId(), "update",
                Map.of("amount", current.getAmount()), Map.of("amount", request.getAmount()), "修正待核验到账资料");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void confirmReceipt(Long id, Integer lockVersion) {
        businessGuard.requirePermission("channel:receipt:confirm");
        ReceiptDO current = lock(id);
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        ReceiptDO update = new ReceiptDO();
        update.setStatus("confirmed");
        update.setConfirmedBy(businessGuard.actor());
        update.setConfirmedTime(LocalDateTime.now());
        update.setLockVersion(version + 1);
        if (receiptMapper.update(update, new LambdaUpdateWrapper<ReceiptDO>()
                .eq(ReceiptDO::getId, id).eq(ReceiptDO::getLockVersion, version)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "receipt", id, "confirm",
                Map.of("status", "draft"), Map.of("status", "confirmed", "amount", current.getAmount()), "确认真实到账");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void voidReceipt(Long id, Integer lockVersion, String reason) {
        businessGuard.requirePermission("channel:receipt:void");
        ReceiptDO current = lock(id);
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        if ("void".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (reason == null || reason.isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if (businessGuard.allocated("receipt_id", id).signum() > 0) {
            throw exception(RECEIPT_HAS_ALLOCATION);
        }
        ReceiptDO update = new ReceiptDO();
        update.setStatus("void");
        update.setLockVersion(version + 1);
        if (receiptMapper.update(update, new LambdaUpdateWrapper<ReceiptDO>()
                .eq(ReceiptDO::getId, id).eq(ReceiptDO::getLockVersion, version)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "receipt", id, "void",
                Map.of("status", current.getStatus()), Map.of("status", "void", "reason", reason), "作废错误到账登记");
    }

    @Override
    public ReceiptDO getReceipt(Long id) {
        return receiptMapper.selectById(id);
    }

    @Override
    public PageResult<ReceiptDO> getReceiptPage(ReceiptPageReqVO request) {
        return receiptMapper.selectPage(request);
    }

    private ReceiptDO lock(Long id) {
        ReceiptDO observed = receiptMapper.selectById(id);
        if (observed == null) {
            throw exception(RECEIPT_NOT_EXISTS);
        }
        businessGuard.lockOpportunityForFinance(observed.getOpportunityId());
        ReceiptDO current = receiptMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(RECEIPT_NOT_EXISTS);
        }
        return current;
    }

    private void validate(ReceiptSaveReqVO request, String existingAttachments) {
        if (request.getStatus() != null && !"draft".equals(request.getStatus())) {
            throw exception(INVALID_STATE);
        }
        businessGuard.amount(request.getAmount(), true);
        businessGuard.currency(request.getCurrency());
        businessGuard.attachments(request.getAttachmentFileIds(), existingAttachments);
        if (request.getRequestKey() == null || request.getRequestKey().isBlank() || request.getReceivedTime() == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        // 四期（B-12）：付款方必须是一个真实存在的主体（原来只加锁，连存在性都没校验）。
        // 不强制「必须是本商机参与方」——实际业务里付款方可能是集团内另一家公司、代付方，
        // 只要主体在台账里有效即可；归属关系由分摊环节按合同/期次判定。
        if (request.getPayerPartyId() != null) {
            Integer exists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                    Integer.class, request.getPayerPartyId(),
                    com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
            if (exists == null || exists == 0) {
                throw new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE.getCode(),
                        "付款方主体不存在或已删除");
            }
        }
    }

    private boolean sameRequest(ReceiptDO existing, ReceiptSaveReqVO request) {
        return Objects.equals(existing.getOpportunityId(), request.getOpportunityId()) && Objects.equals(existing.getCode(), request.getCode())
                && Objects.equals(existing.getPayerPartyId(), request.getPayerPartyId())
                && existing.getAmount().compareTo(request.getAmount()) == 0 && Objects.equals(existing.getCurrency(), request.getCurrency())
                && Objects.equals(existing.getReceivedTime(), request.getReceivedTime())
                && Objects.equals(existing.getBankReference(), request.getBankReference())
                && Objects.equals(existing.getAttachmentFileIds(), request.getAttachmentFileIds())
                && Objects.equals(existing.getRemark(), request.getRemark());
    }
}
