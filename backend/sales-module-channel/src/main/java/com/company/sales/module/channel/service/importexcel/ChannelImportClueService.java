package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportClueAdoptReqVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportClueRespVO;
import com.company.sales.module.channel.controller.admin.receivableplan.vo.ReceivablePlanSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.contract.ContractDO;
import com.company.sales.module.channel.dal.dataobject.importclue.ImportClueDO;
import com.company.sales.module.channel.dal.dataobject.receivableplan.ReceivablePlanDO;
import com.company.sales.module.channel.dal.mysql.importclue.ImportClueMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.contract.ContractService;
import com.company.sales.module.channel.service.debt.ChannelDebtPromiseService;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import com.company.sales.module.channel.service.receivableplan.ReceivablePlanService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE;

/**
 * 备注线索：保存、建议、采纳。
 *
 * <p>导入时把备注里认出的扣点、年费、付款条款、欠款说法、还款说法存成待确认线索；
 * 采纳时统一调用现有服务（通道费、按年合同、应收计划、还款承诺），权限与校验沿用各服务自己的。
 */
@Service
public class ChannelImportClueService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final BigDecimal CLOSE_AMOUNT = new BigDecimal("1000");
    private static final BigDecimal CLOSE_RATIO = new BigDecimal("0.01");

    @Resource private ImportClueMapper clueMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDebtService debtService;
    @Resource private ContractService contractService;
    @Resource private ReceivablePlanService receivablePlanService;
    @Resource private ChannelDebtPromiseService promiseService;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 一条线索的采纳建议（不写业务数据） */
    public static class Advice {
        String suggestion;
        boolean adoptable;
        String blocker;
        BigDecimal amount;
        LocalDate targetDate;
        BigDecimal rate;
    }

    /** 采纳结果 */
    public static class AdoptResult {
        String result;
        Advice advice;
    }

    // ============================== 保存 ==============================

    /**
     * 导入时保存线索（与本行同一个事务）：按「商机 + md5(类型|原文)」去重，已存在就跳过，
     * 已采纳/已忽略的保持原状态。返回与入参顺序一致的线索记录（含 id）。
     */
    public List<ImportClueDO> saveFromImport(Long opportunityId, List<RemarkTimeline.Clue> clues) {
        List<ImportClueDO> result = new ArrayList<>();
        for (RemarkTimeline.Clue clue : clues) {
            String hash = SecureUtil.md5(clue.type + "|" + clue.text);
            ImportClueDO existing = clueMapper.selectByUnique(opportunityId, hash);
            if (existing != null) {
                result.add(existing);
                continue;
            }
            ImportClueDO clueDO = ImportClueDO.builder()
                    .opportunityId(opportunityId).clueType(clue.type).clueText(clue.text)
                    .textHash(hash).clueDate(clue.date).clueValue(clue.value)
                    .status("pending").build();
            clueMapper.insert(clueDO);
            result.add(clueDO);
        }
        return result;
    }

    // ============================== 查询 ==============================

    /** 批量算建议：导入完成后统一算一次（共用一份欠款明细），避免逐条线索重复算欠款 */
    public Map<Long, Advice> adviceFor(List<ImportClueDO> clues) {
        return debtService.withProjectCache(() -> {
            Map<Long, DebtProjectRespVO> projects = projectMap();
            Map<Long, Advice> result = new HashMap<>();
            for (ImportClueDO clue : clues) {
                result.put(clue.getId(), advice(clue, projects.get(clue.getOpportunityId())));
            }
            return result;
        });
    }

    /** 列表：待确认 → 已采纳 → 已忽略、日期倒序，最多 500 条（可见性由数据权限规则保证） */
    public List<ImportClueRespVO> list(Long opportunityId, String status) {
        return debtService.withProjectCache(() -> {
            Map<Long, DebtProjectRespVO> projects = projectMap();
            List<ImportClueRespVO> result = new ArrayList<>();
            for (ImportClueDO clue : clueMapper.selectVisibleList(status, opportunityId)) {
                result.add(vo(clue, advice(clue, projects.get(clue.getOpportunityId()))));
            }
            return result;
        });
    }

    /** 单个商机的待确认线索条数（商机列表用） */
    public Map<Long, Integer> pendingCount(List<Long> opportunityIds) {
        Map<Long, Integer> result = new HashMap<>();
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            return result;
        }
        // R5-08：看板会把「全部可见商机」一次传进来（可能上千个），单个 IN 列表过长会被驱动/服务端截断，
        // 这里按每 500 个分块查询再合并，保证条数统计不丢行。
        int chunk = 500;
        for (int from = 0; from < opportunityIds.size(); from += chunk) {
            List<Long> slice = opportunityIds.subList(from, Math.min(opportunityIds.size(), from + chunk));
            List<Object> args = new ArrayList<>();
            args.add(ChannelTenantContext.tenantId());
            args.addAll(slice);
            for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT opportunity_id, COUNT(*) c FROM channel_import_clue"
                    + " WHERE tenant_id=? AND deleted=0 AND status='pending' AND opportunity_id IN (" + placeholders(slice.size()) + ")"
                    + " GROUP BY opportunity_id", args.toArray())) {
                result.put(((Number) row.get("opportunity_id")).longValue(), ((Number) row.get("c")).intValue());
            }
        }
        return result;
    }

    // ============================== 采纳 / 忽略 / 恢复 ==============================

    @Transactional(rollbackFor = Exception.class)
    public String adopt(ImportClueAdoptReqVO request) {
        ImportClueDO observed = require(request.getId());
        businessGuard.requireOpportunity(observed.getOpportunityId(), true);
        return debtService.withProjectCache(() -> {
            ImportClueDO clue = clueMapper.selectForUpdate(request.getId());
            if (!"pending".equals(clue.getStatus())) {
                throw exception(INVALID_STATE);
            }
            DebtProjectRespVO project = projectMap().get(clue.getOpportunityId());
            Advice advice = advice(clue, project);
            if (!advice.adoptable) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), advice.blocker);
            }
            BigDecimal rate = request.getRate() != null ? request.getRate() : advice.rate;
            BigDecimal amount = request.getAmount();
            // 改了费率但没填金额时按新费率重算：扣点金额 = 约定价 × 费率%
            if (amount == null && "fee_points".equals(clue.getClueType()) && rate != null
                    && project != null && project.getAgreedPrice() != null) {
                amount = project.getAgreedPrice().multiply(rate).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            }
            if (amount == null) {
                amount = advice.amount;
            }
            LocalDate targetDate = request.getTargetDate() != null ? request.getTargetDate() : advice.targetDate;
            String result = switch (clue.getClueType()) {
                case "fee_points" -> adoptFee(clue, project, amount, targetDate, rate);
                case "annual_fee" -> adoptAnnual(clue, amount, targetDate);
                case "payment_terms" -> adoptTerms(clue, targetDate);
                case "debt_promise" -> adoptPromise(clue, project, amount, targetDate);
                case "debt_hint" -> advice.suggestion;
                default -> throw exception(INVALID_CONFIGURATION);
            };
            ImportClueDO update = new ImportClueDO();
            update.setId(clue.getId());
            update.setStatus("adopted");
            update.setResult(StrUtil.maxLength(result, 490));
            clueMapper.updateById(update);
            businessGuard.record(clue.getOpportunityId(), "import_clue", clue.getId(), "adopt", null,
                    Map.of("type", clue.getClueType()), "采纳备注线索：" + StrUtil.maxLength(result, 200));
            return result;
        });
    }

    @Transactional(rollbackFor = Exception.class)
    public void ignore(Long id) {
        changeStatus(id, "ignored", "pending");
    }

    @Transactional(rollbackFor = Exception.class)
    public void reopen(Long id) {
        changeStatus(id, "pending", "ignored");
    }

    private void changeStatus(Long id, String to, String from) {
        ImportClueDO observed = require(id);
        businessGuard.requireOpportunity(observed.getOpportunityId(), true);
        ImportClueDO clue = clueMapper.selectForUpdate(id);
        if (!from.equals(clue.getStatus())) {
            throw exception(INVALID_STATE);
        }
        ImportClueDO update = new ImportClueDO();
        update.setId(clue.getId());
        update.setStatus(to);
        clueMapper.updateById(update);
        businessGuard.record(clue.getOpportunityId(), "import_clue", clue.getId(),
                "ignored".equals(to) ? "ignore" : "reopen", null, null,
                "ignored".equals(to) ? "忽略备注线索" : "恢复备注线索");
    }

    // ============================== 建议 ==============================

    private ImportClueRespVO vo(ImportClueDO clue, Advice advice) {
        ImportClueRespVO vo = new ImportClueRespVO();
        vo.setId(clue.getId());
        vo.setOpportunityId(clue.getOpportunityId());
        vo.setType(clue.getClueType());
        vo.setText(clue.getClueText());
        vo.setDate(clue.getClueDate());
        vo.setStatus(clue.getStatus());
        vo.setResult(clue.getResult());
        vo.setSuggestion(advice.suggestion);
        vo.setAdoptable(advice.adoptable);
        vo.setBlocker(advice.blocker);
        vo.setAmount(advice.amount);
        vo.setTargetDate(advice.targetDate);
        vo.setRate(advice.rate);
        return vo;
    }

    private Advice advice(ImportClueDO clue, DebtProjectRespVO project) {
        return switch (clue.getClueType()) {
            case "fee_points" -> feeAdvice(clue, project);
            case "annual_fee" -> annualAdvice(clue);
            case "payment_terms" -> termsAdvice(clue);
            case "debt_promise" -> promiseAdvice(clue);
            case "debt_hint" -> debtAdvice(clue, project);
            default -> new Advice();
        };
    }

    private Advice feeAdvice(ImportClueDO clue, DebtProjectRespVO project) {
        Advice advice = new Advice();
        BigDecimal points = clue.getClueValue();
        advice.rate = points;
        BigDecimal agreed = project == null ? null : project.getAgreedPrice();
        Long channel = collectionPartyId(project);
        if (agreed == null) {
            advice.blocker = "没有约定价，无法按点数计算通道费";
        } else if (channel == null) {
            advice.blocker = "既没有回款通道也没有主渠道";
        } else {
            advice.adoptable = true;
            if (points != null) {
                advice.amount = agreed.multiply(points).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            }
        }
        StringBuilder text = new StringBuilder("登记通道费（回款时扣");
        if (points != null) {
            text.append("，费率 ").append(points.stripTrailingZeros().toPlainString()).append("%");
        }
        if (advice.amount != null) {
            text.append("，约 ").append(money(advice.amount));
        }
        text.append("）");
        BigDecimal existing = existingFee(clue.getOpportunityId());
        if (existing.signum() > 0) {
            text.append("；已登记过通道费 ").append(money(existing));
        }
        advice.suggestion = text.toString();
        return advice;
    }

    private Advice annualAdvice(ImportClueDO clue) {
        Advice advice = new Advice();
        advice.amount = RemarkTimeline.amount(clue.getClueText());
        ContractDO contract = signedOwnContract(clue.getOpportunityId());
        if (contract == null) {
            advice.blocker = "没有已签的本方合同";
        } else if (Boolean.TRUE.equals(contract.getAnnual())) {
            advice.blocker = "合同已经是按年";
        } else {
            advice.adoptable = true;
            advice.targetDate = annualEndDate(contract);
        }
        advice.suggestion = "设为按年合同"
                + (advice.amount == null ? "（没认出年费，请填写）" : "，年费 " + money(advice.amount))
                + (advice.targetDate == null ? "" : "，到期日 " + advice.targetDate);
        return advice;
    }

    private Advice termsAdvice(ImportClueDO clue) {
        Advice advice = new Advice();
        List<RemarkTimeline.Share> shares = RemarkTimeline.paymentShares(clue.getClueText());
        ContractDO contract = signedOwnContract(clue.getOpportunityId());
        BigDecimal total = BigDecimal.ZERO;
        for (RemarkTimeline.Share share : shares) {
            total = total.add(share.percent);
        }
        if (shares.isEmpty()) {
            advice.blocker = "没认出百分比，请在合同里手动补分期";
        } else if (total.compareTo(HUNDRED) > 0) {
            advice.blocker = "比例合计超过 100%，请在合同里手动补分期";
        } else if (contract == null) {
            advice.blocker = "没有已签的本方合同";
        } else {
            List<ReceivablePlanDO> plans = activePlans(contract.getId());
            if (plans.size() >= 2) {
                advice.blocker = "已有 2 期及以上计划，请在合同里手动补分期";
            } else if (plans.size() == 1 && (hasInvoice(plans.get(0).getId()) || hasAllocation(plans.get(0).getId()))) {
                advice.blocker = "唯一的那期已经开过票或收过款，请在合同里手动补分期";
            } else {
                advice.adoptable = true;
            }
        }
        List<String> names = new ArrayList<>();
        for (RemarkTimeline.Share share : shares) {
            names.add(share.name + " " + share.percent.stripTrailingZeros().toPlainString() + "%");
        }
        advice.suggestion = shares.isEmpty() ? "把应收计划拆成分期" : "把应收计划拆成 " + shares.size() + " 期：" + String.join("、", names);
        return advice;
    }

    private Advice promiseAdvice(ImportClueDO clue) {
        Advice advice = new Advice();
        advice.amount = RemarkTimeline.amount(clue.getClueText());
        advice.targetDate = RemarkTimeline.promiseDate(clue.getClueText(), clue.getClueDate());
        if (advice.targetDate == null) {
            advice.blocker = "认不出还款日期";
        } else {
            advice.adoptable = true;
        }
        boolean expired = advice.targetDate != null && advice.targetDate.isBefore(LocalDate.now());
        advice.suggestion = "登记还款承诺"
                + (advice.amount == null ? "" : "，金额 " + money(advice.amount))
                + (advice.targetDate == null ? "" : "，到期日 " + advice.targetDate)
                + (expired ? "（已过期，记下来可算兑现率）" : "");
        return advice;
    }

    private Advice debtAdvice(ImportClueDO clue, DebtProjectRespVO project) {
        Advice advice = new Advice();
        BigDecimal said = RemarkTimeline.amount(clue.getClueText());
        advice.amount = said;
        if (said == null) {
            advice.blocker = "没认出金额";
            return advice;
        }
        advice.adoptable = true;
        advice.suggestion = compare(said, owed(project),
                project == null || project.getChannelPartyId() == null ? null
                        : debtService.summaryAsSystem(project.getChannelPartyId()).getOutstandingAmount());
        return advice;
    }

    // ============================== 采纳实现 ==============================

    private String adoptFee(ImportClueDO clue, DebtProjectRespVO project, BigDecimal amount, LocalDate date, BigDecimal rate) {
        CollectionFeeSaveReqVO fee = new CollectionFeeSaveReqVO();
        fee.setOpportunityId(clue.getOpportunityId());
        fee.setCollectionPartyId(collectionPartyId(project));
        fee.setDeductMode("receipt");
        fee.setRate(rate);
        fee.setBaseAmount(project == null ? null : project.getAgreedPrice());
        fee.setAmount(amount);
        fee.setOccurredDate(date != null ? date : clue.getClueDate());
        fee.setSource(StrUtil.maxLength(clue.getClueText(), 990));
        fee.setRequestKey("clue-" + clue.getId());
        debtService.createFee(fee);
        return "已登记通道费（回款时扣）" + (amount == null ? "" : "，金额 " + money(amount));
    }

    private String adoptAnnual(ImportClueDO clue, BigDecimal amount, LocalDate endDate) {
        ContractDO contract = signedOwnContract(clue.getOpportunityId());
        contractService.updateAnnual(contract.getId(), true, amount, endDate);
        return "已把本方合同设为按年" + (amount == null ? "" : "，年费 " + money(amount))
                + (endDate == null ? "" : "，到期日 " + endDate);
    }

    private String adoptTerms(ImportClueDO clue, LocalDate ignored) {
        ContractDO contract = signedOwnContract(clue.getOpportunityId());
        List<RemarkTimeline.Share> shares = RemarkTimeline.paymentShares(clue.getClueText());
        List<ReceivablePlanDO> plans = activePlans(contract.getId());
        ReceivablePlanDO first = plans.isEmpty() ? null : plans.get(0);
        // 里程碑触发的分期要挂到项目的终验里程碑，否则会被校验拒（「拆分期」一直报错的根因）
        Long finalMilestoneId = finalMilestoneId(contract.getId());
        BigDecimal effective = businessGuard.effectiveAmount(contract.getId(), contract.getAmount());
        BigDecimal allocated = BigDecimal.ZERO;
        for (int index = 0; index < shares.size(); index++) {
            RemarkTimeline.Share share = shares.get(index);
            BigDecimal shareAmount = index == shares.size() - 1
                    ? effective.subtract(allocated)
                    : effective.multiply(share.percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
            allocated = allocated.add(shareAmount);
            boolean signed = isSignedPeriod(share.name);
            ReceivablePlanSaveReqVO plan = new ReceivablePlanSaveReqVO();
            plan.setContractId(contract.getId());
            plan.setInstallmentNo(index + 1);
            plan.setName(StrUtil.maxLength(share.name, 190));
            plan.setPayerPartyId(first == null ? null : first.getPayerPartyId());
            plan.setAmount(shareAmount);
            plan.setCurrency("CNY");
            if (signed) {
                plan.setTriggerType("date");
                plan.setDueDate(contract.getSignedDate() != null ? contract.getSignedDate() : clue.getClueDate());
            } else if (finalMilestoneId != null) {
                plan.setTriggerType("milestone");
                plan.setAcceptanceId(finalMilestoneId);
            } else {
                // 项目还没有里程碑：退回「合同签署后按账期」，至少是个合法触发
                plan.setTriggerType("signing");
            }
            plan.setTriggerDescription(StrUtil.maxLength(clue.getClueText(), 990));
            plan.setStatus("active");
            plan.setOwnerUserId(first != null && first.getOwnerUserId() != null ? first.getOwnerUserId() : businessGuard.actor());
            if (index == 0 && first != null) {
                // 重写第一期时，别把原来挂好的里程碑链接清掉
                if ("milestone".equals(plan.getTriggerType()) && plan.getAcceptanceId() == null) {
                    plan.setAcceptanceId(first.getAcceptanceId());
                }
                plan.setId(first.getId());
                plan.setLockVersion(first.getLockVersion());
                receivablePlanService.updateReceivablePlan(plan);
            } else {
                receivablePlanService.createReceivablePlan(plan);
            }
        }
        return "已把应收计划拆成 " + shares.size() + " 期";
    }

    /** 本合同所属项目的终验里程碑编号；项目还没有里程碑时返回 null */
    private Long finalMilestoneId(Long contractId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT a.id FROM channel_acceptance a"
                        + " JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id"
                        + " WHERE p.own_contract_id=? AND p.tenant_id=? AND p.deleted=0"
                        + " AND a.deleted=0 AND a.kind='final' ORDER BY a.sort_no, a.id LIMIT 1",
                Long.class, contractId, ChannelTenantContext.tenantId());
        return ids.isEmpty() ? null : ids.get(0);
    }

    private String adoptPromise(ImportClueDO clue, DebtProjectRespVO project, BigDecimal amount, LocalDate targetDate) {
        DebtPromiseSaveReqVO promise = new DebtPromiseSaveReqVO();
        promise.setChannelPartyId(project == null ? null : project.getChannelPartyId());
        promise.setAmount(amount);
        promise.setPromisedDate(targetDate);
        promise.setMadeDate(clue.getClueDate());
        promise.setSource(StrUtil.maxLength("项目「" + (project == null ? "" : project.getOpportunityName())
                + "」Excel 备注「" + clue.getClueText() + "」", 990));
        promise.setRequestKey("clue-" + clue.getId());
        promiseService.create(promise);
        return "已登记还款承诺" + (amount == null ? "" : "，金额 " + money(amount))
                + (targetDate == null ? "" : "，到期日 " + targetDate);
    }

    // ============================== 辅助 ==============================

    private ImportClueDO require(Long id) {
        ImportClueDO clue = id == null ? null : clueMapper.selectById(id);
        if (clue == null) {
            throw exception(INVALID_REFERENCE);
        }
        return clue;
    }

    private Map<Long, DebtProjectRespVO> projectMap() {
        Map<Long, DebtProjectRespVO> result = new HashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            result.put(project.getOpportunityId(), project);
        }
        return result;
    }

    private Long collectionPartyId(DebtProjectRespVO project) {
        if (project == null) {
            return null;
        }
        return project.getCollectionPartyId() != null ? project.getCollectionPartyId() : project.getChannelPartyId();
    }

    private ContractDO signedOwnContract(Long opportunityId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM channel_contract WHERE tenant_id=? AND deleted=0"
                + " AND opportunity_id=? AND kind='own' AND status IN ('signed','terminated') ORDER BY id LIMIT 1",
                Long.class, ChannelTenantContext.tenantId(), opportunityId);
        return ids.isEmpty() ? null : contractService.getContract(ids.get(0));
    }

    private List<ReceivablePlanDO> activePlans(Long contractId) {
        List<ReceivablePlanDO> result = new ArrayList<>();
        if (contractId == null) {
            return result;
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id, installment_no, payer_party_id, owner_user_id, amount, lock_version, acceptance_id"
                + " FROM channel_receivable_plan WHERE tenant_id=? AND deleted=0 AND status='active' AND contract_id=?"
                + " ORDER BY installment_no, id", ChannelTenantContext.tenantId(), contractId)) {
            ReceivablePlanDO plan = new ReceivablePlanDO();
            plan.setId(((Number) row.get("id")).longValue());
            plan.setPayerPartyId(row.get("payer_party_id") == null ? null : ((Number) row.get("payer_party_id")).longValue());
            plan.setOwnerUserId(row.get("owner_user_id") == null ? null : ((Number) row.get("owner_user_id")).longValue());
            plan.setAmount((BigDecimal) row.get("amount"));
            plan.setLockVersion((Integer) row.get("lock_version"));
            plan.setAcceptanceId(row.get("acceptance_id") == null ? null : ((Number) row.get("acceptance_id")).longValue());
            result.add(plan);
        }
        return result;
    }

    private boolean hasInvoice(Long planId) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_invoice WHERE tenant_id=? AND deleted=0"
                + " AND status<>'void' AND receivable_plan_id=?", Long.class, ChannelTenantContext.tenantId(), planId);
        return count != null && count > 0;
    }

    private boolean hasAllocation(Long planId) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_receipt_allocation WHERE tenant_id=? AND deleted=0"
                + " AND status='active' AND receivable_plan_id=?", Long.class, ChannelTenantContext.tenantId(), planId);
        return count != null && count > 0;
    }

    private BigDecimal existingFee(Long opportunityId) {
        BigDecimal sum = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_collection_fee"
                + " WHERE tenant_id=? AND deleted=0 AND opportunity_id=?", BigDecimal.class, ChannelTenantContext.tenantId(), opportunityId);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    private static boolean isSignedPeriod(String name) {
        return name != null && (name.contains("签") || name.contains("首付") || name.contains("预付"));
    }

    private static LocalDate annualEndDate(ContractDO contract) {
        LocalDate end = contract.getEndDate();
        if (end == null) {
            LocalDate base = contract.getSignedDate() != null ? contract.getSignedDate() : LocalDate.now();
            end = base.plusYears(1);
        }
        while (!end.isAfter(LocalDate.now())) {
            end = end.plusYears(1);
        }
        return end;
    }

    private static BigDecimal owed(DebtProjectRespVO project) {
        if (project == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal cost = project.getCostGap() == null ? BigDecimal.ZERO : project.getCostGap().max(BigDecimal.ZERO);
        BigDecimal collection = project.getCollectionGap() == null ? BigDecimal.ZERO : project.getCollectionGap().max(BigDecimal.ZERO);
        return cost.add(collection);
    }

    private static String compare(BigDecimal said, BigDecimal owed, BigDecimal channelOwed) {
        StringBuilder text = new StringBuilder("核对：表里说欠 ").append(money(said));
        if (owed != null) {
            text.append("，本项目欠款 ").append(money(owed));
        }
        if (channelOwed != null) {
            text.append("，该渠道还欠 ").append(money(channelOwed));
        }
        if (close(said, owed) || close(said, channelOwed)) {
            return text.append(" —— 对得上").toString();
        }
        text.append(" —— 对不上");
        if (owed != null) {
            text.append("，与本项目差 ").append(money(said.subtract(owed).abs()));
        }
        if (channelOwed != null) {
            text.append("，与渠道差 ").append(money(said.subtract(channelOwed).abs()));
        }
        return text.append("；常见原因：缺成本价/约定价、还款没登记、通道费没登记").toString();
    }

    private static boolean close(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return false;
        }
        BigDecimal diff = a.subtract(b).abs();
        if (diff.compareTo(CLOSE_AMOUNT) <= 0) {
            return true;
        }
        BigDecimal base = a.abs().max(b.abs());
        return base.signum() > 0 && diff.divide(base, 6, RoundingMode.HALF_UP).compareTo(CLOSE_RATIO) <= 0;
    }

    private static String placeholders(int size) {
        return String.join(",", java.util.Collections.nCopies(size, "?"));
    }

    private static String money(BigDecimal value) {
        return value == null ? "—" : value.stripTrailingZeros().toPlainString() + " 元";
    }

}
