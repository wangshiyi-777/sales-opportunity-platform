package com.company.sales.module.channel.service.collection;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.PLAN_SETTLED;

@Service
public class ChannelReceivableCollectionService {

    public record SaveRequest(@NotNull Long receivablePlanId, Long contactId, @NotNull LocalDate logDate,
                              @NotBlank @Size(max = 16) String way, @Size(max = 32) String result,
                              @NotBlank @Size(max = 6000) String content, LocalDate promisedPayDate, String fileIds,
                              @NotBlank @Size(max = 100) String requestKey) {}

    /** 催款材料包里最多带几个附件 */
    private static final int PACK_ATTACHMENT_COUNT = 200;
    /** 催款材料包附件合计上限（字节） */
    private static final long PACK_ATTACHMENT_BYTES = 60L * 1024 * 1024;

    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private FileApi fileApi;

    public List<Map<String, Object>> list(Long planId) {
        businessGuard.requirePermission("channel:collection:query");
        var plan = plan(planId);
        businessGuard.requireOpportunity(((Number) plan.get("opportunity_id")).longValue(), false);
        // 带上登记时间，不只是「哪天催的」：同一天补录几条时，先看时间顺序才分得清前后
        return jdbcTemplate.queryForList("SELECT id, contact_id contactId, log_date logDate, way, result, content,"
                        + " promised_pay_date promisedPayDate, promise_status promiseStatus, file_ids fileIds, creator,"
                        + " create_time createTime"
                        + " FROM channel_receivable_collection WHERE receivable_plan_id=? AND tenant_id=? AND deleted=0"
                        + " ORDER BY log_date DESC,id DESC", planId, tenant());
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public Long create(SaveRequest request) {
        businessGuard.requirePermission("channel:collection:manage");
        var before = plan(request.receivablePlanId());
        Long opportunityId = ((Number) before.get("opportunity_id")).longValue();
        // 催收是商务动作（collection:manage），不属于财务写范围，回退到通用写锁。
        businessGuard.lockOpportunity(opportunityId);
        var plan = plan(request.receivablePlanId());
        Long contractId = ((Number) plan.get("contract_id")).longValue();
        var existing = jdbcTemplate.queryForList("SELECT id,receivable_plan_id FROM channel_receivable_collection"
                + " WHERE request_key=? AND tenant_id=? AND deleted=0", request.requestKey(), tenant());
        if (!existing.isEmpty()) {
            if (((Number) existing.getFirst().get("receivable_plan_id")).longValue() != request.receivablePlanId()) {
                throw exception(IDEMPOTENCY_CONFLICT);
            }
            return ((Number) existing.getFirst().get("id")).longValue();
        }
        businessGuard.contact(request.contactId(), opportunityId);
        businessGuard.attachments(request.fileIds());
        if (request.promisedPayDate() != null && request.promisedPayDate().isBefore(request.logDate())) {
            throw exception(INVALID_CONFIGURATION);
        }
        String actor = businessGuard.actor().toString();
        var amount = (java.math.BigDecimal) plan.get("outstanding");
        // 这一期已经收清（或全部被扣减）：对方再说「下个月给」只是口头，不是一笔真承诺。
        // 以前这里直接记 fulfilled，列表看着像「已兑现」，实际是压根没有可兑的钱。
        if (request.promisedPayDate() != null && amount.signum() <= 0) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_STATE.getCode(),
                    "这一期已经收清了，记不下还款承诺；如果对方说的是别的期次，换到那一期再记");
        }
        String status = request.promisedPayDate() == null ? null : "open";
        // GeneratedKeyHolder 已经验证可用（ChannelJdbc），这里用它代替「再 SELECT LAST_INSERT_ID()」：
        // 多一次往返、还依赖连接在同一事务上，没必要。
        Long id = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_receivable_collection (opportunity_id,contract_id,receivable_plan_id,contact_id,"
                        + " log_date,way,result,content,promised_pay_date,promise_status,file_ids,request_key,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                opportunityId, contractId, request.receivablePlanId(), request.contactId(), request.logDate(), request.way(),
                request.result(), request.content(), request.promisedPayDate(), status, request.fileIds(), request.requestKey(), actor, actor, tenant());
        businessGuard.record(opportunityId, "receivable_collection", id, "create", null, null, "登记正式合同催收记录");
        return id;
    }

    public void writePack(Long opportunityId, OutputStream output) throws IOException {
        businessGuard.requirePermission("channel:collection:query");
        businessGuard.requirePermission("channel:finance:contract");
        businessGuard.requireOpportunity(opportunityId, false);
        Map<String, List<Map<String, Object>>> pack = new LinkedHashMap<>();
        pack.put("合同", records("SELECT id,name,external_no,signed_date,amount,attachment_file_ids file_ids FROM channel_contract"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND kind='own' AND status IN ('signed','terminated')", opportunityId));
        pack.put("应收期次", records("SELECT p.id,p.contract_id,p.name,p.amount,p.due_date FROM channel_receivable_plan p JOIN channel_contract c"
                + " ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                + " WHERE c.opportunity_id=? AND c.tenant_id=? AND p.deleted=0 AND p.status='active'", opportunityId));
        pack.put("验收单", records("SELECT a.id,a.name,a.completed_time,a.attachment_file_ids file_ids"
                + " FROM channel_acceptance a JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id AND p.deleted=0"
                + " WHERE p.opportunity_id=? AND p.tenant_id=? AND a.deleted=0 AND a.status='passed'", opportunityId));
        pack.put("发票", records("SELECT id,contract_id,invoice_no,issued_date,amount,status,attachment_file_ids file_ids FROM channel_invoice"
                + " WHERE opportunity_id=? AND tenant_id=? AND deleted=0 AND status IN ('issued','red_offset')", opportunityId));
        pack.put("催收记录", records("SELECT id,receivable_plan_id,log_date,way,result,content,promised_pay_date,promise_status,file_ids"
                + " FROM channel_receivable_collection WHERE opportunity_id=? AND tenant_id=? AND deleted=0 ORDER BY log_date,id", opportunityId));
        // 去对账时对方最常问「我上次说的什么时候还、你说我们欠多少」：把还款承诺与已收一并带上，
        // 免得财务再开另一个页面手工抄。金额口径与欠款页一致（通道费只解释差额、还款只冲减总额）。
        // 承诺是按渠道记的：取这单主渠道在该租户下的全部承诺（原生 SQL 显式带租户与软删）
        Long channelPartyId = jdbcTemplate.queryForList("SELECT primary_channel_party_id FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", Long.class, opportunityId, tenant())
                .stream().filter(java.util.Objects::nonNull).findFirst().orElse(null);
        List<Map<String, Object>> promises = channelPartyId != null && businessGuard.hasPermission("channel:debt:query")
                ? records("SELECT dp.id,dp.contact_name,dp.amount,dp.promised_date,dp.made_date,dp.status,"
                        + "dp.fulfilled_amount,dp.fulfilled_date,dp.source FROM channel_debt_promise dp"
                        + " WHERE dp.channel_party_id=? AND dp.tenant_id=? AND dp.deleted=0"
                        + " ORDER BY dp.promised_date,dp.id", channelPartyId)
                : List.of();
        pack.put("还款承诺", promises);
        pack.put("到账", records("SELECT r.id,r.code,r.amount,r.received_time,r.status FROM channel_receipt r"
                + " WHERE r.opportunity_id=? AND r.tenant_id=? AND r.deleted=0 AND r.status='confirmed'"
                + " ORDER BY r.received_time,r.id", opportunityId));
        try (ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            Set<Long> addedFiles = new LinkedHashSet<>();
            // 四期（B-34）：原来把所有附件整个读进内存、也没有数量上限，文件一多就把堆撑爆。
            // 现在是边读边写进 zip 流，单个附件只占一块缓冲；为避免包大到发不出去，最多带 200 个、合计 60MB，
            // 超出的在清单 JSON 外单独写一个「说明.txt」讲清楚还差多少，人一看就知道要不要单独去要。
            long budget = PACK_ATTACHMENT_BYTES;
            int omitted = 0;
            for (var section : pack.entrySet()) {
                zip.putNextEntry(new ZipEntry(section.getKey() + ".json"));
                zip.write(JsonUtils.toJsonString(section.getValue()).getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
                for (var row : section.getValue()) {
                    if (!(row.get("file_ids") instanceof String ids)) {
                        continue;
                    }
                    List<?> files = JsonUtils.parseObject(ids, List.class);
                    for (Object entry : files) {
                        if (!(entry instanceof Number file) || !addedFiles.add(file.longValue())) {
                            continue;
                        }
                        if (addedFiles.size() > PACK_ATTACHMENT_COUNT) {
                            omitted++;
                            continue;
                        }
                        Long fileId = file.longValue();
                        var meta = fileApi.getFile(fileId);
                        if (meta == null || (meta.getSize() != null && meta.getSize() > budget)) {
                            omitted++;
                            continue;
                        }
                        // 逐个读、读完立刻写进 zip 并丢掉这副本：同一时刻内存里只有一个附件
                        byte[] content = fileApi.getFileContent(fileId);
                        if (content == null) {
                            omitted++;
                            continue;
                        }
                        budget -= content.length;
                        zip.putNextEntry(new ZipEntry("附件/" + fileId));
                        try (InputStream in = new ByteArrayInputStream(content)) {
                            in.transferTo(zip);
                        }
                        zip.closeEntry();
                    }
                }
            }
            if (omitted > 0) {
                zip.putNextEntry(new ZipEntry("说明.txt"));
                zip.write(("为控制材料包大小，另有 " + omitted + " 个附件没有放进包里（单个包最多 "
                        + PACK_ATTACHMENT_COUNT + " 个、合计 " + (PACK_ATTACHMENT_BYTES / 1024 / 1024)
                        + "MB）。请到该商机的合同与开票附件里单独下载。").getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
    }

    private Map<String, Object> plan(Long planId) {
        return jdbcTemplate.queryForList("SELECT p.contract_id,c.opportunity_id,GREATEST(p.amount-" + PLAN_SETTLED + ",0) outstanding"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                        + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'", planId, tenant())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
    }

    private List<Map<String, Object>> records(String sql, Long opportunityId) {
        return jdbcTemplate.queryForList(sql, opportunityId, tenant());
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
