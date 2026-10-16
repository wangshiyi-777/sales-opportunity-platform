package com.company.sales.module.channel.service.evidence;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceRespVO;
import com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 价格凭证：约定价（以及成本价、合同价）是怎么谈定的——聊天、邮件、纪要、文件或口头。
 *
 * <p>凭证保存后内容哈希不变（供以后存证）；欠款页、对账单按项目显示约定价最强的那条凭证。
 * 强弱：文件 &gt; 邮件 &gt; 聊天 &gt; 会议纪要 &gt; 口头。
 */
@Service
public class ChannelPriceEvidenceService {

    public static final List<String> PRICE_TYPES = List.of("cost", "agreed", "contract");
    /** 从强到弱 */
    public static final List<String> EVIDENCE_TYPES = List.of("document", "email", "chat", "minutes", "verbal");
    public static final Map<String, String> EVIDENCE_LABEL = Map.of("document", "文件", "email", "邮件", "chat", "聊天",
            "minutes", "会议纪要", "verbal", "口头");
    public static final Map<String, String> PRICE_LABEL = Map.of("cost", "成本价", "agreed", "约定价", "contract", "合同价");

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private OpportunityService opportunityService;

    public List<PriceEvidenceRespVO> list(Long opportunityId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requireOpportunity(opportunityId, false);
        Map<String, Object> prices = jdbcTemplate.queryForMap("SELECT cost_price, agreed_price FROM channel_opportunity WHERE id=? AND tenant_id=?",
                opportunityId, tenant());
        List<PriceEvidenceRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT e.*, op.name AS opportunity_name,"
                + " (SELECT MAX(p.stamped_time) FROM channel_evidence_proof p WHERE p.evidence_id=e.id AND p.tenant_id=e.tenant_id"
                + "   AND p.deleted=0) AS stamped_time FROM channel_price_evidence e"
                + " JOIN channel_opportunity op ON op.id=e.opportunity_id AND op.tenant_id=e.tenant_id"
                + " WHERE e.opportunity_id=? AND e.tenant_id=? AND e.deleted=0 ORDER BY e.occurred_date DESC, e.id DESC", opportunityId, tenant())) {
            PriceEvidenceRespVO vo = vo(row);
            BigDecimal current = (BigDecimal) prices.get("agreed".equals(vo.getPriceType()) ? "agreed_price" : "cost_price");
            vo.setMismatch(!"contract".equals(vo.getPriceType()) && current != null && current.compareTo(vo.getAmount()) != 0);
            result.add(vo);
        }
        return result;
    }

    /**
     * 每个项目约定价最强的一条凭证（用于欠款页、对账单）。
     *
     * @return 商机编号 → 凭证
     */
    public Map<Long, PriceEvidenceRespVO> strongestAgreed(Collection<Long> opportunityIds) {
        Map<Long, PriceEvidenceRespVO> result = new HashMap<>();
        if (opportunityIds.isEmpty()) {
            return result;
        }
        String in = String.join(",", opportunityIds.stream().map(String::valueOf).toList());
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT e.*, NULL AS opportunity_name FROM channel_price_evidence e"
                + " WHERE e.tenant_id=? AND e.deleted=0 AND e.price_type='agreed' AND e.opportunity_id IN (" + in + ")"
                + " ORDER BY e.occurred_date DESC, e.id DESC", tenant())) {
            PriceEvidenceRespVO vo = vo(row);
            result.merge(vo.getOpportunityId(), vo, (a, b) ->
                    EVIDENCE_TYPES.indexOf(b.getEvidenceType()) < EVIDENCE_TYPES.indexOf(a.getEvidenceType()) ? b : a);
        }
        return result;
    }

    /** 登记凭证；需要时同时把商机上的成本价/约定价改成凭证里的价格 */
    @Transactional(rollbackFor = Exception.class)
    public Long create(PriceEvidenceSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        if (!PRICE_TYPES.contains(request.getPriceType()) || !EVIDENCE_TYPES.contains(request.getEvidenceType())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "价格类型或凭证类型无效");
        }
        businessGuard.amount(request.getAmount(), false);
        if (StrUtil.isBlank(request.getContent()) && StrUtil.isBlank(request.getFileIds()) && !"verbal".equals(request.getEvidenceType())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请粘贴原文或上传截图/附件；只有口头约定可以都不填");
        }
        String fileIds = StrUtil.isBlank(request.getFileIds()) || "[]".equals(request.getFileIds().trim()) ? null : request.getFileIds().trim();
        businessGuard.attachments(fileIds);
        Long tenant = tenant();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "evidence-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_price_evidence WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        LocalDate date = request.getOccurredDate() == null ? LocalDate.now() : request.getOccurredDate();
        String hash = SecureUtil.sha256(request.getOpportunityId() + "|" + request.getPriceType() + "|" + request.getAmount().stripTrailingZeros().toPlainString()
                + "|" + date + "|" + StrUtil.nullToEmpty(request.getContent()) + "|" + StrUtil.nullToEmpty(fileIds));
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_price_evidence(opportunity_id, price_type, amount, evidence_type, occurred_date, counterpart,"
                        + " content, file_ids, content_hash, remark, request_key, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), request.getPriceType(), request.getAmount(), request.getEvidenceType(), Date.valueOf(date),
                StrUtil.maxLength(StrUtil.trimToNull(request.getCounterpart()), 90), StrUtil.trimToNull(request.getContent()), fileIds, hash,
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), key, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_price_evidence WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        businessGuard.record(request.getOpportunityId(), "price_evidence", id, "create", null,
                Map.of("priceType", request.getPriceType(), "amount", request.getAmount(), "evidenceType", request.getEvidenceType()),
                "登记" + PRICE_LABEL.get(request.getPriceType()) + "凭证（" + EVIDENCE_LABEL.get(request.getEvidenceType()) + " " + date + "）："
                        + request.getAmount().stripTrailingZeros().toPlainString() + " 元");
        if (Boolean.TRUE.equals(request.getUpdatePrice()) && !"contract".equals(request.getPriceType())) {
            Map<String, Object> current = jdbcTemplate.queryForMap("SELECT lock_version, cost_price, agreed_price FROM channel_opportunity"
                    + " WHERE id=? AND tenant_id=?", request.getOpportunityId(), tenant);
            OpportunityPriceReqVO prices = new OpportunityPriceReqVO();
            prices.setId(request.getOpportunityId());
            prices.setLockVersion(((Number) current.get("lock_version")).intValue());
            prices.setCostPrice("cost".equals(request.getPriceType()) ? request.getAmount() : (BigDecimal) current.get("cost_price"));
            prices.setAgreedPrice("agreed".equals(request.getPriceType()) ? request.getAmount() : (BigDecimal) current.get("agreed_price"));
            opportunityService.updatePrices(prices);
        }
        return id;
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        List<Long> opportunities = jdbcTemplate.queryForList("SELECT opportunity_id FROM channel_price_evidence WHERE id=? AND tenant_id=? AND deleted=0",
                Long.class, id, tenant());
        if (opportunities.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.requireOpportunity(opportunities.get(0), true);
        jdbcTemplate.update("UPDATE channel_price_evidence SET deleted=1, updater=? WHERE id=? AND tenant_id=?", businessGuard.actor().toString(), id, tenant());
        businessGuard.record(opportunities.get(0), "price_evidence", id, "delete", null, null, "删除价格凭证");
    }

    private static PriceEvidenceRespVO vo(Map<String, Object> row) {
        PriceEvidenceRespVO vo = new PriceEvidenceRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setOpportunityId(((Number) row.get("opportunity_id")).longValue());
        vo.setOpportunityName((String) row.get("opportunity_name"));
        vo.setPriceType((String) row.get("price_type"));
        vo.setAmount((BigDecimal) row.get("amount"));
        vo.setEvidenceType((String) row.get("evidence_type"));
        Object date = row.get("occurred_date");
        vo.setOccurredDate(date instanceof Date sqlDate ? sqlDate.toLocalDate() : date instanceof LocalDate local ? local : null);
        vo.setCounterpart((String) row.get("counterpart"));
        vo.setContent((String) row.get("content"));
        Object files = row.get("file_ids");
        vo.setFileIds(files == null ? null : files.toString());
        vo.setContentHash((String) row.get("content_hash"));
        vo.setRemark((String) row.get("remark"));
        vo.setCreator((String) row.get("creator"));
        Object created = row.get("create_time");
        vo.setCreateTime(created instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : created instanceof java.time.LocalDateTime time ? time : null);
        Object stamped = row.get("stamped_time");
        vo.setStampedTime(stamped instanceof Timestamp timestamp ? timestamp.toLocalDateTime()
                : stamped instanceof java.time.LocalDateTime time ? time : null);
        return vo;
    }

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
