package com.company.sales.module.channel.service.receivableplan;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanPageReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanTemplateReqVO;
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
import java.util.HashSet;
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
    @Resource private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createReceivablePlan(ReceivablePlanSaveReqVO request) {
        businessGuard.requirePermission("channel:receivable-plan:create");
        ContractDO contract = lockContract(request.getContractId());
        validate(request, contract);
        BigDecimal effectiveAmount = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        BigDecimal total = businessGuard.planned(contract.getId()).add(request.getAmount());
        if (effectiveAmount == null || total.compareTo(effectiveAmount) > 0) {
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

    /**
     * 录合同时「一键按付款比例排分期」。
     *
     * <p>几条硬规矩：
     *  - 只有本方合同能排（上游合同的应收不是我们的）；
     *  - 这份合同已经有有效应收计划时不再自动排——重复排会把它算成两份钱；
     *  - 本批各期之和必须正好等于合同有效额（分维度相等），多一分少一分都拒绝；
     *  - 期次本批内不能重号；触发依据只认 date / signing / milestone（与单期接口同一口径）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public int applyTemplate(ReceivablePlanTemplateReqVO request) {
        businessGuard.requirePermission("channel:receivable-plan:create");
        ContractDO contract = lockContract(request.getContractId());
        if (!"own".equals(contract.getKind()) || "void".equals(contract.getStatus())) {
            throw exception(INVALID_STATE);
        }
        BigDecimal effectiveAmount = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        if (effectiveAmount == null || effectiveAmount.signum() <= 0) {
            throw exception(INVALID_AMOUNT);
        }
        if (businessGuard.planned(contract.getId()).signum() > 0) {
            // 已经有分期：不覆盖、不追加，让用户去应收计划里改，避免「同一份钱排两遍」
            throw exception(INVALID_STATE);
        }
        Set<Integer> seenNo = new HashSet<>();
        BigDecimal total = BigDecimal.ZERO;
        for (ReceivablePlanTemplateReqVO.Item row : request.getRows()) {
            if (!seenNo.add(row.getInstallmentNo())
                    || !Set.of("date", "signing", "milestone").contains(row.getTriggerType())) {
                throw exception(INVALID_CONFIGURATION);
            }
            if (row.getAmount() == null || row.getAmount().signum() <= 0) {
                throw exception(INVALID_AMOUNT);
            }
            total = total.add(row.getAmount());
        }
        if (total.compareTo(effectiveAmount) != 0) {
            // 差一分也不收：账本里最怕的就是「各期加起来不等于合同额」
            throw exception(INVALID_AMOUNT);
        }
        Long owner = contract.getOwnerUserId() == null ? businessGuard.actor() : contract.getOwnerUserId();
        for (ReceivablePlanTemplateReqVO.Item row : request.getRows()) {
            ReceivablePlanDO plan = new ReceivablePlanDO();
            plan.setContractId(contract.getId());
            plan.setInstallmentNo(row.getInstallmentNo());
            plan.setName(row.getName());
            plan.setAmount(row.getAmount());
            plan.setCurrency(contract.getCurrency() == null ? "CNY" : contract.getCurrency());
            plan.setTriggerType(row.getTriggerType());
            plan.setTriggerDescription(row.getTriggerDescription());
            plan.setOwnerUserId(owner);
            plan.setStatus("active");
            plan.setLockVersion(0);
            receivablePlanMapper.insert(plan);
            businessGuard.record(contract.getOpportunityId(), "receivable_plan", plan.getId(), "create", null,
                    Map.of("amount", plan.getAmount(), "contractId", contract.getId()), "按分期模板生成应收计划");
        }
        return request.getRows().size();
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
        if (hasFinancialActivity(current.getId())) {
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
                .set(ReceivablePlanDO::getPlanKind, request.getPlanKind())
                .set(ReceivablePlanDO::getWarrantyDays, request.getWarrantyDays())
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
        if (hasFinancialActivity(id)) {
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
        businessGuard.lockOpportunityForFinance(observed.getOpportunityId());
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

    /**
     * 这个应收计划上有没有已发生的财务动作。
     *
     * <p>四期修复（D-5）：原来只看核销和扣减。计划上已经挂了待开票草稿或已开发票时，
     * 仍能被改小甚至取消，发票的分摊就挂空了。
     * 现在把「未作废的发票」也算进来（草稿和已开票都占额度）。
     */
    private boolean hasFinancialActivity(Long id) {
        if (businessGuard.allocated("receivable_plan_id", id).signum() > 0 || businessGuard.deducted(id).signum() > 0) {
            return true;
        }
        Integer invoices = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_invoice WHERE receivable_plan_id=? AND deleted=0 AND status<>'void'",
                Integer.class, id);
        return invoices != null && invoices > 0;
    }

    private void validate(ReceivablePlanSaveReqVO request, ContractDO contract) {
        if (request.getPlanKind() == null) {
            request.setPlanKind("progress");
        }
        if (!Set.of("advance", "progress", "final_accept", "warranty", "annual").contains(request.getPlanKind())
                || (request.getWarrantyDays() != null && request.getWarrantyDays() < 0)) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (!"own".equals(contract.getKind()) || "void".equals(contract.getStatus())
                || ("terminated".equals(contract.getStatus()) && request.getAdjustmentId() == null)
                || (request.getStatus() != null && !"active".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        businessGuard.amount(request.getAmount(), true);
        businessGuard.currency(request.getCurrency());
        basicDataGuard.validateOwner(request.getOwnerUserId());
        if (request.getInstallmentNo() == null || request.getInstallmentNo() <= 0
                || !Set.of("date", "signing", "milestone").contains(request.getTriggerType())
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
