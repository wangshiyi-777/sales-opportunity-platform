package com.company.sales.module.channel.service.receivableplan;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanPageReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
public class ReceivablePlanServiceImpl implements ReceivablePlanService {
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceivablePlan(ReceivablePlanSaveReqVO request) {
        businessGuard.requirePermission("channel:receivable-plan:create");
        ContractDO contract = lockContract(request.getContractId());
        validate(request, contract);
        BigDecimal effectiveAmount = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        BigDecimal total = businessGuard.planned(contract.getId()).add(request.getAmount());
        // 容忍合同额少写小数尾数：允许计划/开票/收款略微超出（1% 以内，至少 1 元），
        // 避免导入的「实际金额」因合同额四舍五入而被卡住
        BigDecimal tolerance = effectiveAmount == null ? BigDecimal.ZERO
                : effectiveAmount.abs().multiply(new BigDecimal("0.01")).max(BigDecimal.ONE);
        if (effectiveAmount == null || total.subtract(effectiveAmount).compareTo(tolerance) > 0) {
            throw exception(INVALID_AMOUNT);
        }
        ReceivablePlanDO plan = BeanUtils.toBean(request, ReceivablePlanDO.class);
        plan.setId(null);
        plan.setStatus("active");
        plan.setLockVersion(0);
        receivablePlanMapper.insert(plan);
        businessGuard.record(contract.getOpportunityId(), "receivable_plan", plan.getId(), "create", null,
                Map.of("amount", plan.getAmount(), "contractId", contract.getId()), "创建本方合同应收计划");
        return plan.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateReceivablePlan(ReceivablePlanSaveReqVO request) {
        businessGuard.requirePermission("channel:receivable-plan:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        ReceivablePlanDO observed = require(request.getId());
        ContractDO contract = lockContract(observed.getContractId());
        ReceivablePlanDO current = receivablePlanMapper.selectForUpdate(observed.getId());
        if (current == null) {
            throw exception(RECEIVABLE_PLAN_NOT_EXISTS);
        }
        if (!"active".equals(current.getStatus()) || !Objects.equals(current.getContractId(), request.getContractId())
                || !Objects.equals(current.getInstallmentNo(), request.getInstallmentNo())) {
            throw exception(INVALID_STATE);
        }
        validate(request, contract);
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (businessGuard.allocated("receivable_plan_id", current.getId()).signum() > 0) {
            throw exception(RECEIVABLE_PLAN_HAS_ALLOCATION);
        }
        BigDecimal effective = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        BigDecimal total = businessGuard.planned(contract.getId()).subtract(current.getAmount()).add(request.getAmount());
        if (effective == null || total.compareTo(effective) > 0) {
            throw exception(INVALID_AMOUNT);
        }
        LambdaUpdateWrapper<ReceivablePlanDO> update = new LambdaUpdateWrapper<ReceivablePlanDO>()
                .eq(ReceivablePlanDO::getId, current.getId()).eq(ReceivablePlanDO::getLockVersion, version)
                .set(ReceivablePlanDO::getName, request.getName()).set(ReceivablePlanDO::getPayerPartyId, request.getPayerPartyId())
                .set(ReceivablePlanDO::getAmount, request.getAmount()).set(ReceivablePlanDO::getTriggerType, request.getTriggerType())
                .set(ReceivablePlanDO::getAcceptanceId, request.getAcceptanceId())
                .set(ReceivablePlanDO::getTriggerDescription, request.getTriggerDescription())
                .set(ReceivablePlanDO::getDueDate, request.getDueDate()).set(ReceivablePlanDO::getOwnerUserId, request.getOwnerUserId())
                .set(ReceivablePlanDO::getPaymentTermDays, request.getPaymentTermDays())
                .set(ReceivablePlanDO::getAdjustmentId, request.getAdjustmentId()).set(ReceivablePlanDO::getRemark, request.getRemark())
                .set(ReceivablePlanDO::getLockVersion, version + 1);
        if (receivablePlanMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "receivable_plan", current.getId(), "update",
                Map.of("amount", current.getAmount()), Map.of("amount", request.getAmount()), "修改未核销应收计划");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelReceivablePlan(Long id, Integer lockVersion, String reason) {
        businessGuard.requirePermission("channel:receivable-plan:cancel");
        ReceivablePlanDO observed = require(id);
        ContractDO contract = lockContract(observed.getContractId());
        ReceivablePlanDO current = receivablePlanMapper.selectForUpdate(id);
        if (current == null || !"active".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        if (reason == null || reason.isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if (businessGuard.allocated("receivable_plan_id", id).signum() > 0) {
            throw exception(RECEIVABLE_PLAN_HAS_ALLOCATION);
        }
        if (receivablePlanMapper.update(null, new LambdaUpdateWrapper<ReceivablePlanDO>()
                .eq(ReceivablePlanDO::getId, id).eq(ReceivablePlanDO::getLockVersion, version)
                .set(ReceivablePlanDO::getStatus, "cancelled").set(ReceivablePlanDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "receivable_plan", id, "cancel",
                Map.of("status", "active"), Map.of("status", "cancelled", "reason", reason), "取消未核销应收计划");
    }

    @Override
    public ReceivablePlanDO getReceivablePlan(Long id) {
        return receivablePlanMapper.selectById(id);
    }

    @Override
    public PageResult<ReceivablePlanDO> getReceivablePlanPage(ReceivablePlanPageReqVO request) {
        return receivablePlanMapper.selectPage(request);
    }

    private ContractDO lockContract(Long id) {
        ContractDO observed = contractMapper.selectById(id);
        if (observed == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        ContractDO current = contractMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return current;
    }

    private ReceivablePlanDO require(Long id) {
        ReceivablePlanDO plan = receivablePlanMapper.selectById(id);
        if (plan == null) {
            throw exception(RECEIVABLE_PLAN_NOT_EXISTS);
        }
        return plan;
    }

    private void validate(ReceivablePlanSaveReqVO request, ContractDO contract) {
        if (!"own".equals(contract.getKind()) || "void".equals(contract.getStatus())
                || ("terminated".equals(contract.getStatus()) && request.getAdjustmentId() == null)
                || (request.getStatus() != null && !"active".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        businessGuard.amount(request.getAmount(), true);
        businessGuard.currency(request.getCurrency());
        basicDataGuard.validateOwner(request.getOwnerUserId());
        if (request.getInstallmentNo() == null || request.getInstallmentNo() <= 0
                || !Set.of("date", "signing", "milestone", "acceptance").contains(request.getTriggerType())
                || ("date".equals(request.getTriggerType()) && request.getDueDate() == null)
                || (request.getPaymentTermDays() != null && (request.getPaymentTermDays() < 0 || request.getPaymentTermDays() > 3650))) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.acceptance(request.getAcceptanceId(), contract.getId(), request.getTriggerType());
        businessGuard.adjustment(request.getAdjustmentId(), contract.getId());
        if (request.getPayerPartyId() != null) {
            basicDataGuard.lockParty(request.getPayerPartyId());
        }
    }
}
