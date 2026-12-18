package com.company.sales.module.channel.service.invoice;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoicePageReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceRedOffsetReqVO;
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
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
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

    /**
     * 四期（B-2）：历史导入/指令池自动填的占位发票号。它们本身没有唯一性意义，允许重复；
     * 其余非空发票号在同一租户内必须具备唯一性（库上没有唯一索引，由服务层加锁 + 查询保证）。
     */
    private static final Set<String> PLACEHOLDER_INVOICE_NOS = Set.of("原表未记录", "未记录", "无", "-", "/", "N/A");

    @Resource private InvoiceMapper invoiceMapper;
    @Resource private ReceivablePlanMapper receivablePlanMapper;
    @Resource private ContractMapper contractMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long saveDraft(InvoiceSaveReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:invoice:create" : "channel:invoice:update");
        businessGuard.requirePermission("channel:finance:contract");
        ReceivablePlanDO observedPlan = request.getReceivablePlanId() == null ? null : requirePlan(request.getReceivablePlanId());
        Long contractId = request.getContractId() != null ? request.getContractId()
                : observedPlan != null ? observedPlan.getContractId()
                : request.getId() != null ? require(request.getId()).getContractId() : null;
        if (contractId == null || (observedPlan != null && !Objects.equals(observedPlan.getContractId(), contractId))) {
            throw exception(INVALID_REFERENCE);
        }
        // 草稿开票：业务允许在未签合同（draft/pending_sign）上先起草，故显式 allowDraft=true；
        // 真正签发（issue）仍走严格财务写（须 signed/terminated 或他人 pending 指令）。
        ContractDO contract = lockContract(contractId, true);
        lockActivePlans(contractId);
        if (!"own".equals(contract.getKind()) || "void".equals(contract.getStatus())) {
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
            if (!"draft".equals(current.getStatus()) || !Objects.equals(current.getContractId(), contractId)) {
                throw exception(INVALID_STATE);
            }
            businessGuard.version(request.getLockVersion(), current.getLockVersion());
        } else {
            InvoiceDO existing = invoiceMapper.selectByRequestKey(request.getRequestKey());
            if (existing != null) {
                if (!Objects.equals(existing.getContractId(), contractId)
                        || !"draft".equals(existing.getStatus()) && !"issued".equals(existing.getStatus()) || existing.getAmount().compareTo(request.getAmount()) != 0) {
                    throw exception(IDEMPOTENCY_CONFLICT);
                }
                return existing.getId();
            }
        }
        businessGuard.attachments(request.getAttachmentFileIds(), current == null ? null : current.getAttachmentFileIds());
        Long excluded = current == null ? null : current.getId();
        Map<Long, BigDecimal> available = planCapacity(contractId, excluded);
        checkContractCapacity(contract, excluded, request.getAmount());
        List<InvoiceSaveReqVO.Allocation> requested = request.getAllocations();
        if ((requested == null || requested.isEmpty()) && observedPlan != null) {
            requested = List.of(new InvoiceSaveReqVO.Allocation(observedPlan.getId(), request.getAmount()));
        }
        Map<Long, BigDecimal> allocations = distribute(request.getAmount(), available, requested);
        Long legacyPlanId = allocations.size() == 1 ? allocations.keySet().iterator().next() : null;
        Long buyerId = request.getBuyerPartyId() != null ? request.getBuyerPartyId()
                : observedPlan == null ? null : observedPlan.getPayerPartyId();
        if (current == null) {
            InvoiceDO invoice = InvoiceDO.builder()
                    .opportunityId(contract.getOpportunityId()).contractId(contract.getId()).receivablePlanId(legacyPlanId)
                    .code(request.getCode() == null || request.getCode().isBlank() ? nextCode() : request.getCode().trim())
                    .requestKey(request.getRequestKey()).invoiceType(request.getInvoiceType())
                    .buyerPartyId(buyerId)
                    .amount(request.getAmount()).taxRate(request.getTaxRate()).currency("CNY").status("draft")
                    .ownerUserId(request.getOwnerUserId()).attachmentFileIds(request.getAttachmentFileIds())
                    .remark(request.getRemark()).lockVersion(0).build();
            try {
                invoiceMapper.insert(invoice);
            } catch (DuplicateKeyException error) {
                throw exception(DUPLICATE_BUSINESS_KEY);
            }
            writeAllocations(invoice.getId(), contractId, allocations, false);
            businessGuard.record(contract.getOpportunityId(), "invoice", invoice.getId(), "create", null,
                    Map.of("amount", invoice.getAmount()), "登记待开票");
            return invoice.getId();
        }
        int version = current.getLockVersion();
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, current.getId()).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getInvoiceType, request.getInvoiceType())
                .set(InvoiceDO::getBuyerPartyId, buyerId)
                .set(InvoiceDO::getReceivablePlanId, legacyPlanId)
                .set(InvoiceDO::getAmount, request.getAmount()).set(InvoiceDO::getTaxRate, request.getTaxRate())
                .set(InvoiceDO::getOwnerUserId, request.getOwnerUserId())
                .set(InvoiceDO::getAttachmentFileIds, request.getAttachmentFileIds())
                .set(InvoiceDO::getRemark, request.getRemark()).set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        jdbcTemplate.update("UPDATE channel_invoice_allocation SET status='void' WHERE invoice_id=? AND tenant_id=?",
                current.getId(), ChannelTenantContext.tenantId());
        writeAllocations(current.getId(), contractId, allocations, false);
        businessGuard.record(contract.getOpportunityId(), "invoice", current.getId(), "update",
                Map.of("amount", current.getAmount()), Map.of("amount", request.getAmount()), "修改待开票");
        return current.getId();
    }

    /** 登记发票已开具：填写发票号码与开票日期，内容随即冻结 */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void issue(InvoiceIssueReqVO request) {
        businessGuard.requirePermission("channel:invoice:issue");
        businessGuard.requirePermission("channel:finance:contract");
        InvoiceDO observed = require(request.getId());
        ContractDO contract = lockContract(observed.getContractId());
        lockActivePlans(contract.getId());
        InvoiceDO current = invoiceMapper.selectForUpdate(observed.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!"draft".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (!Set.of("signed", "terminated").contains(contract.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.getIssuedDate() != null && request.getIssuedDate().isAfter(LocalDate.now())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "开票日期不能晚于今天");
        }
        // R2-10：开票日允许为空——Excel / 财务指令导入时原表没记开票日的，置空后前端显示「原表未记录」，
        // 不再用导入当天冒充开票日（否则老账「距开票天」永远从导入日出算、显示成 0 天）。
        LocalDate issuedDate = request.getIssuedDate();
        // 四期（B-2）：库上没有发票号唯一键，服务层先把「正常发票号」按租户加锁，
        // 再查是否已被其他有效发票占用；占位值（原表未记录等）允许重复。
        String invoiceNo = request.getInvoiceNo().trim();
        lockInvoiceNo(null, invoiceNo);
        String files = request.getAttachmentFileIds() == null ? current.getAttachmentFileIds() : request.getAttachmentFileIds();
        businessGuard.attachments(files, current.getAttachmentFileIds());
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, current.getId()).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getStatus, "issued").set(InvoiceDO::getInvoiceNo, invoiceNo)
                .set(InvoiceDO::getIssuedDate, issuedDate).set(InvoiceDO::getAttachmentFileIds, files)
                .set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        log.info("[issue][开票({}) 合同({}) 金额({}) 发票号({})]", current.getId(), contract.getId(), current.getAmount(), request.getInvoiceNo());
        businessGuard.record(contract.getOpportunityId(), "invoice", current.getId(), "issue",
                Map.of("status", "draft"), Map.of("status", "issued", "invoiceNo", request.getInvoiceNo(), "amount", current.getAmount()),
                "登记已开票");
    }

    /** 补录/修正发票号（仅已开票；用于导入补登的「原表未记录」） */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void updateInvoiceNo(Long id, Integer lockVersion, String invoiceNo) {
        businessGuard.requirePermission("channel:invoice:update");
        businessGuard.requirePermission("channel:finance:contract");
        if (StrUtil.isBlank(invoiceNo)) {
            throw exception(INVALID_CONFIGURATION);
        }
        InvoiceDO observed = require(id);
        ContractDO contract = lockContract(observed.getContractId());
        // 四期（B-16）：开票相关写操作统一在锁内改发票号。先锁计划再锁发票（与开票/作废一致），
        // 锁内再读状态，避免与并发开票在额度校验上互相插队。
        lockActivePlans(contract.getId());
        InvoiceDO current = invoiceMapper.selectForUpdate(id);
        if (!"issued".equals(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        int version = businessGuard.version(lockVersion, current.getLockVersion());
        // 四期（B-2）：补录/修正发票号同样要过唯一性校验，否则补录就能绕开发票时的检查
        lockInvoiceNo(id, invoiceNo.trim());
        if (invoiceMapper.update(null, new LambdaUpdateWrapper<InvoiceDO>()
                .eq(InvoiceDO::getId, id).eq(InvoiceDO::getLockVersion, version)
                .set(InvoiceDO::getInvoiceNo, invoiceNo.trim()).set(InvoiceDO::getLockVersion, version + 1)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(contract.getOpportunityId(), "invoice", id, "update-invoice-no",
                Map.of("invoiceNo", String.valueOf(current.getInvoiceNo())), Map.of("invoiceNo", invoiceNo.trim()), "补录发票号");
    }

    /** 作废或红冲：保留记录与原因，释放该期应收的可开票额度 */
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public void voidInvoice(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:invoice:void");
        businessGuard.requirePermission("channel:finance:contract");
        InvoiceDO observed = require(request.getId());
        ContractDO contract = lockContract(observed.getContractId());
        lockActivePlans(contract.getId());
        InvoiceDO current = invoiceMapper.selectForUpdate(observed.getId());
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (!Set.of("draft", "issued").contains(current.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if ("issued".equals(current.getStatus())) {
            // R2-10：无开票日的已开票发票（导入「原表未记录」）不能直接作废，按「非当月」处理，走红冲提示
            boolean sameMonth = current.getIssuedDate() != null
                    && YearMonth.from(current.getIssuedDate()).equals(YearMonth.now());
            if (!sameMonth || !redOffsets(current.getId()).isEmpty()) {
                throw new com.company.sales.framework.common.exception.ServiceException(INVALID_STATE.getCode(),
                        current.getIssuedDate() == null ? "该发票开票日期原表未记录，请通过红字冲销处理" : "请通过红字冲销处理该发票");
            }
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
        jdbcTemplate.update("UPDATE channel_invoice_allocation SET status='void' WHERE invoice_id=? AND tenant_id=?",
                current.getId(), ChannelTenantContext.tenantId());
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

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long redOffset(InvoiceRedOffsetReqVO request) {
        businessGuard.requirePermission("channel:invoice:void");
        businessGuard.requirePermission("channel:finance:contract");
        InvoiceDO observed = require(request.invoiceId());
        ContractDO contract = lockContract(observed.getContractId());
        lockActivePlans(contract.getId());
        InvoiceDO original = invoiceMapper.selectForUpdate(observed.getId());
        // R2-10：原蓝票可能没有开票日（原表未记录）；有日期时才校验红票日期不早于它，无日期则跳过该比较
        if (original == null || !"issued".equals(original.getStatus())) {
            throw exception(INVALID_STATE);
        }
        if (request.issuedDate().isAfter(LocalDate.now())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_STATE.getCode(), "红冲日期不能晚于今天");
        }
        if (original.getIssuedDate() != null && request.issuedDate().isBefore(original.getIssuedDate())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_STATE.getCode(), "红冲日期不能早于原发票的开票日期");
        }
        businessGuard.amount(request.amount(), true);
        // 四期（B-2）：红字发票号同样适用「同一租户内正常发票号唯一」；
        // 原蓝票自己的号允许被红票继承（补录蓝票后才能改成红票号），与别的有效发票撞号则拒绝。
        lockInvoiceNo(original.getId(), request.invoiceNo().trim());
        InvoiceDO duplicate = invoiceMapper.selectByRequestKey(request.requestKey());
        if (duplicate != null) {
            if (!Objects.equals(duplicate.getRedOfInvoiceId(), original.getId())
                    || duplicate.getAmount().compareTo(request.amount()) != 0
                    || !Objects.equals(duplicate.getInvoiceNo(), request.invoiceNo().trim())) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return duplicate.getId();
        }

        Map<Long, BigDecimal> remaining = new LinkedHashMap<>();
        jdbcTemplate.queryForList("SELECT a.receivable_plan_id, a.amount FROM channel_invoice_allocation a"
                        + " JOIN channel_receivable_plan p ON p.id=a.receivable_plan_id AND p.tenant_id=a.tenant_id"
                        + " WHERE a.invoice_id=? AND a.tenant_id=? AND a.deleted=0 AND a.status='active'"
                        + " ORDER BY p.installment_no DESC, p.id DESC", original.getId(), ChannelTenantContext.tenantId())
                .forEach(row -> remaining.put(((Number) row.get("receivable_plan_id")).longValue(), (BigDecimal) row.get("amount")));
        Map<Long, BigDecimal> offsets = redOffsets(original.getId());
        offsets.forEach((planId, amount) -> remaining.computeIfPresent(planId, (key, balance) -> balance.add(amount)));
        Map<Long, BigDecimal> allocations = distribute(request.amount(), remaining, request.allocations());
        InvoiceDO red = InvoiceDO.builder().opportunityId(contract.getOpportunityId()).contractId(contract.getId())
                .redOfInvoiceId(original.getId()).code(nextCode()).requestKey(request.requestKey()).invoiceNo(request.invoiceNo().trim())
                .invoiceType(original.getInvoiceType()).buyerPartyId(original.getBuyerPartyId()).amount(request.amount())
                .taxRate(original.getTaxRate()).currency("CNY").issuedDate(request.issuedDate()).status("red_offset")
                .voidReason(request.reason()).ownerUserId(businessGuard.actor()).lockVersion(0).build();
        try {
            invoiceMapper.insert(red);
        } catch (org.springframework.dao.DuplicateKeyException duplicateKey) {
            // 四期（B-3）：并发提交同一 requestKey 时后到的那笔会撞唯一键，
            // 原来直接 500。按幂等返回已存在的那张红票。
            InvoiceDO concurrent = invoiceMapper.selectByRequestKey(request.requestKey());
            if (concurrent == null) {
                throw exception(DUPLICATE_BUSINESS_KEY);
            }
            if (!Objects.equals(concurrent.getRedOfInvoiceId(), original.getId())
                    || concurrent.getAmount().compareTo(request.amount()) != 0) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return concurrent.getId();
        }
        writeAllocations(red.getId(), contract.getId(), allocations, true);
        businessGuard.record(contract.getOpportunityId(), "invoice", red.getId(), "red_offset", null,
                Map.of("originalInvoiceId", original.getId(), "amount", red.getAmount()), "登记红字冲销");
        return red.getId();
    }

    public List<InvoiceSaveReqVO.Allocation> allocations(Long invoiceId) {
        businessGuard.requirePermission("channel:invoice:query");
        businessGuard.requirePermission("channel:finance:contract");
        require(invoiceId);
        return jdbcTemplate.query("SELECT receivable_plan_id,amount FROM channel_invoice_allocation"
                        + " WHERE tenant_id=? AND invoice_id=? AND status='active' AND deleted=0 ORDER BY id",
                (row, index) -> new InvoiceSaveReqVO.Allocation(row.getLong(1), row.getBigDecimal(2)),
                ChannelTenantContext.tenantId(), invoiceId);
    }

    private Map<Long, BigDecimal> redOffsets(Long originalId) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        jdbcTemplate.queryForList("SELECT a.receivable_plan_id,SUM(a.amount) amount FROM channel_invoice_allocation a"
                        + " JOIN channel_invoice i ON i.id=a.invoice_id AND i.tenant_id=a.tenant_id"
                        + " WHERE i.red_of_invoice_id=? AND i.tenant_id=? AND i.deleted=0 AND i.status='red_offset'"
                        + " AND a.deleted=0 AND a.status='active' GROUP BY a.receivable_plan_id",
                originalId, ChannelTenantContext.tenantId()).forEach(row ->
                        result.put(((Number) row.get("receivable_plan_id")).longValue(), (BigDecimal) row.get("amount")));
        return result;
    }

    private void lockActivePlans(Long contractId) {
        jdbcTemplate.queryForList("SELECT id FROM channel_receivable_plan WHERE contract_id=? AND tenant_id=?"
                        + " AND deleted=0 AND status='active' ORDER BY installment_no,id FOR UPDATE",
                Long.class, contractId, ChannelTenantContext.tenantId());
    }

    /**
     * 四期（B-2）：发票号唯一性校验（服务层实现，不改库结构）。
     *
     * <p>库上只有 code / request_key 的唯一键，没有发票号唯一键；历史导入和指令池还会把发票号填成
     * 「原表未记录」。这里按业务口径保证：同一租户内，**非作废、非草稿的有效发票**（issued / red_offset）
     * 的**正常发票号**互不重复；空号与占位值没有业务含义，允许重复，不因此拒绝正常业务。
     *
     * <p>并发用加锁实现：先锁住该号码对应的业务锁行——取 channel_receivable_plan 的**空结果集**
     * （id=-1，永远不存在）并 FOR UPDATE。InnoDB 对全表唯一物理位置（supremum 伪记录）加 next-key 锁，
     * 同一租户的发票号写入会在这一行上排队，加锁顺序也总是排在商机/合同/计划之后，不会死锁。
     * 锁拿到后再查该号码是否已被别的有效发票占用。
     *
     * @param excludedId 允许自己持有该号的那张发票（补录/修正时传自己）；新开发票传 null
     */
    private void lockInvoiceNo(Long excludedId, String invoiceNo) {
        if (isPlaceholderInvoiceNo(invoiceNo)) {
            return;
        }
        String number = invoiceNo.trim();
        jdbcTemplate.queryForList("SELECT id FROM channel_receivable_plan WHERE id=-1 AND tenant_id=? FOR UPDATE",
                Long.class, ChannelTenantContext.tenantId());
        Long occupied = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_invoice"
                        + " WHERE tenant_id=? AND deleted=0 AND status IN ('issued','red_offset')"
                        + " AND invoice_no IS NOT NULL AND TRIM(invoice_no)=? AND (? IS NULL OR id<>?)"
                        // 四期（B-2）：同一张发票被多张红票冲销时，红票沿用它的发票号是正常业务，不算撞号；
                        // 真正冲突的是「发散给另一张无关发票」。
                        + " AND (red_of_invoice_id IS NULL OR ? IS NULL OR red_of_invoice_id<>?)",
                Long.class, ChannelTenantContext.tenantId(), number, excludedId, excludedId, excludedId, excludedId);
        if (occupied != null && occupied > 0) {
            throw new ServiceException(INVALID_STATE.getCode(),
                    "发票号「" + number + "」已被另一张有效发票使用，请核对后重新填写");
        }
    }

    private static boolean isPlaceholderInvoiceNo(String invoiceNo) {
        if (invoiceNo == null || invoiceNo.isBlank()) {
            return true;
        }
        String normalized = invoiceNo.trim();
        return PLACEHOLDER_INVOICE_NOS.stream().anyMatch(placeholder -> placeholder.equalsIgnoreCase(normalized));
    }

    private Map<Long, BigDecimal> planCapacity(Long contractId, Long excluded) {
        Map<Long, BigDecimal> result = new LinkedHashMap<>();
        jdbcTemplate.queryForList("SELECT p.id, p.amount - COALESCE((SELECT SUM(a.amount)"
                        + " FROM channel_invoice_allocation a JOIN channel_invoice i ON i.id=a.invoice_id AND i.tenant_id=a.tenant_id"
                        + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.status='active' AND a.deleted=0"
                        + " AND i.deleted=0 AND i.status IN ('draft','issued','red_offset') AND (? IS NULL OR i.id<>?)),0) remaining"
                        + " FROM channel_receivable_plan p WHERE p.contract_id=? AND p.tenant_id=? AND p.status='active' AND p.deleted=0"
                        + " ORDER BY p.installment_no,p.id", excluded, excluded, contractId, ChannelTenantContext.tenantId())
                .forEach(row -> result.put(((Number) row.get("id")).longValue(), (BigDecimal) row.get("remaining")));
        return result;
    }

    private void checkContractCapacity(ContractDO contract, Long excluded, BigDecimal amount) {
        BigDecimal limit = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        BigDecimal occupied = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(IF(status='red_offset',-amount,amount)),0)"
                        + " FROM channel_invoice WHERE contract_id=? AND tenant_id=? AND deleted=0"
                        + " AND status IN ('draft','issued','red_offset') AND (? IS NULL OR id<>?)",
                BigDecimal.class, contract.getId(), ChannelTenantContext.tenantId(), excluded, excluded);
        if (limit == null || occupied.add(amount).compareTo(limit) > 0) {
            throw exception(INVOICE_EXCEEDS_PLAN);
        }
    }

    private Map<Long, BigDecimal> distribute(BigDecimal amount, Map<Long, BigDecimal> capacity,
                                            List<InvoiceSaveReqVO.Allocation> requested) {
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        BigDecimal undistributed = amount;
        if (requested == null || requested.isEmpty()) {
            for (var entry : capacity.entrySet()) {
                BigDecimal share = entry.getValue().min(undistributed);
                if (share.signum() > 0) {
                    allocations.put(entry.getKey(), share);
                    undistributed = undistributed.subtract(share);
                }
                if (undistributed.signum() == 0) {
                    break;
                }
            }
        } else {
            for (var item : requested) {
                businessGuard.amount(item.amount(), true);
                BigDecimal total = allocations.merge(item.receivablePlanId(), item.amount(), BigDecimal::add);
                if (total.compareTo(capacity.getOrDefault(item.receivablePlanId(), BigDecimal.ZERO)) > 0) {
                    throw exception(INVOICE_EXCEEDS_PLAN);
                }
                undistributed = undistributed.subtract(item.amount());
            }
        }
        if (undistributed.signum() != 0) {
            throw exception(INVOICE_EXCEEDS_PLAN);
        }
        return allocations;
    }

    private void writeAllocations(Long invoiceId, Long contractId, Map<Long, BigDecimal> allocations, boolean red) {
        String actor = businessGuard.actor().toString();
        List<Object[]> args = new ArrayList<>();
        allocations.forEach((planId, amount) -> args.add(new Object[]{invoiceId, contractId, planId,
                red ? amount.negate() : amount, actor, actor, ChannelTenantContext.tenantId()}));
        jdbcTemplate.batchUpdate("INSERT INTO channel_invoice_allocation (invoice_id,contract_id,receivable_plan_id,amount,creator,updater,tenant_id)"
                + " VALUES(?,?,?,?,?,?,?) AS incoming ON DUPLICATE KEY UPDATE amount=incoming.amount,status='active',updater=incoming.updater", args);
    }

    private String nextCode() {
        return "INV" + UUID.randomUUID().toString().replace("-", "");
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
        return lockContract(id, false);
    }

    private ContractDO lockContract(Long id, boolean allowDraft) {
        ContractDO observed = contractMapper.selectById(id);
        if (observed == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        businessGuard.lockOpportunityForFinance(observed.getOpportunityId(), allowDraft);
        ContractDO current = contractMapper.selectForUpdate(id);
        if (current == null) {
            throw exception(CONTRACT_NOT_EXISTS);
        }
        return current;
    }
}
