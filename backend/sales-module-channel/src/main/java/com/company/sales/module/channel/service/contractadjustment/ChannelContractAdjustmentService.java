package com.company.sales.module.channel.service.contractadjustment;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.contractadjustment.vo.ContractAdjustmentSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.dataobject.contractadjustment.ContractAdjustmentDO;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.contractadjustment.ContractAdjustmentMapper;
import com.company.sales.module.channel.dal.mysql.change.ChangeMapper;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Slf4j
public class ChannelContractAdjustmentService {
    @Resource private ContractMapper contractMapper;
    @Resource private ContractAdjustmentMapper adjustmentMapper;
    @Resource private ChangeMapper changeMapper;
    @Resource private ProjectMapper projectMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public Long saveDraft(ContractAdjustmentSaveReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:contract-adjustment:create" : "channel:contract-adjustment:update");
        ContractDO contract = lockContract(request.getContractId());
        // 四期（B-7）：与变更结算（ChannelDeliveryService.settleChange，按 contract_adjust 结算时只认 signed）
        // 统一口径：合同金额调整必须基于仍有效的合同。已终止合同的有效金额已冻结，需要金额变化只能走
        // 「终止调整」单独处理，不能借正常变更结算/调整草稿再改一次合同额，否则两端口径不一致、合同额会被重复调整。
        if (!"signed".equals(contract.getStatus()) || request.getAmountDelta() == null
                || (request.getStatus() != null && !"draft".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        businessGuard.amount(request.getAmountDelta().abs(), false);
        ContractAdjustmentDO saved = request.getId() == null ? null : adjustmentMapper.selectById(request.getId());
        businessGuard.attachments(request.getAttachmentFileIds(), saved == null ? null : saved.getAttachmentFileIds());
        if (request.getChangeId() != null) {
            var change = changeMapper.selectForUpdate(request.getChangeId());
            var project = change == null ? null : projectMapper.selectById(change.getProjectId());
            if (project == null || !Set.of("confirmed", "implemented").contains(change.getStatus())
                    || !Objects.equals(project.getOwnContractId(), contract.getId())
                    || !Objects.equals(project.getOpportunityId(), contract.getOpportunityId())) {
                throw exception(INVALID_REFERENCE);
            }
        }
        ContractAdjustmentDO adjustment = BeanUtils.toBean(request, ContractAdjustmentDO.class);
        adjustment.setStatus("draft");
        adjustment.setConfirmedBy(null);
        adjustment.setConfirmedTime(null);
        adjustment.setConfirmedContactId(null);
        adjustment.setConfirmationEvidence(null);
        if (request.getId() == null) {
            adjustment.setLockVersion(0);
            adjustmentMapper.insert(adjustment);
        } else {
            ContractAdjustmentDO current = adjustmentMapper.selectForUpdate(request.getId());
            if (current == null || !"draft".equals(current.getStatus()) || !Objects.equals(current.getContractId(), contract.getId())) {
                throw exception(INVALID_STATE);
            }
            int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
            adjustment.setLockVersion(expected + 1);
            if (adjustmentMapper.update(adjustment, new LambdaUpdateWrapper<ContractAdjustmentDO>().eq(ContractAdjustmentDO::getId, current.getId())
                    .eq(ContractAdjustmentDO::getLockVersion, expected)) != 1) {
                throw exception(VERSION_CONFLICT);
            }
        }
        businessGuard.record(contract.getOpportunityId(), "contract_adjustment", adjustment.getId(), "save_draft", null,
                Map.of("amountDelta", request.getAmountDelta()), "登记合同金额调整草稿");
        return adjustment.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:contract-adjustment:confirm");
        ContractAdjustmentDO observed = adjustmentMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(CONTRACT_ADJUSTMENT_NOT_EXISTS);
        }
        ContractDO contract = lockContract(observed.getContractId());
        // 四期（B-7）：确认草稿时再校验一次——草稿期间合同可能已终止或作废。口径同 saveDraft：
        // 只有 signed 合同能做金额调整；终止后的调整必须走「终止调整」单独处理。
        if (!"signed".equals(contract.getStatus())) {
            throw exception(INVALID_STATE);
        }
        ContractAdjustmentDO current = adjustmentMapper.selectForUpdate(request.getId());
        if (current == null) {
            throw exception(CONTRACT_ADJUSTMENT_NOT_EXISTS);
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus()) || !Set.of("confirmed", "void").contains(request.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getConfirmationEvidence() == null || request.getConfirmationEvidence().isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        businessGuard.contact(request.getConfirmedContactId(), contract.getOpportunityId());
        if ("confirmed".equals(request.getStatus())) {
            BigDecimal effective = businessGuard.effectiveAmount(contract.getId(), contract.getAmount()).add(current.getAmountDelta());
            businessGuard.amount(effective, false);
            if ("own".equals(contract.getKind())) {
                BigDecimal allocated = jdbcTemplate.queryForList("SELECT allocation.amount FROM channel_receipt_allocation allocation"
                        + " JOIN channel_receivable_plan plan ON plan.id=allocation.receivable_plan_id AND plan.tenant_id=allocation.tenant_id"
                        + " WHERE plan.contract_id=? AND plan.tenant_id=? AND allocation.deleted=0 AND allocation.status='active' AND plan.deleted=0 FOR UPDATE",
                        BigDecimal.class, contract.getId(), ChannelTenantContext.tenantId()).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
                if (effective.compareTo(allocated) < 0 || effective.compareTo(businessGuard.planned(contract.getId())) < 0) {
                    throw exception(INVALID_AMOUNT);
                }
            }
        }
        ContractAdjustmentDO update = new ContractAdjustmentDO();
        update.setStatus(request.getStatus());
        update.setConfirmedBy(businessGuard.actor());
        update.setConfirmedTime(LocalDateTime.now());
        update.setConfirmedContactId(request.getConfirmedContactId());
        update.setConfirmationEvidence(request.getConfirmationEvidence());
        update.setLockVersion(expected + 1);
        if (adjustmentMapper.update(update, new LambdaUpdateWrapper<ContractAdjustmentDO>().eq(ContractAdjustmentDO::getId, current.getId())
                .eq(ContractAdjustmentDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "contract_adjustment", current.getId(), "confirm",
                Map.of("status", "draft"), Map.of("status", request.getStatus(), "amountDelta", current.getAmountDelta()), "记录合同增减额确认依据");
        log.info("[changeStatus][合同调整({}) 合同({}) 状态 draft -> {} 增减额 {}]", current.getId(), contract.getId(),
                request.getStatus(), current.getAmountDelta());
    }

    private ContractDO lockContract(Long id) {
        ContractDO observed = contractMapper.selectById(id);
        if (observed == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        businessGuard.lockOpportunityForFinance(observed.getOpportunityId());
        ContractDO current = contractMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return current;
    }
}
