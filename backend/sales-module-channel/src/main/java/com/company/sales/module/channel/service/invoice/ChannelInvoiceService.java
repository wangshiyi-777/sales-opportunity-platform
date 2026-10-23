package com.company.sales.module.channel.service.invoice;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoicePageReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.dataobject.invoice.InvoiceDO;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.dal.mysql.contract.ContractMapper;
import com.company.sales.module.channel.dal.mysql.invoice.InvoiceMapper;
import com.company.sales.module.channel.dal.mysql.receivableplan.ReceivablePlanMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 开票：按本方合同的应收计划登记开票，一期应收可部分、多次开票。
 *
 * <p>规则：
 * <ul>
 *   <li>先登记「待开票」草稿，开具后登记发票号码与日期变为「已开票」；已开票内容冻结；</li>
 *   <li>同一期应收的待开票 + 已开票合计不得超过该期应收金额（草稿也占额度，避免重复开票）；</li>
 *   <li>登记开具要求本方合同已签署或已终止；作废/红冲必须填写原因，记录保留；</li>
 *   <li>锁顺序：商机 → 合同 → 应收计划 → 开票，与核销一致；每次状态变化写入商机时间线。</li>
 * </ul>
 * 回款核销仍按「到账 ↔ 应收计划」进行，「开票未收款」= 该期已开票金额 - 该期已核销金额。
 */
@Slf4j
@Service
public class ChannelInvoiceService {

    private static final Set<String> TYPES = Set.of("normal", "special");

    @Resource private InvoiceMapper invoiceMapper;
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public Long saveDraft(InvoiceSaveReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:invoice:create" : "channel:invoice:update");
        ReceivablePlanDO observedPlan = requirePlan(request.getReceivablePlanId());
        ContractDO contract = lockContract(observedPlan.getContractId());
        ReceivablePlanDO plan = receivablePlanMapper.selectForUpdate(observedPlan.getId());
        if (plan == null || !"active".equals(plan.getStatus()) || !"own".equals(contract.getKind()) || "void".equals(contract.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (!TYPES.contains(request.getInvoiceType())) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.amount(request.getAmount(), true);
        basicDataGuard.validateOwner(request.getOwnerUserId());
        if (request.getBuyerPartyId() != null) {
            basicDataGuard.lockParty(request.getBuyerPartyId());
        }
        InvoiceDO current = null;
        if (request.getId() != null) {
            current = invoiceMapper.selectForUpdate(request.getId());
            if (current == null) {
                throw exception(INVOICE_NOT_EXISTS);
            }
            if (!"draft".equals(current.getStatus()) || !Objects.equals(current.getReceivablePlanId(), plan.getId())) {
                throw exception(INVALID_STATE);
            }
            businessGuard.version(request.getLockVersion(), current.getLockVersion());
        } else {
            InvoiceDO existing = invoiceMapper.selectByRequestKey(request.getRequestKey());
            if (existing != null) {
                if (!Objects.equals(existing.getReceivablePlanId(), plan.getId()) || existing.getAmount().compareTo(request.getAmount()) != 0) {
                    throw exception(IDEMPOTENCY_CONFLICT);
                }
                return existing.getId();
            }
        }
        businessGuard.attachments(request.getAttachmentFileIds(), current == null ? null : current.getAttachmentFileIds());
        BigDecimal occupied = occupied(plan.getId(), current == null ? null : current.getId());
        if (occupied.add(request.getAmount()).compareTo(plan.getAmount()) > 0) {
            throw exception(INVOICE_EXCEEDS_PLAN);
        }
        if (current == null) {
            InvoiceDO invoice = InvoiceDO.builder()
                    .opportunityId(contract.getOpportunityId()).contractId(contract.getId()).receivablePlanId(plan.getId())
                    .code(request.getCode() == null || request.getCode().isBlank() ? nextCode() : request.getCode().trim())
                    .requestKey(request.getRequestKey()).invoiceType(request.getInvoiceType())
                    .buyerPartyId(request.getBuyerPartyId() != null ? request.getBuyerPartyId() : plan.getPayerPartyId())
                    .amount(request.getAmount()).taxRate(request.getTaxRate()).currency("CNY").status("draft")
                    .ownerUserId(request.getOwnerUserId()).attachmentFileIds(request.getAttachmentFileIds())
                    .remark(request.getRemark()).lockVersion(0).build();
            try {
                invoiceMapper.insert(invoice);
            } catch (DuplicateKeyException error) {
                throw exception(DUPLICATE_BUSINESS_KEY);
            }
            businessGuard.record(contract.getOpportunityId(), "invoice", invoice.getId(), "create", null,
                    Map.of("amount", invoice.getAmount(), "planId", plan.getId()), "登记待开票：" + plan.getName());
            return invoice.getId();
        }
        int version = current.getLockVersion();
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, current.getId()).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getInvoiceType, request.getInvoiceType())
                .set(InvoiceDO::getBuyerPartyId, request.getBuyerPartyId())
                .set(InvoiceDO::getAmount, request.getAmount()).set(InvoiceDO::getTaxRate, request.getTaxRate())
                .set(InvoiceDO::getOwnerUserId, request.getOwnerUserId())
                .set(InvoiceDO::getAttachmentFileIds, request.getAttachmentFileIds())
                .set(InvoiceDO::getRemark, request.getRemark()).set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "invoice", current.getId(), "update",
                Map.of("amount", current.getAmount()), Map.of("amount", request.getAmount()), "修改待开票");
        return current.getId();
    }

    /** 登记发票已开具：填写发票号码与开票日期，内容随即冻结 */
    @Transactional(rollbackFor = Exception.class)
    public void issue(InvoiceIssueReqVO request) {
        businessGuard.requirePermission("channel:invoice:issue");
        InvoiceDO observed = require(request.getId());
        ContractDO contract = lockContract(observed.getContractId());
        receivablePlanMapper.selectForUpdate(observed.getReceivablePlanId());
        InvoiceDO current = invoiceMapper.selectForUpdate(observed.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (!Set.of("signed", "terminated").contains(contract.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getIssuedDate().isAfter(LocalDate.now())) {
            throw exception(INVALID_CONFIGURATION);
        }
        String files = request.getAttachmentFileIds() == null ? current.getAttachmentFileIds() : request.getAttachmentFileIds();
        businessGuard.attachments(files, current.getAttachmentFileIds());
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, current.getId()).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getStatus, "issued").set(InvoiceDO::getInvoiceNo, request.getInvoiceNo().trim())
                .set(InvoiceDO::getIssuedDate, request.getIssuedDate()).set(InvoiceDO::getAttachmentFileIds, files)
                .set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        log.info("[issue][开票({}) 合同({}) 金额({}) 发票号({})]", current.getId(), contract.getId(), current.getAmount(), request.getInvoiceNo());
        businessGuard.record(contract.getOpportunityId(), "invoice", current.getId(), "issue",
                Map.of("status", "draft"), Map.of("status", "issued", "invoiceNo", request.getInvoiceNo(), "amount", current.getAmount()),
                "登记已开票");
    }

    /** 补录/修正发票号（仅已开票；用于导入补登的「原表未记录」） */
    @Transactional(rollbackFor = Exception.class)
    public void updateInvoiceNo(Long id, Integer lockVersion, String invoiceNo) {
        businessGuard.requirePermission("channel:invoice:update");
        if (StrUtil.isBlank(invoiceNo)) {
            throw exception(INVALID_CONFIGURATION);
        }
        InvoiceDO observed = require(id);
        ContractDO contract = lockContract(observed.getContractId());
        InvoiceDO current = invoiceMapper.selectForUpdate(id);
        if (!"issued".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, id).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getInvoiceNo, invoiceNo.trim()).set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "invoice", id, "update-invoice-no",
                Map.of("invoiceNo", String.valueOf(current.getInvoiceNo())), Map.of("invoiceNo", invoiceNo.trim()), "补录发票号");
    }

    /** 作废或红冲：保留记录与原因，释放该期应收的可开票额度 */
    @Transactional(rollbackFor = Exception.class)
    public void voidInvoice(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:invoice:void");
        InvoiceDO observed = require(request.getId());
        ContractDO contract = lockContract(observed.getContractId());
        receivablePlanMapper.selectForUpdate(observed.getReceivablePlanId());
        InvoiceDO current = invoiceMapper.selectForUpdate(observed.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!Set.of("draft", "issued").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getReason() == null || request.getReason().isBlank()) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, current.getId()).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getStatus, "void").set(InvoiceDO::getVoidReason, request.getReason().trim())
                .set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "invoice", current.getId(), "void",
                Map.of("status", current.getStatus()), Map.of("status", "void", "reason", request.getReason()),
                "issued".equals(current.getStatus()) ? "发票作废/红冲" : "取消待开票");
    }

    public InvoiceDO getInvoice(Long id) {
        return invoiceMapper.selectById(id);
    }

    public PageResult<InvoiceDO> getInvoicePage(InvoicePageReqVO request) {
        return invoiceMapper.selectPage(request);
    }

    /** 该期应收已占用的开票额度（待开票 + 已开票），可排除正在修改的那一张 */
    private BigDecimal occupied(Long planId, Long excludeId) {
        BigDecimal value = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_invoice WHERE receivable_plan_id=?"
                + " AND tenant_id=? AND deleted=0 AND status IN ('draft','issued')" + (excludeId == null ? "" : " AND id<>" + excludeId.longValue()),
                BigDecimal.class, planId, ChannelTenantContext.tenantId());
        return value == null ? BigDecimal.ZERO : value;
    }

    private String nextCode() {
        return "INV" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
    }

    private InvoiceDO require(Long id) {
        InvoiceDO invoice = invoiceMapper.selectById(id);
        if (invoice == null) {
            throw exception(INVOICE_NOT_EXISTS);
        }
        return invoice;
    }

    private ReceivablePlanDO requirePlan(Long id) {
        ReceivablePlanDO plan = receivablePlanMapper.selectById(id);
        if (plan == null) {
            throw exception(RECEIVABLE_PLAN_NOT_EXISTS);
        }
        return plan;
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
}
