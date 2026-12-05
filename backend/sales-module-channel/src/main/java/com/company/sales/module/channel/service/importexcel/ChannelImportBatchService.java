package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ImportBatchRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * Excel 导入批次：记录每次导入写了什么、导入前后欠款变化；支持撤回最近一次导入。
 *
 * <p>撤回规则：只能撤回最近一次已应用的批次；批次涉及的商机在导入完成后若有别的改动（时间线有新事件），
 * 视为冲突，默认整批不撤回，可选择跳过冲突项、撤回其余（批次记为部分撤回）。
 * 撤回按执行顺序倒序：新建的商机、合同、开票、到账、跟进作废，应收计划删除，阶段、价格、结算方式、合同金额与签署日期恢复原值。
 * 撤回是唯一允许阶段回退的入口，写 import_revert 事件。
 */
@Slf4j
@Service
public class ChannelImportBatchService {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDebtService debtService;

    /** 同一份文件之前导入（未撤回）的时间 */
    public String duplicateOf(String hash) {
        List<Timestamp> times = jdbcTemplate.queryForList("SELECT applied_time FROM channel_import_batch WHERE tenant_id=? AND deleted=0"
                + " AND file_hash=? AND status<>'reverted' ORDER BY id DESC LIMIT 1", Timestamp.class, tenant(), hash);
        return times.isEmpty() ? null : times.get(0).toLocalDateTime().format(TIME);
    }

    /** 欠款快照：还欠、欠款合计、按渠道还欠；没有欠款查询权限时为空 */
    public Map<String, Object> debtSnapshot() {
        try {
            DebtSummaryRespVO total = debtService.summary();
            Map<String, Object> snapshot = new LinkedHashMap<>();
            snapshot.put("outstanding", total.getOutstandingAmount());
            snapshot.put("owed", total.getOwedAmount());
            snapshot.put("contract", total.getContractAmount());
            snapshot.put("received", total.getReceivedAmount());
            List<Map<String, Object>> channels = new ArrayList<>();
            for (DebtSummaryRespVO channel : debtService.byChannel()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("channelPartyId", channel.getChannelPartyId());
                item.put("channelName", channel.getChannelName());
                item.put("outstanding", channel.getOutstandingAmount());
                channels.add(item);
            }
            snapshot.put("byChannel", channels);
            return snapshot;
        } catch (RuntimeException error) {
            log.info("[debtSnapshot][无法取欠款快照] {}", error.getMessage());
            return null;
        }
    }

    /** 保存批次与逐项变化 */
    public Long save(String fileName, String hash, ExcelImportResultVO result, List<ImportJournal.Change> changes,
                     Map<String, Object> debtBefore, Map<String, Object> debtAfter) {
        String actor = businessGuard.actor().toString();
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("total", result.getTotal());
        stats.put("created", result.getCreated());
        stats.put("updated", result.getUpdated());
        stats.put("unchanged", result.getUnchanged());
        stats.put("skipped", result.getSkipped());
        stats.put("failed", result.getFailed());
        if (result.getStats() != null) {
            stats.putAll(result.getStats());
        }
        return new TransactionTemplate(transactionManager).execute(status -> {
            Long batchId = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                    "INSERT INTO channel_import_batch(file_name, file_hash, status, row_count, stats, debt_before, debt_after,"
                            + " excel_totals, applied_time, creator, updater, tenant_id) VALUES(?,?,'applied',?,?,?,?,?,?,?,?,?)",
                    StrUtil.maxLength(StrUtil.blankToDefault(fileName, "upload.xlsx"), 250), hash, result.getTotal(),
                    JSONUtil.toJsonStr(stats), debtBefore == null ? null : JSONUtil.toJsonStr(debtBefore),
                    debtAfter == null ? null : JSONUtil.toJsonStr(debtAfter),
                    result.getExcelTotals() == null ? null : JSONUtil.toJsonStr(result.getExcelTotals()),
                    Timestamp.valueOf(LocalDateTime.now()), actor, actor, tenant());
            for (ImportJournal.Change change : changes) {
                jdbcTemplate.update("INSERT INTO channel_import_change(batch_id, seq, opportunity_id, import_key, change_type, target_type,"
                                + " target_id, before_value, after_value, message, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                        batchId, change.seq, change.opportunityId, change.importKey, change.type, change.targetType, change.targetId,
                        change.before == null ? null : JSONUtil.toJsonStr(change.before),
                        change.after == null ? null : JSONUtil.toJsonStr(change.after),
                        StrUtil.maxLength(change.message, 490), actor, actor, tenant());
            }
            return batchId;
        });
    }

    // ============================== 查看 ==============================

    public List<ImportBatchRespVO> list() {
        businessGuard.requirePermission("channel:opportunity:import");
        Long latest = latestAppliedId();
        List<ImportBatchRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT b.*, (SELECT COUNT(*) FROM channel_import_change c WHERE c.batch_id=b.id"
                + " AND c.tenant_id=b.tenant_id AND c.deleted=0) AS change_count FROM channel_import_batch b WHERE b.tenant_id=? AND b.deleted=0"
                + " ORDER BY b.id DESC LIMIT 50", tenant())) {
            ImportBatchRespVO vo = batch(row);
            vo.setRevertible("applied".equals(vo.getStatus()) && vo.getId().equals(latest));
            result.add(vo);
        }
        return result;
    }

    public ImportBatchRespVO get(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT b.*, (SELECT COUNT(*) FROM channel_import_change c WHERE c.batch_id=b.id"
                + " AND c.tenant_id=b.tenant_id AND c.deleted=0) AS change_count FROM channel_import_batch b WHERE b.id=? AND b.tenant_id=? AND b.deleted=0",
                id, tenant());
        if (rows.isEmpty()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "导入记录不存在");
        }
        ImportBatchRespVO vo = batch(rows.get(0));
        vo.setRevertible("applied".equals(vo.getStatus()) && vo.getId().equals(latestAppliedId()));
        for (Map<String, Object> change : jdbcTemplate.queryForList("SELECT c.*, op.name AS opportunity_name FROM channel_import_change c"
                + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE c.batch_id=? AND c.tenant_id=? AND c.deleted=0 ORDER BY c.seq", id, tenant())) {
            ImportBatchRespVO.Change item = new ImportBatchRespVO.Change();
            item.setSeq(((Number) change.get("seq")).intValue());
            item.setOpportunityId(change.get("opportunity_id") == null ? null : ((Number) change.get("opportunity_id")).longValue());
            item.setOpportunityName((String) change.get("opportunity_name"));
            item.setChangeType((String) change.get("change_type"));
            item.setMessage((String) change.get("message"));
            item.setReverted(bool(change.get("reverted")));
            vo.getChanges().add(item);
        }
        return vo;
    }

    private ImportBatchRespVO batch(Map<String, Object> row) {
        ImportBatchRespVO vo = new ImportBatchRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setFileName((String) row.get("file_name"));
        vo.setStatus((String) row.get("status"));
        vo.setRowCount(((Number) row.get("row_count")).intValue());
        vo.setChangeCount(((Number) row.get("change_count")).intValue());
        vo.setStats(json(row.get("stats")));
        vo.setDebtBefore(json(row.get("debt_before")));
        vo.setDebtAfter(json(row.get("debt_after")));
        vo.setAppliedTime(time(row.get("applied_time")));
        vo.setRevertedTime(time(row.get("reverted_time")));
        vo.setCreator((String) row.get("creator"));
        return vo;
    }

    /** queryForList 返回的日期列可能是 LocalDateTime 或 Timestamp，统一转换 */
    private static LocalDateTime time(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), java.time.ZoneId.systemDefault());
        }
        throw new IllegalArgumentException("无法转换时间值: " + value.getClass());
    }

    private static Map<String, Object> json(Object value) {
        if (value == null) {
            return null;
        }
        JSONObject object = JSONUtil.parseObj(value.toString());
        return new LinkedHashMap<>(object);
    }

    private Long latestAppliedId() {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM channel_import_batch WHERE tenant_id=? AND deleted=0 AND status<>'reverted'"
                + " ORDER BY id DESC LIMIT 1", Long.class, tenant());
        return ids.isEmpty() ? null : ids.get(0);
    }

    // ============================== 撤回 ==============================

    /** 撤回检查：哪些商机在导入后又被改过（冲突） */
    public ImportBatchRespVO.RevertCheck revertCheck(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        Map<String, Object> batch = requireBatch(id);
        ImportBatchRespVO.RevertCheck check = new ImportBatchRespVO.RevertCheck();
        Long latest = latestAppliedId();
        if (!"applied".equals(batch.get("status")) || !id.equals(latest)) {
            check.setAllowed(false);
            check.setReason("只能撤回最近一次、还没撤回过的导入");
            return check;
        }
        LocalDateTime applied = time(batch.get("applied_time"));
        List<Map<String, Object>> opportunities = jdbcTemplate.queryForList("SELECT DISTINCT c.opportunity_id, op.name FROM channel_import_change c"
                + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id"
                + " WHERE c.batch_id=? AND c.tenant_id=? AND c.deleted=0 AND c.opportunity_id IS NOT NULL", id, tenant());
        int total = 0;
        for (Map<String, Object> opportunity : opportunities) {
            Long opportunityId = ((Number) opportunity.get("opportunity_id")).longValue();
            total++;
            List<String> later = jdbcTemplate.queryForList("SELECT summary FROM channel_event WHERE opportunity_id=? AND tenant_id=? AND deleted=0"
                    + " AND occurred_time>? AND action<>'import_revert' ORDER BY occurred_time LIMIT 3", String.class, opportunityId, tenant(), applied);
            if (!later.isEmpty()) {
                ImportBatchRespVO.Conflict conflict = new ImportBatchRespVO.Conflict();
                conflict.setOpportunityId(opportunityId);
                conflict.setOpportunityName((String) opportunity.get("name"));
                conflict.setLaterChanges(later);
                check.getConflicts().add(conflict);
            }
        }
        check.setAllowed(true);
        check.setOpportunityCount(total);
        check.setChangeCount(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_import_change WHERE batch_id=? AND tenant_id=? AND deleted=0",
                Integer.class, id, tenant()));
        return check;
    }

    /**
     * 撤回导入：有冲突且未选择跳过时整批不动；每个商机一个事务，失败的记入结果、不影响其他商机。
     *
     * @return 撤回结果说明
     */
    public ImportBatchRespVO.RevertResult revert(Long id, boolean skipConflicts) {
        ImportBatchRespVO.RevertCheck check = revertCheck(id);
        if (!check.isAllowed()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), check.getReason());
        }
        if (!check.getConflicts().isEmpty() && !skipConflicts) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), check.getConflicts().size()
                    + " 个项目在导入后又改过，不能整批撤回；可以选择跳过这些项目、撤回其余");
        }
        java.util.Set<Long> skipped = new java.util.HashSet<>();
        check.getConflicts().forEach(conflict -> skipped.add(conflict.getOpportunityId()));
        List<Map<String, Object>> changes = jdbcTemplate.queryForList("SELECT * FROM channel_import_change WHERE batch_id=? AND tenant_id=?"
                + " AND deleted=0 AND reverted=0 ORDER BY seq DESC", id, tenant());
        Map<Long, List<Map<String, Object>>> byOpportunity = new LinkedHashMap<>();
        List<Map<String, Object>> parties = new ArrayList<>();
        for (Map<String, Object> change : changes) {
            if ("create_party".equals(change.get("change_type"))) {
                parties.add(change);
                continue;
            }
            Long opportunityId = change.get("opportunity_id") == null ? 0L : ((Number) change.get("opportunity_id")).longValue();
            byOpportunity.computeIfAbsent(opportunityId, key -> new ArrayList<>()).add(change);
        }
        ImportBatchRespVO.RevertResult result = new ImportBatchRespVO.RevertResult();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        for (Map.Entry<Long, List<Map<String, Object>>> entry : byOpportunity.entrySet()) {
            if (skipped.contains(entry.getKey())) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            try {
                transaction.executeWithoutResult(status -> revertOpportunity(id, entry.getKey(), entry.getValue()));
                result.setReverted(result.getReverted() + 1);
            } catch (RuntimeException error) {
                result.setFailed(result.getFailed() + 1);
                result.getErrors().add("商机 " + entry.getKey() + "：" + error.getMessage());
                log.warn("[revert][批次 {} 商机 {} 撤回失败]", id, entry.getKey(), error);
            }
        }
        for (Map<String, Object> party : parties) {
            transaction.executeWithoutResult(status -> revertParty(id, party));
        }
        boolean partial = result.getSkipped() > 0 || result.getFailed() > 0;
        jdbcTemplate.update("UPDATE channel_import_batch SET status=?, reverted_time=?, updater=? WHERE id=? AND tenant_id=?",
                partial ? "partial" : "reverted", Timestamp.valueOf(LocalDateTime.now()), businessGuard.actor().toString(), id, tenant());
        result.setStatus(partial ? "partial" : "reverted");
        return result;
    }

    private void revertOpportunity(Long batchId, Long opportunityId, List<Map<String, Object>> changes) {
        if (opportunityId != 0L) {
            businessGuard.lockOpportunity(opportunityId);
        }
        String actor = businessGuard.actor().toString();
        String suffix = "~rv" + batchId;
        boolean followUpsTouched = false;
        List<String> done = new ArrayList<>();
        for (Map<String, Object> change : changes) {
            String type = (String) change.get("change_type");
            Long target = change.get("target_id") == null ? null : ((Number) change.get("target_id")).longValue();
            JSONObject before = change.get("before_value") == null ? new JSONObject() : JSONUtil.parseObj(change.get("before_value").toString());
            switch (type) {
                case "create_opportunity" -> {
                    jdbcTemplate.update("DELETE FROM channel_opportunity_party WHERE opportunity_id=? AND tenant_id=?", target, tenant());
                    jdbcTemplate.update("UPDATE channel_opportunity SET deleted=1, import_key=NULL, code=CONCAT(LEFT(code, 50), ?), updater=?"
                            + " WHERE id=? AND tenant_id=?", suffix, actor, target, tenant());
                }
                case "settlement" -> jdbcTemplate.update("UPDATE channel_opportunity SET settlement_method=?, collection_party_id=?,"
                                + " lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=?",
                        before.getStr("settlementMethod"), before.getLong("collectionPartyId"), actor, target, tenant());
                case "retained" -> jdbcTemplate.update("UPDATE channel_opportunity SET retained_profit=?, lock_version=lock_version+1, updater=?"
                        + " WHERE id=? AND tenant_id=?", decimal(before.getStr("retainedProfit")), actor, target, tenant());
                case "price" -> jdbcTemplate.update("UPDATE channel_opportunity SET cost_price=?, agreed_price=?, lock_version=lock_version+1,"
                                + " updater=? WHERE id=? AND tenant_id=?", decimal(before.getStr("costPrice")), decimal(before.getStr("agreedPrice")),
                        actor, target, tenant());
                case "stage" -> {
                    String closed = before.getStr("closedTime");
                    jdbcTemplate.update("UPDATE channel_opportunity SET stage=?, closed_time=?, close_reason=?, lock_version=lock_version+1,"
                                    + " updater=? WHERE id=? AND tenant_id=?", before.getStr("stage"),
                            closed == null ? null : Timestamp.valueOf(closed),
                            before.getStr("closeReason"), actor, target, tenant());
                }
                case "follow_up" -> {
                    jdbcTemplate.update("UPDATE channel_follow_up SET deleted=1, updater=? WHERE id=? AND tenant_id=?", actor, target, tenant());
                    followUpsTouched = true;
                }
                case "create_contract" -> jdbcTemplate.update("UPDATE channel_contract SET deleted=1, code=CONCAT(LEFT(code, 50), ?), updater=?"
                        + " WHERE id=? AND tenant_id=?", suffix, actor, target, tenant());
                case "contract_amount" -> {
                    BigDecimal amount = decimal(before.getStr("amount"));
                    jdbcTemplate.update("UPDATE channel_contract SET amount=?, lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=?",
                            amount, actor, target, tenant());
                    Long plan = before.getLong("planId");
                    if (plan != null) {
                        jdbcTemplate.update("UPDATE channel_receivable_plan SET amount=?, lock_version=lock_version+1 WHERE id=? AND tenant_id=?",
                                amount, plan, tenant());
                    }
                }
                case "contract_date" -> jdbcTemplate.update("UPDATE channel_contract SET signed_date=?, remark=?, updater=? WHERE id=? AND tenant_id=?",
                        java.sql.Date.valueOf(before.getStr("signedDate").substring(0, 10)), before.getStr("remark"), actor, target, tenant());
                case "create_plan" -> jdbcTemplate.update("DELETE FROM channel_receivable_plan WHERE id=? AND tenant_id=?", target, tenant());
                case "create_project" -> {
                    jdbcTemplate.update("UPDATE channel_project_scope SET deleted=1, updater=? WHERE project_id=? AND tenant_id=?", actor, target, tenant());
                    jdbcTemplate.update("UPDATE channel_project SET deleted=1, code=CONCAT(LEFT(code, 50), ?), updater=?"
                            + " WHERE id=? AND tenant_id=? AND deleted=0", suffix, actor, target, tenant());
                }
                case "invoice" -> jdbcTemplate.update("UPDATE channel_invoice SET deleted=1, code=CONCAT(LEFT(code, 50), ?),"
                        + " request_key=CONCAT(LEFT(request_key, 80), ?), updater=? WHERE id=? AND tenant_id=?", suffix, suffix, actor, target, tenant());
                case "receipt" -> {
                    jdbcTemplate.update("UPDATE channel_receipt_allocation SET deleted=1, request_key=CONCAT(LEFT(request_key, 80), ?), updater=?"
                            + " WHERE receipt_id=? AND tenant_id=? AND deleted=0", suffix, actor, target, tenant());
                    jdbcTemplate.update("UPDATE channel_receipt SET deleted=1, code=CONCAT(LEFT(code, 50), ?), request_key=CONCAT(LEFT(request_key, 80), ?),"
                            + " updater=? WHERE id=? AND tenant_id=?", suffix, suffix, actor, target, tenant());
                }
                default -> log.warn("[revert][未知变化类型 {}]", type);
            }
            jdbcTemplate.update("UPDATE channel_import_change SET reverted=1, updater=? WHERE id=? AND tenant_id=?", actor, change.get("id"), tenant());
            done.add(StrUtil.blankToDefault((String) change.get("message"), type));
        }
        if (opportunityId != 0L) {
            if (followUpsTouched) {
                jdbcTemplate.update("UPDATE channel_opportunity op SET last_follow_up_time=(SELECT MAX(f.occurred_time) FROM channel_follow_up f"
                        + " WHERE f.opportunity_id=op.id AND f.tenant_id=op.tenant_id AND f.deleted=0) WHERE op.id=? AND op.tenant_id=?",
                        opportunityId, tenant());
            }
            Map<String, Object> after = new HashMap<>();
            after.put("batchId", batchId);
            after.put("reverted", done.size());
            businessGuard.record(opportunityId, "opportunity", opportunityId, "import_revert", null, after,
                    "撤回 Excel 导入（批次 " + batchId + "）：" + StrUtil.maxLength(String.join("；", done), 400));
        }
    }

    /** 导入时新建的主体：没有被其他记录引用时作废，否则保留 */
    private void revertParty(Long batchId, Map<String, Object> change) {
        Long partyId = ((Number) change.get("target_id")).longValue();
        Integer references = jdbcTemplate.queryForObject("SELECT (SELECT COUNT(*) FROM channel_opportunity WHERE tenant_id=? AND deleted=0"
                        + " AND (primary_channel_party_id=? OR collection_party_id=?))"
                        + " + (SELECT COUNT(*) FROM channel_opportunity_party WHERE tenant_id=? AND party_id=?)"
                        + " + (SELECT COUNT(*) FROM channel_contract WHERE tenant_id=? AND deleted=0 AND settlement_channel_party_id=?)"
                        + " + (SELECT COUNT(*) FROM channel_receipt WHERE tenant_id=? AND deleted=0 AND payer_party_id=?)"
                        + " + (SELECT COUNT(*) FROM channel_receivable_plan WHERE tenant_id=? AND deleted=0 AND payer_party_id=?)",
                Integer.class, tenant(), partyId, partyId, tenant(), partyId, tenant(), partyId, tenant(), partyId, tenant(), partyId);
        if (references != null && references == 0) {
            jdbcTemplate.update("UPDATE channel_party SET deleted=1, code=CONCAT(LEFT(code, 50), ?), updater=? WHERE id=? AND tenant_id=?",
                    "~rv" + batchId, businessGuard.actor().toString(), partyId, tenant());
        }
        jdbcTemplate.update("UPDATE channel_import_change SET reverted=1 WHERE id=? AND tenant_id=?", change.get("id"), tenant());
    }

    private Map<String, Object> requireBatch(Long id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT * FROM channel_import_batch WHERE id=? AND tenant_id=? AND deleted=0",
                id, tenant());
        if (rows.isEmpty()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "导入记录不存在");
        }
        return rows.get(0);
    }

    private static BigDecimal decimal(String value) {
        return StrUtil.isBlank(value) ? null : new BigDecimal(value);
    }

    private static boolean bool(Object value) {
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        if (value instanceof byte[] bytes) {
            return bytes.length > 0 && bytes[0] != 0;
        }
        return false;
    }

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
