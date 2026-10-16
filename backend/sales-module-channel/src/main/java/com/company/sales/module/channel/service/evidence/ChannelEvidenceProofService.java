package com.company.sales.module.channel.service.evidence;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.evidenceproof.vo.EvidenceProofRespVO;
import com.company.sales.module.channel.controller.admin.evidenceproof.vo.EvidenceProofVerifyRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 价格凭证存证（第 54 条）：给凭证内容哈希加时间戳存证，必要时可重算校验。
 */
@Service
public class ChannelEvidenceProofService {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    @Transactional(rollbackFor = Exception.class)
    public EvidenceProofRespVO stamp(Long evidenceId, String remark) {
        businessGuard.requirePermission("channel:debt:create");
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id, opportunity_id, content_hash"
                + " FROM channel_price_evidence WHERE id=? AND tenant_id=? AND deleted=0", evidenceId, tenant);
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> evidence = rows.get(0);
        String contentHash = (String) evidence.get("content_hash");
        if (StrUtil.isBlank(contentHash)) {
            throw exception(INVALID_CONFIGURATION);
        }
        LocalDateTime stamped = LocalDateTime.now().withNano(0);
        String stampedText = stamped.format(FORMATTER);
        String proofHash = SecureUtil.sha256(contentHash + evidenceId + stampedText);
        String actor = businessGuard.actor().toString();
        String audit = JsonUtils.toJsonString(Map.of("actor", actor, "stampedTime", stampedText));
        jdbcTemplate.update("INSERT INTO channel_evidence_proof(evidence_id, content_hash, proof_hash, stamped_time, remark,"
                        + " audit, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?)",
                evidenceId, contentHash, proofHash, Timestamp.valueOf(stamped),
                StrUtil.maxLength(StrUtil.trimToNull(remark), 490), audit, actor, actor, tenant);
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_evidence_proof WHERE tenant_id=? AND evidence_id=?"
                + " AND proof_hash=? ORDER BY id DESC LIMIT 1", Long.class, tenant, evidenceId, proofHash);
        businessGuard.record(((Number) evidence.get("opportunity_id")).longValue(), "price_evidence", evidenceId, "proof",
                null, Map.of("proofHash", proofHash), "价格凭证存证");
        EvidenceProofRespVO vo = new EvidenceProofRespVO();
        vo.setId(id);
        vo.setEvidenceId(evidenceId);
        vo.setContentHash(contentHash);
        vo.setProofHash(proofHash);
        vo.setStampedTime(stamped);
        vo.setRemark(StrUtil.trimToNull(remark));
        vo.setCreator(actor);
        return vo;
    }

    public EvidenceProofVerifyRespVO verify(Long evidenceId) {
        businessGuard.requirePermission("channel:debt:query");
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> evidenceRows = jdbcTemplate.queryForList("SELECT content_hash FROM channel_price_evidence"
                + " WHERE id=? AND tenant_id=? AND deleted=0", evidenceId, tenant);
        if (evidenceRows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        EvidenceProofVerifyRespVO vo = new EvidenceProofVerifyRespVO();
        vo.setEvidenceId(evidenceId);
        vo.setContentHash((String) evidenceRows.get(0).get("content_hash"));
        List<Map<String, Object>> proofs = jdbcTemplate.queryForList("SELECT proof_hash, stamped_time FROM channel_evidence_proof"
                + " WHERE tenant_id=? AND evidence_id=? AND deleted=0 ORDER BY id DESC LIMIT 1", tenant, evidenceId);
        if (proofs.isEmpty()) {
            vo.setStamped(false);
            vo.setMatched(false);
            return vo;
        }
        Map<String, Object> proof = proofs.get(0);
        vo.setStamped(true);
        vo.setProofHash((String) proof.get("proof_hash"));
        Timestamp stampedTime = proof.get("stamped_time") instanceof java.time.LocalDateTime ldt ? Timestamp.valueOf(ldt) : (Timestamp) proof.get("stamped_time");
        LocalDateTime stamped = stampedTime == null ? null : stampedTime.toLocalDateTime().withNano(0);
        vo.setStampedTime(stamped);
        String recomputed = stamped == null ? null
                : SecureUtil.sha256(StrUtil.nullToEmpty(vo.getContentHash()) + evidenceId + stamped.format(FORMATTER));
        vo.setRecomputedHash(recomputed);
        vo.setMatched(recomputed != null && recomputed.equals(vo.getProofHash()));
        return vo;
    }
}
