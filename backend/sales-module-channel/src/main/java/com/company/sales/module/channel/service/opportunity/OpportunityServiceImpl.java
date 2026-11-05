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
        validateRequest(request);
        Long departmentId = businessGuard.ownerDept(request.getOwnerUserId());
        businessGuard.assignment(request.getOwnerUserId(), departmentId);
        if (request.getPrimaryChannelPartyId() != null) {
            basicDataGuard.lockParty(request.getPrimaryChannelPartyId());
        }
        OpportunityDO opportunity = BeanUtils.toBean(request, OpportunityDO.class);
        opportunity.setId(null);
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
        validateRequest(request);
        int version = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        if (debtSinceOnly) {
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
                .set(OpportunityDO::getCustomerBudget, request.getCustomerBudget())
                .set(OpportunityDO::getAwardedAmount, request.getAwardedAmount())
                .set(OpportunityDO::getCostPrice, request.getCostPrice())
                .set(OpportunityDO::getAgreedPrice, request.getAgreedPrice())
                .set(OpportunityDO::getExpectedSignDate, request.getExpectedSignDate())
                .set(request.getDebtSinceDate() != null, OpportunityDO::getDebtSinceDate, request.getDebtSinceDate())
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
        // 级联删除：连带删掉这个商机下的跟进/需求/方案/报价/合同/项目/到账/任务等，不再卡住
        Map<String, Integer> removed = new java.util.LinkedHashMap<>();
        for (String table : CASCADE_TABLES) {
            removed.put(table, softDeleteByOpportunity(table, id));
        }
        // 项目详情、里程碑、已确认交付范围挂在项目上（经 project_id 级联）
        removed.put("channel_acceptance", softDeleteByProjectSubquery("channel_acceptance", id));
        removed.put("channel_project_scope", softDeleteByProjectSubquery("channel_project_scope", id));
        // 应收计划挂在本方合同上（合同已在上面的 CASCADE_TABLES 里删掉，这里经 contract_id 级联）
        removed.put("channel_receivable_plan", softDeleteByContractSubquery("channel_receivable_plan", id));
        businessGuard.record(id, "opportunity", id, "delete",
                Map.of("stage", current.getStage()), Map.of("cascade", true, "removed", removed), "删除商机并连带删除关联记录");
        softDelete(id);
    }

    /** 直接挂在商机上的表（用 opportunity_id 级联） */
    private static final List<String> CASCADE_TABLES = List.of(
            "channel_follow_up", "channel_requirement", "channel_solution_version", "channel_quote_version",
            "channel_contract", "channel_project", "channel_receipt", "channel_task", "channel_ai_run",
            "channel_import_clue", "channel_opportunity_party", "channel_opportunity_member");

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
    private int softDeleteByProjectSubquery(String table, Long opportunityId) {
        return jdbcTemplate.update("UPDATE " + table + " SET deleted=b'1', updater=?, update_time=NOW()"
                + " WHERE tenant_id=? AND deleted=b'0' AND project_id IN (SELECT id FROM channel_project"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=b'0')",
                actor(), tenantId(), opportunityId, tenantId());
    }

    /** 挂在「这个商机的本方合同」上的表（经 contract_id 级联） */
    private int softDeleteByContractSubquery(String table, Long opportunityId) {
        return jdbcTemplate.update("UPDATE " + table + " SET deleted=b'1', updater=?, update_time=NOW()"
                + " WHERE tenant_id=? AND deleted=b'0' AND contract_id IN (SELECT id FROM channel_contract"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=b'0')",
                actor(), tenantId(), opportunityId, tenantId());
    }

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
        if ((from < 0 && !reopening) || (!closing && to < 0)
                || ("won".equals(target) && !"negotiation".equals(current.getStage()))
                || (requiresReason && (request.getReason() == null || request.getReason().isBlank()))) {
            throw exception(INVALID_STATE);
        }
        LambdaUpdateWrapper<OpportunityDO> update = new LambdaUpdateWrapper<OpportunityDO>()
                .eq(OpportunityDO::getId, current.getId()).eq(OpportunityDO::getLockVersion, version)
                .set(OpportunityDO::getStage, target).set(OpportunityDO::getLockVersion, version + 1);
        if (closing) {
            update.set(OpportunityDO::getClosedTime, LocalDateTime.now()).set(OpportunityDO::getCloseReason, request.getReason());
        } else if (reopening) {
            update.set(OpportunityDO::getClosedTime, null).set(OpportunityDO::getCloseReason, null);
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

    private void validateRequest(OpportunitySaveReqVO request) {
        businessGuard.currency(request.getCurrency());
        if (request.getCustomerBudget() != null) {
            businessGuard.amount(request.getCustomerBudget(), false);
        }
        if (request.getAwardedAmount() != null) {
            businessGuard.amount(request.getAwardedAmount(), false);
        }
        if (request.getCostPrice() != null) {
            businessGuard.amount(request.getCostPrice(), false);
        }
        if (request.getAgreedPrice() != null) {
            businessGuard.amount(request.getAgreedPrice(), false);
        }
        validateSettlement(request.getSettlementMethod(), request.getCollectionPartyId());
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
        businessGuard.requirePermission("channel:opportunity:update");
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
        businessGuard.requirePermission("channel:opportunity:update");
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
