package com.company.sales.module.channel.service.receiptallocation;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationPageReqVO;
import com.company.sales.module.channel.controller.admin.receiptallocation.vo.ReceiptAllocationSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.dataobject.receipt.ReceiptDO;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.dal.dataobject.receiptallocation.ReceiptAllocationDO;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.receipt.ReceiptMapper;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.dal.mysql.receiptallocation.ReceiptAllocationMapper;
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
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ReceiptAllocationServiceImpl implements ReceiptAllocationService {
    @Resource private ReceiptAllocationMapper receiptAllocationMapper;
    @Resource private ReceiptMapper receiptMapper;
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ChannelBusinessGuard businessGuard;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long allocate(ReceiptAllocationSaveReqVO request) {
        businessGuard.requirePermission("channel:receipt-allocation:allocate");
        businessGuard.amount(request.getAmount(), true);
        if (request.getRequestKey() == null || request.getRequestKey().isBlank()) {
            throw exception(INVALID_CONFIGURATION);
        }
        ReceiptDO observedReceipt = requireReceipt(request.getReceiptId());
        ReceivablePlanDO observedPlan = requirePlan(request.getReceivablePlanId());
        businessGuard.lockOpportunityForFinance(observedReceipt.getOpportunityId());
        ContractDO contract = contractMapper.selectForUpdate(observedPlan.getContractId());
        ReceiptDO receipt = receiptMapper.selectForUpdate(observedReceipt.getId());
        ReceivablePlanDO plan = receivablePlanMapper.selectForUpdate(observedPlan.getId());
        if (receipt == null || plan == null || contract == null || !"own".equals(contract.getKind())
                || !Objects.equals(receipt.getOpportunityId(), contract.getOpportunityId())
                || !Objects.equals(observedReceipt.getOpportunityId(), receipt.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        ReceiptAllocationDO existing = receiptAllocationMapper.selectByRequestKey(request.getRequestKey());
        if (existing != null) {
            if (!Objects.equals(existing.getReceiptId(), receipt.getId())
                    || !Objects.equals(existing.getReceivablePlanId(), plan.getId())
                    || existing.getAmount().compareTo(request.getAmount()) != 0) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return existing.getId();
        }
        if (!Set.of("signed", "terminated").contains(contract.getStatus())
                || !"confirmed".equals(receipt.getStatus()) || !"active".equals(plan.getStatus())) {
            throw exception(INVALID_STATE);
        }
        businessGuard.currency(receipt.getCurrency());
        businessGuard.currency(plan.getCurrency());
        BigDecimal receiptUsed = businessGuard.allocated("receipt_id", receipt.getId());
        BigDecimal planUsed = businessGuard.allocated("receivable_plan_id", plan.getId()).add(businessGuard.deducted(plan.getId()));
        if (receiptUsed.add(request.getAmount()).compareTo(receipt.getAmount()) > 0
                || planUsed.add(request.getAmount()).compareTo(plan.getAmount()) > 0) {
            throw exception(INVALID_AMOUNT);
        }
        ReceiptAllocationDO allocation = new ReceiptAllocationDO();
        allocation.setReceiptId(receipt.getId());
        allocation.setReceivablePlanId(plan.getId());
        allocation.setAmount(request.getAmount());
        allocation.setStatus("active");
        allocation.setAllocatedBy(businessGuard.actor());
        allocation.setAllocatedTime(LocalDateTime.now());
        allocation.setRequestKey(request.getRequestKey());
        try {
            receiptAllocationMapper.insert(allocation);
        } catch (DuplicateKeyException error) {
            ReceiptAllocationDO concurrent = receiptAllocationMapper.selectByRequestKey(request.getRequestKey());
            if (concurrent != null && Objects.equals(concurrent.getReceiptId(), receipt.getId())
                    && Objects.equals(concurrent.getReceivablePlanId(), plan.getId())
                    && concurrent.getAmount().compareTo(request.getAmount()) == 0) {
                return concurrent.getId();
            }
            throw exception(IDEMPOTENCY_CONFLICT);
        }
        if (planUsed.add(request.getAmount()).compareTo(plan.getAmount()) == 0) {
            businessGuard.settleCollectionTasks(receipt.getOpportunityId(), plan.getId(), true);
        }
        log.info("[allocate][到账({}) 应收计划({}) 核销金额({})]", receipt.getId(), plan.getId(), allocation.getAmount());
        businessGuard.record(receipt.getOpportunityId(), "receipt_allocation", allocation.getId(), "allocate", null,
                Map.of("receiptId", receipt.getId(), "planId", plan.getId(), "amount", allocation.getAmount()), "核销到账与应收计划");
        return allocation.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reverse(Long id, String reason) {
        businessGuard.requirePermission("channel:receipt-allocation:reverse");
        if (reason == null || reason.isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        ReceiptAllocationDO observed = receiptAllocationMapper.selectById(id);
        if (observed == null) {
            throw exception(RECEIPT_ALLOCATION_NOT_EXISTS);
        }
        ReceiptDO observedReceipt = requireReceipt(observed.getReceiptId());
        ReceivablePlanDO observedPlan = requirePlan(observed.getReceivablePlanId());
        businessGuard.lockOpportunityForFinance(observedReceipt.getOpportunityId());
        ContractDO contract = contractMapper.selectForUpdate(observedPlan.getContractId());
        ReceiptDO receipt = receiptMapper.selectForUpdate(observedReceipt.getId());
        ReceivablePlanDO plan = receivablePlanMapper.selectForUpdate(observedPlan.getId());
        ReceiptAllocationDO current = receiptAllocationMapper.selectForUpdate(id);
        if (contract == null || receipt == null || plan == null || current == null
                || !Objects.equals(contract.getOpportunityId(), receipt.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        if ("reversed".equals(current.getStatus())) {
            return;
        }
        // 四期（B-9）：冲销核销会把资金从该商机的资金池里抽走。如果这部分资金已经付了应付，
        // 资金池会变成负数（付出去的钱没有回款支撑）。按 payable 同一口径（已确认到账核销额 − 已付应付，
        // 见 ChannelBusinessGuard.availableCash/paidPayable）判断扣掉本次核销后是否还够，不够就拒绝
        // 并提示先处理已付应付，而不是悄悄把池子做成负数。
        if ("active".equals(current.getStatus())) {
            BigDecimal available = businessGuard.availableCash(receipt.getOpportunityId())
                    .subtract(businessGuard.paidPayable(receipt.getOpportunityId()));
            if (available.subtract(current.getAmount()).signum() < 0) {
                throw new ServiceException(INVALID_STATE.getCode(),
                        "这笔核销的资金已用于付款，冲销后该商机资金池将变为负数（可用 "
                        + available.toPlainString() + " 元，本次冲销 " + current.getAmount().toPlainString()
                        + " 元）。请先冲销已付应付或补充回款后再冲销核销");
            }
        }
        ReceiptAllocationDO update = new ReceiptAllocationDO();
        update.setStatus("reversed");
        update.setReversedBy(businessGuard.actor());
        update.setReversedTime(LocalDateTime.now());
        update.setReversalReason(reason);
        if (receiptAllocationMapper.update(update, new LambdaUpdateWrapper<ReceiptAllocationDO>()
                .eq(ReceiptAllocationDO::getId, id).eq(ReceiptAllocationDO::getStatus, "active")) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.settleCollectionTasks(receipt.getOpportunityId(), plan.getId(), false);
        businessGuard.record(receipt.getOpportunityId(), "receipt_allocation", id, "reverse",
                Map.of("status", "active"), Map.of("status", "reversed", "reason", reason, "amount", current.getAmount()), "冲销核销记录");
    }

    @Override
    public ReceiptAllocationDO getReceiptAllocation(Long id) {
        return receiptAllocationMapper.selectById(id);
    }

    @Override
    public PageResult<ReceiptAllocationDO> getReceiptAllocationPage(ReceiptAllocationPageReqVO request) {
        return receiptAllocationMapper.selectPage(request);
    }

    private ReceiptDO requireReceipt(Long id) {
        ReceiptDO receipt = receiptMapper.selectById(id);
        if (receipt == null) {
            throw exception(RECEIPT_NOT_EXISTS);
        }
        return receipt;
    }

    private ReceivablePlanDO requirePlan(Long id) {
        ReceivablePlanDO plan = receivablePlanMapper.selectById(id);
        if (plan == null) {
            throw exception(RECEIVABLE_PLAN_NOT_EXISTS);
        }
        return plan;
    }
}
