package com.company.sales.module.channel.service.opportunity;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPageReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.dal.dataobject.opportunityparty.OpportunityPartyDO;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.dal.mysql.opportunityparty.OpportunityPartyMapper;
import com.company.sales.module.channel.dal.mysql.opportunitymember.OpportunityMemberMapper;
import com.company.sales.module.channel.dal.dataobject.opportunitymember.OpportunityMemberDO;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import com.company.sales.framework.common.exception.ServiceException;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
public class OpportunityServiceImpl implements OpportunityService {
    private static final List<String> ACTIVE_STAGES = List.of("new", "discovery", "proposal", "quotation", "negotiation");
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private OpportunityPartyMapper opportunityPartyMapper;
    @Resource private OpportunityMemberMapper opportunityMemberMapper;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;
    // 延迟注入：洞察服务又依赖欠款/价格凭证等服务，而它们又反过来依赖本服务，
    // 不延迟会在启动时形成「raw 引用 + 后续被代理」的循环依赖失败
    @Resource @org.springframework.context.annotation.Lazy private ChannelOpportunityInsightService insightService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOpportunity(OpportunitySaveReqVO request) {
        businessGuard.requirePermission("channel:opportunity:create");
        if (request.getStage() != null && !"new".equals(request.getStage())) {
            throw exception(INVALID_STATE);
        }
        boolean presales = businessGuard.hasPermission("channel:finance:presales");
        validateRequest(request, presales);
        Long departmentId = businessGuard.ownerDept(request.getOwnerUserId());
        businessGuard.assignment(request.getOwnerUserId(), departmentId);
        if (request.getPrimaryChannelPartyId() != null) {
            basicDataGuard.lockParty(request.getPrimaryChannelPartyId());
        }
        OpportunityDO opportunity = BeanUtils.toBean(request, OpportunityDO.class);
        opportunity.setId(null);
        opportunity.setCostPrice(null);
        opportunity.setAgreedPrice(null);
        opportunity.setDebtSinceDate(null);
        opportunity.setSettlementMethod(null);
        opportunity.setCollectionPartyId(null);
        opportunity.setRetainedProfit(null);
        opportunity.setDebtExempt(null);
        opportunity.setDebtExemptReason(null);
        if (!presales) {
            opportunity.setCustomerBudget(null);
            opportunity.setAwardedAmount(null);
            opportunity.setExpectedContractAmount(null);
        }
        opportunity.setStage("new");
        opportunity.setOwnerDeptId(departmentId);
        opportunity.setLastFollowUpTime(null);
        opportunity.setClosedTime(null);
        opportunity.setCloseReason(null);
        opportunity.setLockVersion(0);
        opportunityMapper.insert(opportunity);
        if (request.getPrimaryChannelPartyId() != null) {
            OpportunityPartyDO party = new OpportunityPartyDO();
            party.setOpportunityId(opportunity.getId());
            party.setPartyId(request.getPrimaryChannelPartyId());
            party.setRole("channel");
            opportunityPartyMapper.insert(party);
        }
        businessGuard.record(opportunity.getId(), "opportunity", opportunity.getId(), "create", null,
                Map.of("stage", "new"), "创建商机");
        return opportunity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOpportunity(OpportunitySaveReqVO request) {
        businessGuard.requirePermission("channel:opportunity:update");
        if (request.getId() == null) {
            throw exception(UPDATE_ID_REQUIRED);
        }
        businessGuard.lockOpportunity(request.getId());
        OpportunityDO current = require(request.getId(), true);
        boolean closed = Set.of("won", "lost").contains(current.getStage());
        boolean stageChanged = request.getStage() != null && !Objects.equals(current.getStage(), request.getStage());
        // 已赢单/丢单的商机不再走常规编辑；但「欠款起算日」是账务补数（不动阶段、只补日期），
        // 允许单独补录，否则这类项目的账龄与诉讼时效永远算不了。
        // 注意：这条口子只写 debt_since_date 一个字段，不放开已关闭商机的其它字段。
        boolean debtSinceOnly = closed && !stageChanged && request.getDebtSinceDate() != null;
        if ((closed && !debtSinceOnly) || stageChanged) {
            throw exception(INVALID_STATE);
        }
        boolean presales = businessGuard.hasPermission("channel:finance:presales");
        validateRequest(request, presales);
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (debtSinceOnly) {
            businessGuard.requirePermission("channel:finance:secret");
            updateDebtSinceDate(current, request.getDebtSinceDate(), version);
            return;
        }
        Long departmentId = businessGuard.ownerDept(request.getOwnerUserId());
        if (!Objects.equals(current.getOwnerUserId(), request.getOwnerUserId())) {
            businessGuard.assignment(request.getOwnerUserId(), departmentId);
        }
        businessGuard.channel(request.getPrimaryChannelPartyId(), current.getId());
        if (request.getPrimaryChannelPartyId() != null) {
            basicDataGuard.lockParty(request.getPrimaryChannelPartyId());
        }
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getCode, request.getCode()).set(OpportunityDO::getName, request.getName())
                .set(OpportunityDO::getOwnerUserId, request.getOwnerUserId()).set(OpportunityDO::getOwnerDeptId, departmentId)
                .set(OpportunityDO::getSource, request.getSource())
                .set(OpportunityDO::getPrimaryChannelPartyId, request.getPrimaryChannelPartyId())
                .set(presales, OpportunityDO::getCustomerBudget, request.getCustomerBudget())
                .set(presales, OpportunityDO::getAwardedAmount, request.getAwardedAmount())
                .set(presales, OpportunityDO::getExpectedContractAmount, request.getExpectedContractAmount())
                .set(OpportunityDO::getExpectedSignDate, request.getExpectedSignDate())
                .set(OpportunityDO::getRemark, request.getRemark()).set(OpportunityDO::getLockVersion, version + 1);
        if (opportunityMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getId(), "opportunity", current.getId(), "update",
                Map.of("version", version), Map.of("version", version + 1), "修改商机资料");
    }

    /**
     * 已赢单/丢单的商机只允许补「欠款起算日」：窄更新，只写这一个字段，不动其它任何列。
     * 账龄与诉讼时效靠这个日期，欠款项目基本都是已赢单，不放开就永远算不了。
     */
    private void updateDebtSinceDate(OpportunityDO current, LocalDate debtSinceDate, int version) {
        int updated = opportunityMapper.update(null, new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getDebtSinceDate, debtSinceDate)
                .set(OpportunityDO::getLockVersion, version + 1));
        if (updated != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getId(), "opportunity", current.getId(), "update",
                Map.of("version", version), Map.of("version", version + 1), "补欠款起算日");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteOpportunity(Long id, boolean cascade) {
        businessGuard.requirePermission("channel:opportunity:delete");
        businessGuard.lockOpportunity(id);
        OpportunityDO current = require(id, true);
        if (!cascade) {
            // 不级联：沿用原口径——只有「新」阶段、且没有任何关联业务数据才能删，删不掉就拒绝
            if (!"new".equals(current.getStage())) {
                throw exception(INVALID_STATE);
            }
            for (String table : List.of("channel_follow_up", "channel_requirement", "channel_solution_version",
                    "channel_quote_version", "channel_contract", "channel_project", "channel_receipt", "channel_task", "channel_ai_run")) {
                businessGuard.referenceCount(table, "opportunity_id", id);
            }
            businessGuard.record(id, "opportunity", id, "delete", Map.of("stage", current.getStage()), null, "删除未开展业务的商机");
            softDelete(id);
            return;
        }
        // 四期（D-1）：已经有资金往来的单子不能整单删掉——删完合同/到账仍在金额汇总里算过，
        // 之后又不见了，账就断了。要求先走作废/冲销流程。
        // 注意：**任何角色都不例外**。原来这里给总控留了口子，实测一次误操作就把线上商机 1
        // 连同 2 份合同、1 笔到账、10 个里程碑全删了；总控要删必须先作废合同、冲销到账。
        if (hasSignedOrReceived(id)) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "这个商机已有本方合同或已收到款项，不能级联删除；请先作废合同或冲销到账");
        }

        // 四期（D-1）重写级联删除：
        //   · 原来先用 CASCADE_TABLES 软删合同和项目，再用「deleted=b'0'」的子查询去删应收计划/验收/范围，
        //     此时子查询已经查不到行，这三类一条都没删，留下孤儿数据继续计入金额汇总；
        //   · 删除范围也漏了核销、发票、发票分摊、平账扣减、应付、催收、变更、交付事项、财务指令等。
        // 现在：先取一份 id 快照，再按快照删所有子表，最后删本体——与删除顺序无关。
        Map<String, Integer> removed = new java.util.LinkedHashMap<>();

        // 1) 取快照（只在删除前查一次）
        List<Long> projectIds = jdbcTemplate.queryForList(
                "SELECT id FROM channel_project WHERE opportunity_id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenantId());
        List<Long> contractIds = jdbcTemplate.queryForList(
                "SELECT id FROM channel_contract WHERE opportunity_id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenantId());
        List<Long> receiptIds = jdbcTemplate.queryForList(
                "SELECT id FROM channel_receipt WHERE opportunity_id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenantId());
        List<Long> invoiceIds = jdbcTemplate.queryForList(
                "SELECT id FROM channel_invoice WHERE opportunity_id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenantId());

        // 2) 最底层：挂在到账 / 发票 / 合同 / 项目上的明细，先删
        removed.put("channel_receipt_allocation", softDeleteByIds("channel_receipt_allocation", "receipt_id", receiptIds));
        removed.put("channel_invoice_allocation", softDeleteByIds("channel_invoice_allocation", "invoice_id", invoiceIds));
        removed.put("channel_invoice_allocation", removed.getOrDefault("channel_invoice_allocation", 0)
                + softDeleteByIds("channel_invoice_allocation", "contract_id", contractIds));
        removed.put("channel_invoice", softDeleteIds("channel_invoice", invoiceIds));
        removed.put("channel_contract_adjustment", softDeleteByIds("channel_contract_adjustment", "contract_id", contractIds));
        removed.put("channel_contract_archive", softDeleteByIds("channel_contract_archive", "contract_id", contractIds));
        removed.put("channel_contract_party", softDeleteByIds("channel_contract_party", "contract_id", contractIds));
        removed.put("channel_receivable_plan", softDeleteByIds("channel_receivable_plan", "contract_id", contractIds));
        removed.put("channel_acceptance", softDeleteByIds("channel_acceptance", "project_id", projectIds));
        removed.put("channel_project_scope", softDeleteByIds("channel_project_scope", "project_id", projectIds));
        removed.put("channel_project_member_share", softDeleteByIds("channel_project_member_share", "project_id", projectIds));
        removed.put("channel_change", softDeleteByIds("channel_change", "project_id", projectIds));
        removed.put("channel_dev_scope_check", softDeleteByIds("channel_dev_scope_check", "project_id", projectIds));

        // 3) 直接挂在商机上的（含原来漏掉的：核销、扣减、应付、催收、变更、交付事项、财务指令……）
        for (String table : CASCADE_TABLES) {
            removed.merge(table, softDeleteByOpportunity(table, id), Integer::sum);
        }
        // 4) 最后删合同 / 项目本体（它们已被上面用到快照，放在最后删不影响结果）
        removed.put("channel_contract", softDeleteIds("channel_contract", contractIds));
        removed.put("channel_project", softDeleteIds("channel_project", projectIds));

        businessGuard.record(id, "opportunity", id, "delete",
                Map.of("stage", current.getStage()), Map.of("cascade", true, "removed", removed), "删除商机并连带删除关联记录");
        softDelete(id);
    }

    /** 按主键列表软删 */
    private int softDeleteIds(String table, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        String in = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        return jdbcTemplate.update("UPDATE " + table + " SET deleted=b'1', updater=?, update_time=NOW()"
                + " WHERE tenant_id=? AND deleted=b'0' AND id IN (" + in + ")", actor(), tenantId());
    }

    /** 按外键 + 主键列表软删 */
    private int softDeleteByIds(String table, String column, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return 0;
        }
        String in = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        return jdbcTemplate.update("UPDATE " + table + " SET deleted=b'1', updater=?, update_time=NOW()"
                + " WHERE tenant_id=? AND deleted=b'0' AND " + column + " IN (" + in + ")", actor(), tenantId());
    }

    /** 直接挂在商机上的表（用 opportunity_id 级联） */
    private static final List<String> CASCADE_TABLES = List.of(
            "channel_follow_up", "channel_requirement", "channel_solution_version", "channel_quote_version",
            "channel_receipt", "channel_task", "channel_ai_run",
            "channel_import_clue", "channel_import_change", "channel_opportunity_party", "channel_opportunity_member",
            // 四期补齐：原来这些表在级联删除里完全没处理，删完仍 active，继续计入金额汇总
            "channel_receivable_collection", "channel_receivable_deduction",
            "channel_collection_log", "channel_collection_fee",
            "channel_payable", "channel_finance_instruction",
            "channel_delivery_item", "channel_dev_repository",
            "channel_project_cost", "channel_event", "channel_bid_notice",
            "channel_price_evidence", "channel_notification_draft",
            "channel_debt_claim_event", "channel_debt_writeoff", "channel_retained_profit_entry",
            "channel_end_customer_payment", "channel_invoice_recognition",
            // 收件箱归属到本商机的记录与静默/分享链接：留着会指向已删商机
            "channel_share_link");

    /**
     * 注意：JdbcTemplate 只认 {@code ?} 占位符，不认 {@code :name} 命名参数。
     * 之前这里传的是 Map（被当成一个 ? 参数）、SQL 里却写着 :actor/:id/:tenant，
     * 于是报「Parameter index out of range (1 > number of parameters, which is 0)」，
     * 删除商机直接 500——「批量删除失败」就是这个。
     */
    private int softDeleteByOpportunity(String table, Long opportunityId) {
        return jdbcTemplate.update("UPDATE " + table + " SET deleted=b'1', updater=?, update_time=NOW()"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=b'0'",
                actor(), opportunityId, tenantId());
    }

    /** 挂在「这个商机的项目」上的表（经 project_id 级联） */
    /** 挂在「这个商机的本方合同」上的表（经 contract_id 级联） */
    private String actor() {
        return String.valueOf(businessGuard.actor());
    }

    private Long tenantId() {
        return com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId();
    }

    private void softDelete(Long opportunityId) {
        opportunityPartyMapper.delete(new LambdaQueryWrapperX<OpportunityPartyDO>().eq(OpportunityPartyDO::getOpportunityId, opportunityId));
        opportunityMemberMapper.delete(new LambdaQueryWrapperX<OpportunityMemberDO>().eq(OpportunityMemberDO::getOpportunityId, opportunityId));
        opportunityMapper.deleteById(opportunityId);
    }

    /**
     * 这单是否已经有本方合同，或已经有到账。
     *
     * <p>四期：丢单会让欠款从台账消失，有资金往来的单子必须先处理干净才能关闭。
     */
    private boolean hasSignedOrReceived(Long opportunityId) {
        Integer contracts = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_contract WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                        + " AND kind='own' AND status='signed'",
                Integer.class, opportunityId, tenantId());
        if (contracts != null && contracts > 0) {
            return true;
        }
        Integer receipts = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_receipt WHERE opportunity_id=? AND tenant_id=? AND deleted=0",
                Integer.class, opportunityId, tenantId());
        return receipts != null && receipts > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStage(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:opportunity:change-stage");
        businessGuard.lockOpportunity(request.getId());
        OpportunityDO current = require(request.getId(), true);
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        String target = request.getStatus();
        if (Objects.equals(current.getStage(), target)) {
            return;
        }
        int from = ACTIVE_STAGES.indexOf(current.getStage());
        int to = ACTIVE_STAGES.indexOf(target);
        boolean closing = Set.of("won", "lost").contains(target);
        // 已丢单的商机可重新打开到任一活跃阶段；赢单后不可重开（应走合同/交付流程）
        boolean reopening = "lost".equals(current.getStage()) && to >= 0;
        // 回退、跳过中间阶段、关闭、重开都必须说明原因，便于时间线追溯
        boolean requiresReason = closing || reopening || (to >= 0 && from >= 0 && (to < from || to > from + 1));
        // 四期（D-7）：欠款台账按 stage<>'lost' 过滤，标丢单后真实欠款会从台账、渠道汇总里消失。
        // 已经有本方合同或收到过钱的单子不允许直接标丢单，必须先把合同/应收处理完。
        if ("lost".equals(target) && hasSignedOrReceived(current.getId())) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "这个商机已有本方合同或已收到款项，不能直接标为丢单；请先作废合同或结清应收");
        }
        if ((from < 0 && !reopening) || (!closing && to < 0)) {
            throw exception(INVALID_STATE);
        }
        // 下面两种是用户能自己改正的：给出具体原因，不再统一报「当前状态不允许此操作」（e2e-full P2-1）
        if ("won".equals(target) && !"negotiation".equals(current.getStage())) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "要先推进到「谈判」阶段，才能标为赢单");
        }
        if (requiresReason && (request.getReason() == null || request.getReason().isBlank())) {
            throw new ServiceException(com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "回退、跳过阶段、丢单或重开时，请填写原因");
        }
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getStage, target).set(OpportunityDO::getLockVersion, version + 1);
        if (closing) {
            update.set(OpportunityDO::getClosedTime, LocalDateTime.now()).set(OpportunityDO::getCloseReason, request.getReason());
        } else if (reopening) {
            update.set(OpportunityDO::getClosedTime, null).set(OpportunityDO::getCloseReason, null)
                    .set(OpportunityDO::getLostReasonCode, null);
        }
        // 作战卡：丢单必选主因（供复盘统计），赢单把握度归 100、丢单归 0
        if ("lost".equals(target)) {
            String code = request.getLostReasonCode();
            if (code == null || code.isBlank()) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), "丢单必须选择丢单原因分类");
            }
            update.set(OpportunityDO::getLostReasonCode, code)
                    .set(OpportunityDO::getWinProbability, 0)
                    .set(OpportunityDO::getWinProbabilityChangedTime, LocalDateTime.now());
        } else if ("won".equals(target)) {
            update.set(OpportunityDO::getWinProbability, 100)
                    .set(OpportunityDO::getWinProbabilityChangedTime, LocalDateTime.now());
        }
        if (opportunityMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        businessGuard.record(current.getId(), "opportunity", current.getId(), "change_stage",
                Map.of("stage", current.getStage()), Map.of("stage", target, "reason", Objects.toString(request.getReason(), "")), "商机阶段变更");
    }

    @Override
    public OpportunityDO getOpportunity(Long id) {
        return opportunityMapper.selectById(id);
    }

    @Override
    public PageResult<OpportunityDO> getOpportunityPage(OpportunityPageReqVO request) {
        if (request.getFocus() != null && !request.getFocus().isBlank()) {
            return insightService.pageByFocus(request);
        }
        return opportunityMapper.selectPage(request);
    }

    private OpportunityDO require(Long id, boolean locked) {
        OpportunityDO result = locked ? opportunityMapper.selectForUpdate(id) : opportunityMapper.selectById(id);
        if (result == null) {
            throw exception(OPPORTUNITY_NOT_EXISTS);
        }
        return result;
    }

    private void validateRequest(OpportunitySaveReqVO request, boolean presales) {
        businessGuard.currency(request.getCurrency());
        if (presales && request.getCustomerBudget() != null) {
            businessGuard.amount(request.getCustomerBudget(), false);
        }
        if (presales && request.getExpectedContractAmount() != null) {
            businessGuard.amount(request.getExpectedContractAmount(), false);
        }
        if (presales && request.getAwardedAmount() != null) {
            businessGuard.amount(request.getAwardedAmount(), false);
        }
    }

    /** 结算方式只能是约定的三种；回款通道必须是本租户已有主体 */
    private void validateSettlement(String settlementMethod, Long collectionPartyId) {
        if (settlementMethod != null && !SETTLEMENT_METHODS.contains(settlementMethod)) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (collectionPartyId != null) {
            basicDataGuard.lockParty(collectionPartyId);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePrices(OpportunityPriceReqVO request) {
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.lockOpportunity(request.getId());
        OpportunityDO current = require(request.getId(), true);
        if (request.getCostPrice() != null) {
            businessGuard.amount(request.getCostPrice(), false);
        }
        if (request.getAgreedPrice() != null) {
            businessGuard.amount(request.getAgreedPrice(), false);
        }
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getCostPrice, request.getCostPrice())
                .set(OpportunityDO::getAgreedPrice, request.getAgreedPrice())
                .set(OpportunityDO::getLockVersion, version + 1);
        if (opportunityMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        Map<String, Object> before = new java.util.HashMap<>();
        before.put("costPrice", current.getCostPrice());
        before.put("agreedPrice", current.getAgreedPrice());
        Map<String, Object> after = new java.util.HashMap<>();
        after.put("costPrice", request.getCostPrice());
        after.put("agreedPrice", request.getAgreedPrice());
        businessGuard.record(current.getId(), "opportunity", current.getId(), "update_prices", before, after,
                "修改成本价/约定价");
    }

    /** 结算方式：招投标、云公司、甄选（经季总结算） */
    public static final Set<String> SETTLEMENT_METHODS = Set.of("bidding", "cloud", "selection");

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateSettlement(com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySettlementReqVO request) {
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.lockOpportunity(request.getId());
        OpportunityDO current = require(request.getId(), true);
        validateSettlement(request.getSettlementMethod(), request.getCollectionPartyId());
        if (Objects.equals(current.getSettlementMethod(), request.getSettlementMethod())
                && Objects.equals(current.getCollectionPartyId(), request.getCollectionPartyId())) {
            return;
        }
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getSettlementMethod, request.getSettlementMethod())
                .set(OpportunityDO::getCollectionPartyId, request.getCollectionPartyId())
                .set(OpportunityDO::getLockVersion, version + 1);
        if (opportunityMapper.update(null, update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        Map<String, Object> before = new java.util.HashMap<>();
        before.put("settlementMethod", current.getSettlementMethod());
        before.put("collectionPartyId", current.getCollectionPartyId());
        Map<String, Object> after = new java.util.HashMap<>();
        after.put("settlementMethod", request.getSettlementMethod());
        after.put("collectionPartyId", request.getCollectionPartyId());
        businessGuard.record(current.getId(), "opportunity", current.getId(), "update_settlement", before, after,
                "修改结算方式/回款通道");
    }
}
