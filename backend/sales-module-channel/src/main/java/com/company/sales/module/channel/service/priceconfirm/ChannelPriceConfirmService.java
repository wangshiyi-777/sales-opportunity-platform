package com.company.sales.module.channel.service.priceconfirm;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.priceconfirm.vo.PriceConfirmConfirmReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 约定价确认函（第 9 条）：按商机约定价生成简短确认函，对方回复确认后存为价格凭证。
 */
@Service
public class ChannelPriceConfirmService {

    private static final List<String> EVIDENCE_TYPES = List.of("document", "chat");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public String letter(Long opportunityId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requireOpportunity(opportunityId, false);
        return buildLetter(opportunityId);
    }

    @Transactional(rollbackFor = Exception.class)
    public Long confirm(PriceConfirmConfirmReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requireOpportunity(request.getOpportunityId(), true);
        if (StrUtil.isBlank(request.getConfirmer())) {
            throw exception(INVALID_CONFIGURATION);
        }
        String evidenceType = StrUtil.blankToDefault(StrUtil.trimToNull(request.getEvidenceType()), "document");
        if (!EVIDENCE_TYPES.contains(evidenceType)) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        String letter = StrUtil.isBlank(request.getLetter()) ? buildLetter(request.getOpportunityId()) : request.getLetter().trim();
        BigDecimal amount = request.getAmount() != null ? request.getAmount() : agreedPrice(request.getOpportunityId(), tenant);
        if (amount == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "该项目还没有约定价，请先填写或登记价格凭证");
        }
        businessGuard.amount(amount, false);
        String key = StrUtil.isBlank(request.getRequestKey()) ? "price-confirm-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_price_evidence WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        String actor = businessGuard.actor().toString();
        String hash = SecureUtil.sha256(letter);
        jdbcTemplate.update("INSERT INTO channel_price_evidence(opportunity_id, price_type, amount, evidence_type, occurred_date,"
                        + " counterpart, content, file_ids, content_hash, remark, request_key, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), "agreed", amount, evidenceType, Date.valueOf(LocalDate.now()),
                StrUtil.maxLength(StrUtil.trimToNull(request.getConfirmer()), 90), letter, null, hash,
                "约定价确认函", key, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_price_evidence WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        businessGuard.record(request.getOpportunityId(), "price_evidence", id, "confirm", null,
                Map.of("amount", amount, "evidenceType", evidenceType),
                "约定价确认：" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString() + " 元（确认人 "
                        + request.getConfirmer().trim() + "）");
        return id;
    }

    private String buildLetter(Long opportunityId) {
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT op.name, op.agreed_price, p.name AS channel_name"
                        + " FROM channel_opportunity op"
                        + " LEFT JOIN channel_party p ON p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id"
                        + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", opportunityId, tenant);
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> row = rows.get(0);
        BigDecimal agreed = (BigDecimal) row.get("agreed_price");
        if (agreed == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "该项目还没有约定价，请先填写或登记价格凭证");
        }
        String counterpart = StrUtil.blankToDefault((String) row.get("channel_name"), "贵方");
        String amount = agreed.setScale(2, RoundingMode.HALF_UP).toPlainString();
        return "约定价确认函\n"
                + "\n"
                + "我方：本公司\n"
                + "对方：" + counterpart + "\n"
                + "项目：" + row.get("name") + "\n"
                + "约定价：" + amount + " 元（人民币）\n"
                + "日期：" + LocalDate.now() + "\n"
                + "\n"
                + "以上为我方与贵方就上述项目达成的约定价，请回复确认。\n"
                + "\n"
                + "（本函由渠道商机管理平台自动生成，请回复「确认」）";
    }

    private BigDecimal agreedPrice(Long opportunityId, Long tenant) {
        List<BigDecimal> values = jdbcTemplate.queryForList("SELECT agreed_price FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", BigDecimal.class, opportunityId, tenant);
        return values.isEmpty() ? null : values.get(0);
    }
}
