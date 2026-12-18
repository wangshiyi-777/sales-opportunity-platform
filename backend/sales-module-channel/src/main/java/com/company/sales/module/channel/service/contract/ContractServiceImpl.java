package com.company.sales.module.channel.service.contract;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.contract.vo.ContractPageReqVO;
import com.company.sales.module.channel.controller.admin.contract.vo.ContractSaveReqVO;
import com.company.sales.module.channel.controller.admin.contract.vo.ContractPartyLinkReqVO;
import com.company.sales.module.channel.controller.admin.contract.vo.ContractRelationLinkReqVO;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.quoteversion.QuoteVersionMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ContractServiceImpl implements ContractService {
    @Resource private ContractMapper contractMapper;
    @Resource private QuoteVersionMapper quoteVersionMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createContract(ContractSaveReqVO request) {
        businessGuard.requirePermission("channel:contract:create");
        businessGuard.lockOpportunity(request.getOpportunityId());
        validate(request, null, null);
        ContractDO contract = BeanUtils.toBean(request, ContractDO.class);
        contract.setId(null);
        contract.setStatus("draft");
        contract.setSignedDate(null);
        contract.setLockVersion(0);
        if (!businessGuard.hasPermission("channel:finance:cost-accounting")) {
            contract.setDefaultTaxRate(null);
            contract.setDefaultInvoiceType(null);
            contract.setWarrantyRatio(null);
            contract.setWarrantyMonths(null);
        }
        contractMapper.insert(contract);
        businessGuard.record(request.getOpportunityId(), "contract", contract.getId(), "create", null,
                Map.of("kind", contract.getKind(), "status", "draft"), "创建合同草稿");
        return contract.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateContract(ContractSaveReqVO request) {
        businessGuard.requirePermission("channel:contract:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        ContractDO current = lock(request.getId());
        if (!"draft".equals(current.getStatus()) || !Objects.equals(current.getOpportunityId(), request.getOpportunityId())
                || !Objects.equals(current.getKind(), request.getKind())) {
            throw exception(INVALID_STATE);
        }
        validate(request, current.getAttachmentFileIds(), current.getQuoteVersionId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        // 四期（D-10）：改金额时不仅要看已排的应收计划，还要看已经开出去的发票（草稿也占额度），
        // 否则合同金额能改到低于已开票额，发票分摊就挂空了。
        if ("own".equals(current.getKind()) && request.getAmount() != null
                && businessGuard.planned(current.getId()).compareTo(request.getAmount()) > 0) {
            throw exception(INVALID_AMOUNT);
        }
        if ("own".equals(current.getKind()) && request.getAmount() != null) {
            BigDecimal invoiced = jdbcTemplate.queryForObject(
                    "SELECT COALESCE(SUM(amount),0) FROM channel_invoice WHERE contract_id=? AND tenant_id=?"
                            + " AND deleted=0 AND status<>'void'",
                    BigDecimal.class, current.getId(), ChannelTenantContext.tenantId());
            if (invoiced != null && invoiced.compareTo(request.getAmount()) > 0) {
                throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_AMOUNT.getCode(),
                        "合同金额不能低于已开票金额 " + invoiced.toPlainString() + " 元");
            }
        }
        LambdaUpdateWrapper<ContractDO> update = new LambdaUpdateWrapper<ContractDO>()
                .eq(ContractDO::getId, current.getId()).eq(ContractDO::getLockVersion, version)
                .set(ContractDO::getCode, request.getCode()).set(ContractDO::getName, request.getName())
                .set(ContractDO::getExternalNo, request.getExternalNo()).set(ContractDO::getQuoteVersionId, request.getQuoteVersionId())
                .set(ContractDO::getSettlementChannelPartyId, request.getSettlementChannelPartyId())
                .set(ContractDO::getOwnerUserId, request.getOwnerUserId()).set(ContractDO::getAmount, request.getAmount())
                .set(ContractDO::getSignDueDate, request.getSignDueDate()).set(ContractDO::getEffectiveDate, request.getEffectiveDate())
                .set(ContractDO::getEndDate, request.getEndDate()).set(ContractDO::getAttachmentFileIds, request.getAttachmentFileIds())
                .set(ContractDO::getAnnual, Boolean.TRUE.equals(request.getAnnual()))
                .set(ContractDO::getAnnualAmount, Boolean.TRUE.equals(request.getAnnual()) ? request.getAnnualAmount() : null)
                .set(ContractDO::getRemark, request.getRemark()).set(ContractDO::getLockVersion, version + 1);
        if (businessGuard.hasPermission("channel:finance:cost-accounting")) {
            update.set(request.getDefaultTaxRate() != null, ContractDO::getDefaultTaxRate, request.getDefaultTaxRate())
                    .set(request.getDefaultInvoiceType() != null, ContractDO::getDefaultInvoiceType, request.getDefaultInvoiceType())
                    .set(request.getWarrantyRatio() != null, ContractDO::getWarrantyRatio, request.getWarrantyRatio())
                    .set(request.getWarrantyMonths() != null, ContractDO::getWarrantyMonths, request.getWarrantyMonths());
        }
        if (contractMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getOpportunityId(), "contract", current.getId(), "update",
                Map.of("version", version), Map.of("version", version + 1), "修改合同草稿");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteContract(Long id) {
        businessGuard.requirePermission("channel:contract:delete");
        ContractDO current = lock(id);
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        for (String table : List.of("channel_receivable_plan", "channel_contract_adjustment")) {
            businessGuard.referenceCount(table, "contract_id", id);
        }
        businessGuard.referenceCount("channel_project", "own_contract_id", id);
        businessGuard.referenceCount("channel_contract_relation", "own_contract_id", id);
        businessGuard.referenceCount("channel_contract_relation", "upstream_contract_id", id);
        jdbcTemplate.update("UPDATE channel_contract_party SET deleted=b'1', updater=? WHERE contract_id=?"
                + " AND tenant_id=? AND deleted=b'0'", businessGuard.actor().toString(), id,
                ChannelTenantContext.tenantId());
        contractMapper.deleteById(id);
        log.info("[deleteContract][合同({}) 商机({}) 已删除草稿并级联软删参与方]", id, current.getOpportunityId());
        businessGuard.record(current.getOpportunityId(), "contract", id, "delete", null, null, "删除未引用合同草稿");
    }

    /**
     * E-27：合同列表行内「补签日期并转已签」。
     *
     * <p>本质就是「填签署日 + 走既有 changeStatus」，不另写一套校验：
     * 合同金额、签署日、签署凭证、签约主体、应收计划不超合同额这些硬条件依然全部生效。
     * 前端列表只用它省掉「开表单 → 找状态 → 传附件 → 保存」四步，不是在绕开规则。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void quickSign(Long id, Integer lockVersion, java.time.LocalDate signedDate) {
        if (signedDate == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.requirePermission("channel:contract:change-status");
        ContractDO current = lock(id);
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        if ("draft".equals(current.getStatus())) {
            ChannelStatusReqVO toPending = new ChannelStatusReqVO();
            toPending.setId(id);
            toPending.setLockVersion(version);
            toPending.setStatus("pending_sign");
            changeStatus(toPending);
            version += 1;
        }
        ChannelStatusReqVO request = new ChannelStatusReqVO();
        request.setId(id);
        request.setLockVersion(version);
        request.setStatus("signed");
        request.setSignedDate(signedDate);
        changeStatus(request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:contract:change-status");
        ContractDO current = lock(request.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        String target = request.getStatus();
        boolean allowed = switch (current.getStatus()) {
            case "draft" -> Set.of("pending_sign", "void").contains(target);
            case "pending_sign" -> Set.of("signed", "void").contains(target);
            case "signed" -> "terminated".equals(target);
            default -> false;
        };
        if (!allowed) {
            throw exception(INVALID_STATE);
        }
        ContractDO update = new ContractDO();
        update.setStatus(target);
        update.setLockVersion(version + 1);
        if ("signed".equals(target)) {
            String evidenceFiles = request.getAttachmentFileIds() == null
                    ? current.getAttachmentFileIds() : request.getAttachmentFileIds();
            if (current.getAmount() == null || request.getSignedDate() == null || request.getSignedDate().isAfter(LocalDate.now())
                    || evidenceFiles == null || evidenceFiles.isBlank() || "[]".equals(evidenceFiles.replaceAll("\\s", ""))) {
                throw exception(CONFIRMATION_REQUIRED);
            }
            businessGuard.attachments(evidenceFiles, current.getAttachmentFileIds());
            businessGuard.requireSignedParties(current.getId());
            if ("own".equals(current.getKind())
                    && businessGuard.planned(current.getId()).compareTo(current.getAmount()) > 0) {
                throw exception(INVALID_AMOUNT);
            }
            update.setSignedDate(request.getSignedDate());
            update.setAttachmentFileIds(evidenceFiles);
        }
        if (Set.of("void", "terminated").contains(target) && (request.getReason() == null || request.getReason().isBlank())) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if ("void".equals(target)) {
            businessGuard.referenceCount("channel_receivable_plan", "contract_id", current.getId());
            businessGuard.referenceCount("channel_project", "own_contract_id", current.getId());
            // 四期（D-10）：还有未作废的发票（含待开票草稿）时不能作废合同，
            // 否则草稿仍占额度、已开的票也失去出处。
            Integer invoices = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM channel_invoice WHERE contract_id=? AND tenant_id=? AND deleted=0 AND status<>'void'",
                    Integer.class, current.getId(), ChannelTenantContext.tenantId());
            if (invoices != null && invoices > 0) {
                throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                        "这份合同还有 " + invoices + " 张未作废的发票（含待开票草稿），请先作废发票再作废合同");
            }
        }
        if (contractMapper.update(update, new LambdaUpdateWrapper<ContractDO>()
                .eq(ContractDO::getId, current.getId()).eq(ContractDO::getLockVersion, version)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if ("signed".equals(target) && "own".equals(current.getKind())) {
            // 签约触发的应收：到期日 = 签署日 + 账期天数（未手工指定到期日时）
            int triggered = jdbcTemplate.update("UPDATE channel_receivable_plan SET due_date=DATE_ADD(?, INTERVAL COALESCE(payment_term_days,0) DAY),"
                    + " lock_version=lock_version+1, updater=? WHERE contract_id=? AND tenant_id=? AND deleted=b'0' AND status='active'"
                    + " AND trigger_type='signing' AND due_date IS NULL", request.getSignedDate(), businessGuard.actor().toString(),
                    current.getId(), ChannelTenantContext.tenantId());
            if (triggered > 0) {
                businessGuard.record(current.getOpportunityId(), "contract", current.getId(), "trigger_receivable", null,
                        Map.of("count", triggered), "合同签署触发应收计划到期日");
            }
        }
        businessGuard.record(current.getOpportunityId(), "contract", current.getId(), "signed".equals(target) ? "sign" : "change_status",
                Map.of("status", current.getStatus()), Map.of("status", target, "reason", Objects.toString(request.getReason(), "")), "合同状态变更");
        log.info("[changeStatus][合同({}) 商机({}) 状态 {} -> {}]", current.getId(), current.getOpportunityId(),
                current.getStatus(), target);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkParty(ContractPartyLinkReqVO request) {
        businessGuard.requirePermission("channel:contract:update");
        ContractDO current = lock(request.getContractId());
        businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        basicDataGuard.lockParty(request.getPartyId());
        businessGuard.contractParty(current.getId(), request.getPartyId(), request.getRole(), request.getContactId());
        incrementVersion(current);
        businessGuard.record(current.getOpportunityId(), "contract", current.getId(), "link_party", null,
                Map.of("partyId", request.getPartyId(), "role", request.getRole()), "保存合同签署与付款主体快照");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlinkParty(ContractPartyLinkReqVO request) {
        businessGuard.requirePermission("channel:contract:update");
        ContractDO current = lock(request.getContractId());
        businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        int removed = jdbcTemplate.update("UPDATE channel_contract_party SET deleted=b'1', updater=? WHERE contract_id=?"
                        + " AND party_id=? AND role=? AND tenant_id=? AND deleted=b'0'",
                businessGuard.actor().toString(), current.getId(), request.getPartyId(), request.getRole(),
                ChannelTenantContext.tenantId());
        if (removed == 0) {
            throw exception(CONTRACT_PARTY_NOT_EXISTS);
        }
        incrementVersion(current);
        log.info("[unlinkParty][合同({}) 解除参与方({}) 角色({})]", current.getId(), request.getPartyId(), request.getRole());
        businessGuard.record(current.getOpportunityId(), "contract", current.getId(), "unlink_party", null,
                Map.of("partyId", request.getPartyId(), "role", request.getRole()), "解除合同参与主体");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void linkRelation(ContractRelationLinkReqVO request) {
        businessGuard.requirePermission("channel:contract:relate");
        ContractDO observed = contractMapper.selectById(request.getOwnContractId());
        if (observed == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        for (Long id : List.of(request.getUpstreamContractId(), request.getOwnContractId()).stream().sorted().distinct().toList()) {
            businessGuard.lock("channel_contract", id);
        }
        ContractDO upstream = contractMapper.selectForUpdate(request.getUpstreamContractId());
        ContractDO own = contractMapper.selectForUpdate(request.getOwnContractId());
        if (upstream == null || own == null || !"upstream".equals(upstream.getKind()) || !"own".equals(own.getKind())
                || !Objects.equals(upstream.getOpportunityId(), own.getOpportunityId())
                || "void".equals(upstream.getStatus()) || "void".equals(own.getStatus())) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.contractRelation(upstream.getId(), own.getId(), request.getRemark());
        businessGuard.record(own.getOpportunityId(), "contract", own.getId(), "relate", null,
                Map.of("upstreamId", upstream.getId(), "ownId", own.getId()), "关联上游和本方合同");
    }

    @Override
    public ContractDO getContract(Long id) {
        return contractMapper.selectById(id);
    }

    @Override
    public PageResult<ContractDO> getContractPage(ContractPageReqVO request) {
        return contractMapper.selectPage(request);
    }

    /**
     * 设为按年合同（18 年费与续签提醒）：不改金额，任何状态都能设，已签合同也可以补标；
     * 需要约定到期日，提醒按到期日前若干天生成。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateAnnual(Long id, Boolean annual, java.math.BigDecimal annualAmount, LocalDate endDate) {
        ContractDO current = lock(id);
        boolean on = Boolean.TRUE.equals(annual);
        LocalDate due = endDate != null ? endDate : current.getEndDate();
        if (on && due == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(),
                    "按年合同需要填约定到期日期，提醒按到期日前生成");
        }
        if (annualAmount != null && annualAmount.signum() < 0) {
            throw exception(INVALID_CONFIGURATION);
        }
        // 四期（B-1）：按年金额与其它金额字段同一精度口径（最多两位小数），避免写进库被静默截断
        if (annualAmount != null) {
            businessGuard.amount(annualAmount, false);
        }
        contractMapper.update(null, new LambdaUpdateWrapper<ContractDO>().eq(ContractDO::getId, id)
                .set(ContractDO::getAnnual, on).set(ContractDO::getAnnualAmount, on ? annualAmount : null)
                .set(ContractDO::getEndDate, due).set(ContractDO::getLockVersion, current.getLockVersion() + 1));
        businessGuard.record(current.getOpportunityId(), "contract", id, "annual",
                Map.of("annual", Boolean.TRUE.equals(current.getAnnual())), Map.of("annual", on),
                on ? "设为按年合同，到期 " + due + " 前提醒续签与开票" : "取消按年合同");
    }

    private ContractDO lock(Long id) {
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

    private void incrementVersion(ContractDO current) {
        if (contractMapper.update(null, new LambdaUpdateWrapper<ContractDO>()
                .eq(ContractDO::getId, current.getId()).eq(ContractDO::getLockVersion, current.getLockVersion())
                .set(ContractDO::getLockVersion, current.getLockVersion() + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
    }

    private void validate(ContractSaveReqVO request, String existingAttachments, Long currentQuoteVersionId) {
        if (businessGuard.hasPermission("channel:finance:cost-accounting")) {
            if (request.getDefaultTaxRate() != null && request.getDefaultTaxRate().compareTo(new BigDecimal("100")) > 0
                    || request.getWarrantyRatio() != null && request.getWarrantyRatio().compareTo(new BigDecimal("100")) > 0
                    || request.getDefaultInvoiceType() != null && !Set.of("normal", "special").contains(request.getDefaultInvoiceType())
                    || request.getWarrantyMonths() != null && request.getWarrantyMonths() < 0) {
                throw exception(INVALID_CONFIGURATION);
            }
            if (request.getDefaultTaxRate() != null) businessGuard.amount(request.getDefaultTaxRate(), false);
            if (request.getWarrantyRatio() != null) businessGuard.amount(request.getWarrantyRatio(), false);
        }
        if (!Set.of("own", "upstream").contains(request.getKind())
                || (request.getStatus() != null && !"draft".equals(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        businessGuard.currency(request.getCurrency());
        if (request.getAmount() != null) {
            businessGuard.amount(request.getAmount(), false);
        }
        basicDataGuard.validateOwner(request.getOwnerUserId());
        businessGuard.channel(request.getSettlementChannelPartyId(), request.getOpportunityId());
        if (request.getSettlementChannelPartyId() != null) {
            basicDataGuard.lockParty(request.getSettlementChannelPartyId());
        }
        businessGuard.attachments(request.getAttachmentFileIds(), existingAttachments);
        if (request.getEffectiveDate() != null && request.getEndDate() != null
                && request.getEndDate().isBefore(request.getEffectiveDate())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getQuoteVersionId() != null) {
            var quote = quoteVersionMapper.selectForUpdate(request.getQuoteVersionId());
            // 已关联的报价被新版本替代（superseded）后，草稿合同仍可保留原关联继续编辑；新关联必须是已确认报价
            boolean keepsSupersededQuote = "superseded".equals(quote == null ? null : quote.getStatus())
                    && Objects.equals(request.getQuoteVersionId(), currentQuoteVersionId);
            if (quote == null || (!"confirmed".equals(quote.getStatus()) && !keepsSupersededQuote)
                    || !Objects.equals(quote.getOpportunityId(), request.getOpportunityId())) {
                throw exception(INVALID_REFERENCE);
            }
        }
    }
}
