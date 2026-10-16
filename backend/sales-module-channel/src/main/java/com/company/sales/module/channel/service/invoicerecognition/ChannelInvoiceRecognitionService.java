package com.company.sales.module.channel.service.invoicerecognition;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionConfirmReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionCreateReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE;

/**
 * 发票照片识别（第 25 条，第 43 条子场景）。
 *
 * <p><b>限制说明</b>：本仓库未接入多模态/OCR 模型，上传发票照片后仅落库为「待确认」记录，
 * 金额、发票号码、开票日期由用户在确认表单中手工填写；确认时生成一张正式的
 * {@code channel_invoice}（状态 issued）并与识别记录关联。
 */
@Service
public class ChannelInvoiceRecognitionService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<InvoiceRecognitionRespVO> list() {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT r.*, op.name AS opportunity_name FROM channel_invoice_recognition r"
                        + " LEFT JOIN channel_opportunity op ON op.id=r.opportunity_id AND op.tenant_id=r.tenant_id"
                        + " WHERE r.tenant_id=? AND r.deleted=0 ORDER BY r.id DESC",
                (rs, index) -> {
                    InvoiceRecognitionRespVO vo = new InvoiceRecognitionRespVO();
                    vo.setId(rs.getLong("id"));
                    vo.setOpportunityId(rs.getObject("opportunity_id") == null ? null : rs.getLong("opportunity_id"));
                    vo.setOpportunityName(rs.getString("opportunity_name"));
                    vo.setFileId(rs.getLong("file_id"));
                    vo.setRecognizedAmount(rs.getBigDecimal("recognized_amount"));
                    vo.setRecognizedNo(rs.getString("recognized_no"));
                    Date date = rs.getDate("recognized_date");
                    vo.setRecognizedDate(date == null ? null : date.toLocalDate());
                    vo.setStatus(rs.getString("status"));
                    vo.setConfirmedInvoiceId(rs.getObject("confirmed_invoice_id") == null ? null : rs.getLong("confirmed_invoice_id"));
                    vo.setRemark(rs.getString("remark"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    /** 上传发票照片，登记一条待确认记录（无 OCR 模型，识别字段留空待人工填写） */
    @Transactional(rollbackFor = Exception.class)
    public Long create(InvoiceRecognitionCreateReqVO request) {
        businessGuard.requirePermission("channel:invoice:create");
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), true);
        }
        businessGuard.attachments("[" + request.getFileId() + "]");
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_invoice_recognition(opportunity_id,file_id,status,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,'pending',?,?,?,?)",
                request.getOpportunityId(), request.getFileId(), StrUtil.trimToNull(request.getRemark()),
                actor, actor, ChannelTenantContext.tenantId());
        return jdbcTemplate.queryForObject("SELECT id FROM channel_invoice_recognition WHERE tenant_id=? AND creator=?"
                + " ORDER BY id DESC LIMIT 1", Long.class, ChannelTenantContext.tenantId(), actor);
    }

    /** 确认识别结果：生成正式开票记录并回填识别记录 */
    @Transactional(rollbackFor = Exception.class)
    public Long confirm(InvoiceRecognitionConfirmReqVO request) {
        businessGuard.requirePermission("channel:invoice:create");
        Map<String, Object> row = requireRecord(request.getId());
        if (!"pending".equals(String.valueOf(row.get("status")))) {
            throw exception(INVALID_STATE);
        }
        Long opportunityId = request.getOpportunityId() != null ? request.getOpportunityId()
                : (row.get("opportunity_id") == null ? null : ((Number) row.get("opportunity_id")).longValue());
        if (opportunityId == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        businessGuard.requireOpportunity(opportunityId, true);
        businessGuard.amount(request.getAmount(), true);
        Long tenant = ChannelTenantContext.tenantId();
        List<Long> contracts = jdbcTemplate.queryForList("SELECT id FROM channel_contract WHERE opportunity_id=? AND tenant_id=?"
                        + " AND deleted=0 AND kind='own' AND status IN ('signed','terminated')"
                        + " ORDER BY signed_date IS NULL, signed_date DESC, id DESC LIMIT 1",
                Long.class, opportunityId, tenant);
        if (contracts.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Long contractId = contracts.get(0);
        List<Long> plans = jdbcTemplate.queryForList("SELECT id FROM channel_receivable_plan WHERE contract_id=? AND tenant_id=?"
                        + " AND deleted=0 AND status='active' ORDER BY installment_no LIMIT 1",
                Long.class, contractId, tenant);
        if (plans.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Long planId = plans.get(0);
        Long fileId = ((Number) row.get("file_id")).longValue();
        String actor = businessGuard.actor().toString();
        String requestKey = "recog-" + request.getId();
        String code = "INV" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS"));
        jdbcTemplate.update("INSERT INTO channel_invoice(opportunity_id,contract_id,receivable_plan_id,code,request_key,invoice_no,"
                        + "invoice_type,buyer_party_id,amount,currency,issued_date,status,owner_user_id,attachment_file_ids,remark,"
                        + "creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,'normal',NULL,?,'CNY',?,'issued',?,?,?,?,?,?)",
                opportunityId, contractId, planId, code, requestKey, request.getInvoiceNo().trim(),
                request.getAmount(), Date.valueOf(request.getInvoiceDate()), businessGuard.actor(),
                "[" + fileId + "]", "发票照片识别确认生成", actor, actor, tenant);
        Long invoiceId = jdbcTemplate.queryForObject("SELECT id FROM channel_invoice WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, requestKey);
        jdbcTemplate.update("UPDATE channel_invoice_recognition SET status='confirmed',opportunity_id=?,recognized_amount=?,"
                        + "recognized_no=?,recognized_date=?,confirmed_invoice_id=?,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                opportunityId, request.getAmount(), request.getInvoiceNo().trim(), Date.valueOf(request.getInvoiceDate()),
                invoiceId, actor, request.getId(), tenant);
        businessGuard.record(opportunityId, "invoice", invoiceId, "recognize_confirm", null,
                Map.of("amount", request.getAmount(), "invoiceNo", request.getInvoiceNo()), "发票照片识别确认生成开票");
        return invoiceId;
    }

    /** 拒绝识别记录：不生成开票，仅标记 rejected */
    @Transactional(rollbackFor = Exception.class)
    public void reject(Long id) {
        businessGuard.requirePermission("channel:invoice:create");
        int updated = jdbcTemplate.update("UPDATE channel_invoice_recognition SET status='rejected',updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0 AND status='pending'",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private Map<String, Object> requireRecord(Long id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM channel_invoice_recognition"
                + " WHERE id=? AND tenant_id=? AND deleted=0", id, ChannelTenantContext.tenantId());
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        return rows.get(0);
    }
}
