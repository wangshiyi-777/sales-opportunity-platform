package com.company.sales.module.channel.service.invoicerecognition;

import com.company.sales.module.channel.util.ChannelJdbc;
import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionConfirmReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionCreateReqVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionRespVO;
import com.company.sales.module.channel.controller.admin.invoicerecognition.vo.InvoiceRecognitionResultVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceIssueReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelVisionRecognizer;
import com.company.sales.module.channel.service.ai.InvoiceVisionFields;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE;

/**
 * 发票照片识别（第 25 条，第 43 条子场景）。
 *
 * <p>上传发票照片后，先调**支持看图的对话模型**（{@link ChannelVisionRecognizer}）读出票面字段，
 * 预填「确认识别结果」表单；人工核对后确认，生成一张正式的 {@code channel_invoice}
 * （经开票服务 saveDraft + issue，受应收计划额度等规则约束）并与识别记录关联。
 *
 * <p><b>降级</b>：没有配置可用看图模型 / 识别失败时，上传登记照常，识别字段留空由用户手工填写。
 */
@Service
public class ChannelInvoiceRecognitionService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelInvoiceService invoiceService;
    @Resource
    private ChannelVisionRecognizer visionRecognizer;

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
                }, ChannelTenantContext.tenantId()).stream().peek(this::stampDuplicateNo).toList();
    }

    /**
     * 同一个发票号以前录过没有：录重了会把同一张票算两次，开票额虚高、回款对不上。
     * 这里只跟「待确认的照片」和「已有正式发票」比，不跟已拒绝的比；也不看金额，
     * 因为号一样就是同一张票，两张连号或金额相同是另一回事。只给外部提示，不拦人。
     */
    private void stampDuplicateNo(InvoiceRecognitionRespVO vo) {
        if (StrUtil.isBlank(vo.getRecognizedNo()) || "rejected".equals(vo.getStatus())) {
            return;
        }
        String no = vo.getRecognizedNo().trim();
        Long otherPending = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_invoice_recognition r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.id<>? AND r.status='pending' AND r.recognized_no=?",
                Long.class, ChannelTenantContext.tenantId(), vo.getId(), no);
        Long issued = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_invoice i"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='issued' AND i.invoice_no=?",
                Long.class, ChannelTenantContext.tenantId(), no);
        long total = (otherPending == null ? 0 : otherPending) + (issued == null ? 0 : issued);
        if (total > 0) {
            vo.setDuplicateNo(no);
        }
    }

    /** 上传发票照片，登记一条待确认记录（识别字段留空待确认时填写 / 由识别结果预填） */
    @Transactional(rollbackFor = Exception.class)
    public Long create(InvoiceRecognitionCreateReqVO request) {
        businessGuard.requirePermission("channel:invoice:create");
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunityForFinance(request.getOpportunityId());
        }
        businessGuard.attachments("[" + request.getFileId() + "]");
        String actor = businessGuard.actor().toString();
        Long id = ChannelJdbc.insertReturningId(jdbcTemplate, "INSERT INTO channel_invoice_recognition(opportunity_id,file_id,status,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,'pending',?,?,?,?)",
                request.getOpportunityId(), request.getFileId(), StrUtil.trimToNull(request.getRemark()),
                actor, actor, ChannelTenantContext.tenantId());
        return id;
    }

    /**
     * 看图识别发票照片：调支持看图的模型读出票面字段，返回给「确认识别结果」表单预填。
     *
     * <p>不落库、不抛错：没有可用看图模型 / 识别失败时返回 {@code recognized=false} 与提示，
     * 上传登记流程照常，由人工填写。
     */
    public InvoiceRecognitionResultVO recognize(Long fileId) {
        businessGuard.requirePermission("channel:invoice:create");
        businessGuard.attachments("[" + fileId + "]");
        ChannelVisionRecognizer.Result<InvoiceVisionFields> result = visionRecognizer.recognize(
                fileId, "invoice-recognition.system.md",
                "请识别这张发票照片，按系统提示的 JSON 结构输出票面字段。", InvoiceVisionFields.class);
        InvoiceRecognitionResultVO vo = new InvoiceRecognitionResultVO();
        vo.setRecognized(result.recognized());
        vo.setMessage(result.message());
        vo.setModelName(result.modelName());
        InvoiceVisionFields fields = result.data();
        if (fields != null) {
            vo.setAmount(ChannelVisionRecognizer.normalizeAmount(fields.getAmount()));
            vo.setInvoiceNo(StrUtil.trimToNull(fields.getInvoiceNo()));
            vo.setInvoiceDate(ChannelVisionRecognizer.normalizeDate(fields.getInvoiceDate()));
            vo.setBuyerName(StrUtil.trimToNull(fields.getBuyerName()));
            vo.setSellerName(StrUtil.trimToNull(fields.getSellerName()));
        }
        return vo;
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
        businessGuard.requireOpportunityForFinance(opportunityId);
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
        // 选第一期还有足够可开票额度的应收计划；额度、合同状态等规则全部交给开票服务校验
        List<Long> plans = jdbcTemplate.queryForList("SELECT p.id FROM channel_receivable_plan p WHERE p.contract_id=? AND p.tenant_id=?"
                        + " AND p.deleted=0 AND p.status='active' AND p.amount - COALESCE((SELECT SUM(i.amount) FROM channel_invoice i"
                        + "   WHERE i.receivable_plan_id=p.id AND i.tenant_id=p.tenant_id AND i.deleted=0 AND i.status IN ('draft','issued')),0) >= ?"
                        + " ORDER BY p.installment_no LIMIT 1",
                Long.class, contractId, tenant, request.getAmount());
        if (plans.isEmpty()) {
            throw new ServiceException(INVALID_REFERENCE.getCode(), "该项目合同没有足够可开票额度的应收计划，请先在合同里补应收计划");
        }
        Long fileId = ((Number) row.get("file_id")).longValue();
        String actor = businessGuard.actor().toString();
        InvoiceSaveReqVO draft = new InvoiceSaveReqVO();
        draft.setReceivablePlanId(plans.get(0));
        draft.setRequestKey("recog-" + request.getId());
        draft.setInvoiceType("normal");
        draft.setAmount(request.getAmount());
        draft.setOwnerUserId(businessGuard.actor());
        draft.setAttachmentFileIds("[" + fileId + "]");
        draft.setRemark("发票照片识别确认生成");
        Long invoiceId = invoiceService.saveDraft(draft);
        InvoiceIssueReqVO issue = new InvoiceIssueReqVO();
        issue.setId(invoiceId);
        issue.setLockVersion(invoiceService.getInvoice(invoiceId).getLockVersion());
        issue.setInvoiceNo(request.getInvoiceNo().trim());
        issue.setIssuedDate(request.getInvoiceDate());
        invoiceService.issue(issue);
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
