package com.company.sales.module.channel.service.proposal;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.framework.common.util.object.BeanUtils;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.quoteversion.vo.QuoteDraftReqVO;
import com.company.sales.module.channel.controller.admin.solutionversion.vo.SolutionDraftReqVO;
import com.company.sales.module.channel.dal.dataobject.quoteversion.QuoteVersionDO;
import com.company.sales.module.channel.dal.dataobject.solutionversion.SolutionVersionDO;
import com.company.sales.module.channel.dal.mysql.quoteversion.QuoteVersionMapper;
import com.company.sales.module.channel.dal.mysql.solutionversion.SolutionVersionMapper;
import com.company.sales.module.channel.dal.mysql.requirement.RequirementMapper;
import com.company.sales.module.channel.dal.mysql.solutionitem.SolutionItemMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class ChannelProposalService {
    @Resource private SolutionVersionMapper solutionVersionMapper;
    @Resource private QuoteVersionMapper quoteVersionMapper;
    @Resource private RequirementMapper requirementMapper;
    @Resource private SolutionItemMapper solutionItemMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public Long saveSolutionDraft(SolutionDraftReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:solution-version:create" : "channel:solution-version:update");
        businessGuard.lockOpportunity(request.getOpportunityId());
        SolutionVersionDO savedSolution = request.getId() == null ? null : solutionVersionMapper.selectById(request.getId());
        businessGuard.attachments(request.getAttachmentFileIds(), savedSolution == null ? null : savedSolution.getAttachmentFileIds());
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw exception(INVALID_CONFIGURATION);
        }
        for (SolutionDraftReqVO.Item item : request.getItems()) {
            if (item.getEstimatedDays() != null) {
                businessGuard.amount(item.getEstimatedDays(), false);
                if (item.getEstimatedDays().compareTo(new BigDecimal("99999999.99")) > 0) {
                    throw exception(INVALID_AMOUNT);
                }
            }
            if (item.getRequirementId() != null) {
                var requirement = requirementMapper.selectForUpdate(item.getRequirementId());
                if (requirement == null || !Objects.equals(requirement.getOpportunityId(), request.getOpportunityId())
                        || !"confirmed".equals(requirement.getStatus())) {
                    throw exception(INVALID_REFERENCE);
                }
            }
        }
        SolutionVersionDO version;
        if (request.getId() == null) {
            version = BeanUtils.toBean(request, SolutionVersionDO.class);
            version.setVersionNo(nextVersion("channel_solution_version", request.getOpportunityId()));
            version.setStatus("draft");
            version.setLockVersion(0);
            solutionVersionMapper.insert(version);
        } else {
            version = solutionVersionMapper.selectForUpdate(request.getId());
            if (version == null || !Objects.equals(version.getOpportunityId(), request.getOpportunityId()) || !"draft".equals(version.getStatus())) {
                throw exception(INVALID_STATE);
            }
            int expected = businessGuard.version(request.getLockVersion(), version.getLockVersion());
            if (solutionVersionMapper.update(null, new LambdaUpdateWrapper<SolutionVersionDO>()
                    .eq(SolutionVersionDO::getId, version.getId()).eq(SolutionVersionDO::getLockVersion, expected)
                    .set(SolutionVersionDO::getTitle, request.getTitle()).set(SolutionVersionDO::getContent, request.getContent())
                    .set(SolutionVersionDO::getAttachmentFileIds, request.getAttachmentFileIds())
                    .set(SolutionVersionDO::getLockVersion, expected + 1)) != 1) {
                throw exception(VERSION_CONFLICT);
            }
        }
        Long tenantId = ChannelTenantContext.tenantId();
        jdbcTemplate.update("UPDATE channel_solution_item SET deleted=b'1' WHERE solution_version_id=? AND tenant_id=?", version.getId(), tenantId);
        for (int index = 0; index < request.getItems().size(); index++) {
            SolutionDraftReqVO.Item item = request.getItems().get(index);
            jdbcTemplate.update("INSERT INTO channel_solution_item(solution_version_id,item_no,requirement_id,module_name,name,description,"
                    + "acceptance_criteria,estimated_days,remark,tenant_id,creator,updater) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)"
                    + " ON DUPLICATE KEY UPDATE requirement_id=?,module_name=?,name=?,description=?,acceptance_criteria=?,estimated_days=?,"
                    + "remark=?,deleted=b'0',updater=?", version.getId(), index + 1, item.getRequirementId(), item.getModuleName(), item.getName(),
                    item.getDescription(), item.getAcceptanceCriteria(), item.getEstimatedDays(), item.getRemark(), tenantId,
                    businessGuard.actor().toString(), businessGuard.actor().toString(), item.getRequirementId(), item.getModuleName(), item.getName(),
                    item.getDescription(), item.getAcceptanceCriteria(), item.getEstimatedDays(), item.getRemark(), businessGuard.actor().toString());
        }
        businessGuard.record(request.getOpportunityId(), "solution_version", version.getId(), "save_draft", null,
                Map.of("versionNo", version.getVersionNo(), "itemCount", request.getItems().size()), "保存方案与功能清单草稿");
        return version.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public Long saveQuoteDraft(QuoteDraftReqVO request) {
        businessGuard.requirePermission(request.getId() == null ? "channel:quote-version:create" : "channel:quote-version:update");
        businessGuard.requirePermission("channel:finance:presales");
        businessGuard.lockOpportunity(request.getOpportunityId());
        var solution = solutionVersionMapper.selectForUpdate(request.getSolutionVersionId());
        if (solution == null || !"confirmed".equals(solution.getStatus()) || !Objects.equals(solution.getOpportunityId(), request.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.channel(request.getChannelPartyId(), request.getOpportunityId());
        QuoteVersionDO savedQuote = request.getId() == null ? null : quoteVersionMapper.selectById(request.getId());
        businessGuard.attachments(request.getAttachmentFileIds(), savedQuote == null ? null : savedQuote.getAttachmentFileIds());
        if (request.getItems() == null || request.getItems().isEmpty()) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (savedQuote != null && !Objects.equals(savedQuote.getOpportunityId(), request.getOpportunityId())) {
            throw exception(INVALID_REFERENCE);
        }
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            var previousItems = savedQuote == null ? List.<Map<String, Object>>of() : jdbcTemplate.queryForList(
                    "SELECT item_no, our_cost_amount, channel_settlement_amount FROM channel_quote_item"
                            + " WHERE quote_version_id=? AND tenant_id=? AND deleted=0 ORDER BY item_no",
                    savedQuote.getId(), ChannelTenantContext.tenantId());
            var byNumber = new java.util.HashMap<Integer, Map<String, Object>>();
            for (var item : previousItems) {
                int itemNo = ((Number) item.get("item_no")).intValue();
                if (itemNo > request.getItems().size()
                        && (item.get("our_cost_amount") != null || item.get("channel_settlement_amount") != null)) {
                    throw new com.company.sales.framework.common.exception.ServiceException(
                            INVALID_STATE.getCode(), "报价明细无法删除，请联系管理总控");
                }
                byNumber.put(itemNo, item);
            }
            for (int index = 0; index < request.getItems().size(); index++) {
                var previous = byNumber.getOrDefault(index + 1, Map.of());
                var item = request.getItems().get(index);
                item.setOurCostAmount((BigDecimal) previous.get("our_cost_amount"));
                item.setChannelSettlementAmount((BigDecimal) previous.get("channel_settlement_amount"));
            }
        }
        for (QuoteDraftReqVO.Item item : request.getItems()) {
            for (BigDecimal amount : new BigDecimal[]{item.getOurCostAmount(), item.getChannelSettlementAmount(), item.getChannelExternalAmount()}) {
                if (amount != null) {
                    businessGuard.amount(amount, false);
                }
            }
            if (item.getSolutionItemId() != null) {
                var solutionItem = solutionItemMapper.selectById(item.getSolutionItemId());
                if (solutionItem == null || !Objects.equals(solutionItem.getSolutionVersionId(), request.getSolutionVersionId())) {
                    throw exception(INVALID_REFERENCE);
                }
            }
        }
        QuoteVersionDO quote = BeanUtils.toBean(request, QuoteVersionDO.class);
        quote.setOurCostAmount(total(request.getItems(), QuoteDraftReqVO.Item::getOurCostAmount));
        quote.setChannelSettlementAmount(total(request.getItems(), QuoteDraftReqVO.Item::getChannelSettlementAmount));
        quote.setChannelExternalAmount(total(request.getItems(), QuoteDraftReqVO.Item::getChannelExternalAmount));
        quote.setCurrency("CNY");
        if (request.getId() == null) {
            quote.setVersionNo(nextVersion("channel_quote_version", request.getOpportunityId()));
            quote.setStatus("draft");
            quote.setLockVersion(0);
            quoteVersionMapper.insert(quote);
        } else {
            QuoteVersionDO current = quoteVersionMapper.selectForUpdate(request.getId());
            if (current == null || !"draft".equals(current.getStatus()) || !Objects.equals(current.getOpportunityId(), request.getOpportunityId())) {
                throw exception(INVALID_STATE);
            }
            int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
            quote.setVersionNo(current.getVersionNo());
            if (quoteVersionMapper.update(null, new LambdaUpdateWrapper<QuoteVersionDO>()
                    .eq(QuoteVersionDO::getId, current.getId()).eq(QuoteVersionDO::getLockVersion, expected)
                    .set(QuoteVersionDO::getSolutionVersionId, request.getSolutionVersionId()).set(QuoteVersionDO::getChannelPartyId, request.getChannelPartyId())
                    .set(QuoteVersionDO::getOurCostAmount, quote.getOurCostAmount()).set(QuoteVersionDO::getChannelSettlementAmount, quote.getChannelSettlementAmount())
                    .set(QuoteVersionDO::getChannelExternalAmount, quote.getChannelExternalAmount()).set(QuoteVersionDO::getValidUntil, request.getValidUntil())
                    .set(QuoteVersionDO::getAttachmentFileIds, request.getAttachmentFileIds()).set(QuoteVersionDO::getRemark, request.getRemark())
                    .set(QuoteVersionDO::getLockVersion, expected + 1)) != 1) {
                throw exception(VERSION_CONFLICT);
            }
        }
        Long tenantId = ChannelTenantContext.tenantId();
        jdbcTemplate.update("UPDATE channel_quote_item SET deleted=b'1' WHERE quote_version_id=? AND tenant_id=?", quote.getId(), tenantId);
        for (int index = 0; index < request.getItems().size(); index++) {
            QuoteDraftReqVO.Item item = request.getItems().get(index);
            jdbcTemplate.update("INSERT INTO channel_quote_item(quote_version_id,item_no,solution_item_id,name,description,our_cost_amount,"
                    + "channel_settlement_amount,channel_external_amount,tenant_id,creator,updater) VALUES(?,?,?,?,?,?,?,?,?,?,?)"
                    + " ON DUPLICATE KEY UPDATE solution_item_id=?,name=?,description=?,our_cost_amount=?,channel_settlement_amount=?,"
                    + "channel_external_amount=?,deleted=b'0',updater=?", quote.getId(), index + 1, item.getSolutionItemId(), item.getName(),
                    item.getDescription(), item.getOurCostAmount(), item.getChannelSettlementAmount(), item.getChannelExternalAmount(), tenantId,
                    businessGuard.actor().toString(), businessGuard.actor().toString(), item.getSolutionItemId(), item.getName(), item.getDescription(),
                    item.getOurCostAmount(), item.getChannelSettlementAmount(), item.getChannelExternalAmount(), businessGuard.actor().toString());
        }
        businessGuard.record(request.getOpportunityId(), "quote_version", quote.getId(), "save_draft", null,
                Map.of("versionNo", quote.getVersionNo(), "itemCount", request.getItems().size()), "保存分层报价草稿");
        return quote.getId();
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeSolutionStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:solution-version:change-status");
        SolutionVersionDO observed = solutionVersionMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(SOLUTION_VERSION_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        SolutionVersionDO current = solutionVersionMapper.selectForUpdate(request.getId());
        if (current == null) {
            throw exception(SOLUTION_VERSION_NOT_EXISTS);
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        validateTransition(current.getStatus(), request, current.getOpportunityId());
        SolutionVersionDO update = new SolutionVersionDO();
        update.setStatus(request.getStatus());
        update.setLockVersion(expected + 1);
        if ("sent".equals(request.getStatus())) {
            update.setSentTime(LocalDateTime.now());
            update.setFeedbackDueTime(request.getFeedbackDueTime());
        } else {
            update.setConfirmedBy(businessGuard.actor());
            update.setConfirmedContactId(request.getConfirmedContactId());
            update.setConfirmedTime(LocalDateTime.now());
            update.setConfirmationEvidence(request.getConfirmationEvidence());
        }
        if (solutionVersionMapper.update(update, new LambdaUpdateWrapper<SolutionVersionDO>()
                .eq(SolutionVersionDO::getId, current.getId()).eq(SolutionVersionDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if ("confirmed".equals(request.getStatus())) {
            supersedeOtherVersions("channel_solution_version", current.getOpportunityId(), current.getId());
        }
        log.info("[changeSolutionStatus][方案版本({}) 商机({}) 状态 {} -> {}]", current.getId(), current.getOpportunityId(),
                current.getStatus(), request.getStatus());
        businessGuard.record(current.getOpportunityId(), "solution_version", current.getId(), "change_status",
                Map.of("status", current.getStatus()), Map.of("status", request.getStatus()), "记录方案版本发送或确认结果");
    }

    @Transactional(rollbackFor = Exception.class)
    public void changeQuoteStatus(ChannelStatusReqVO request) {
        businessGuard.requirePermission("channel:quote-version:change-status");
        businessGuard.requirePermission("channel:finance:presales");
        QuoteVersionDO observed = quoteVersionMapper.selectById(request.getId());
        if (observed == null) {
            throw exception(QUOTE_VERSION_NOT_EXISTS);
        }
        businessGuard.lockOpportunity(observed.getOpportunityId());
        QuoteVersionDO current = quoteVersionMapper.selectForUpdate(request.getId());
        if (current == null) {
            throw exception(QUOTE_VERSION_NOT_EXISTS);
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        validateTransition(current.getStatus(), request, current.getOpportunityId());
        if (current.getValidUntil() != null && current.getValidUntil().isBefore(LocalDate.now())) {
            throw exception(INVALID_STATE);
        }
        QuoteVersionDO update = new QuoteVersionDO();
        update.setStatus(request.getStatus());
        update.setLockVersion(expected + 1);
        if ("sent".equals(request.getStatus())) {
            if (current.getChannelSettlementAmount() == null) {
                throw exception(INVALID_AMOUNT);
            }
            update.setSentTime(LocalDateTime.now());
            update.setFeedbackDueTime(request.getFeedbackDueTime());
        } else {
            update.setConfirmedBy(businessGuard.actor());
            update.setConfirmedContactId(request.getConfirmedContactId());
            update.setConfirmedTime(LocalDateTime.now());
            update.setConfirmationEvidence(request.getConfirmationEvidence());
        }
        if (quoteVersionMapper.update(update, new LambdaUpdateWrapper<QuoteVersionDO>()
                .eq(QuoteVersionDO::getId, current.getId()).eq(QuoteVersionDO::getLockVersion, expected)) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        if ("confirmed".equals(request.getStatus())) {
            supersedeOtherVersions("channel_quote_version", current.getOpportunityId(), current.getId());
        }
        log.info("[changeQuoteStatus][报价版本({}) 商机({}) 状态 {} -> {}]", current.getId(), current.getOpportunityId(),
                current.getStatus(), request.getStatus());
        businessGuard.record(current.getOpportunityId(), "quote_version", current.getId(), "change_status",
                Map.of("status", current.getStatus()), Map.of("status", request.getStatus()), "记录报价版本发送或确认结果");
    }

    private void validateTransition(String current, ChannelStatusReqVO request, Long opportunityId) {
        if (!("draft".equals(current) && "sent".equals(request.getStatus()))
                && !("sent".equals(current) && Set.of("confirmed", "rejected").contains(request.getStatus()))) {
            throw exception(INVALID_STATE);
        }
        if (!"sent".equals(request.getStatus()) && (request.getConfirmationEvidence() == null || request.getConfirmationEvidence().isBlank())) {
            throw exception(CONFIRMATION_REQUIRED);
        }
        if (request.getFeedbackDueTime() != null && request.getFeedbackDueTime().isBefore(LocalDateTime.now())) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.contact(request.getConfirmedContactId(), opportunityId);
    }

    private int nextVersion(String table, Long opportunityId) {
        Integer maximum = jdbcTemplate.queryForObject("SELECT MAX(version_no) FROM " + table
                + " WHERE opportunity_id=? AND tenant_id=?", Integer.class, opportunityId, ChannelTenantContext.tenantId());
        return maximum == null ? 1 : maximum + 1;
    }

    private void supersedeOtherVersions(String table, Long opportunityId, Long keepId) {
        if (!Set.of("channel_solution_version", "channel_quote_version").contains(table)) {
            throw new IllegalArgumentException("Unsupported version table");
        }
        List<Map<String, Object>> previous = jdbcTemplate.queryForList("SELECT id, version_no FROM " + table
                        + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status='confirmed' AND id<>? FOR UPDATE",
                opportunityId, ChannelTenantContext.tenantId(), keepId);
        String type = "channel_solution_version".equals(table) ? "solution_version" : "quote_version";
        for (Map<String, Object> row : previous) {
            Long id = ((Number) row.get("id")).longValue();
            jdbcTemplate.update("UPDATE " + table + " SET status='superseded', lock_version=lock_version+1 WHERE id=? AND tenant_id=?",
                    id, ChannelTenantContext.tenantId());
            // 被替代的旧版本仍保留与合同/项目的关联，这里只记录时间线，便于追溯「哪个版本被哪个版本替代」
            businessGuard.record(opportunityId, type, id, "supersede", Map.of("status", "confirmed"),
                    Map.of("status", "superseded", "replacedBy", keepId), "新版本确认，旧确认版本 v" + row.get("version_no") + " 被替代");
        }
        if (!previous.isEmpty()) {
            log.info("[supersedeOtherVersions][{} 商机({}) 将 {} 个旧确认版本置为 superseded]", table, opportunityId, previous.size());
        }
    }

    private BigDecimal total(List<QuoteDraftReqVO.Item> items, Function<QuoteDraftReqVO.Item, BigDecimal> amount) {
        if (items.stream().anyMatch(item -> amount.apply(item) == null)) {
            return null;
        }
        BigDecimal total = items.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        businessGuard.amount(total, false);
        return total;
    }
}
