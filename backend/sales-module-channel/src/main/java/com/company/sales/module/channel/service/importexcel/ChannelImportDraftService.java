package com.company.sales.module.channel.service.importexcel;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import com.company.sales.framework.security.core.util.SecurityFrameworkUtils;
import com.company.sales.framework.security.core.LoginUser;
import com.company.sales.module.channel.controller.admin.importexcel.vo.ExcelImportResultVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import com.company.sales.module.channel.service.importexcel.ai.AiRowInterpreter;
import com.company.sales.module.channel.service.importexcel.ai.ImportRowSource;
import com.company.sales.module.channel.service.importexcel.ai.InterpretedRow;
import com.company.sales.module.channel.service.importexcel.ai.RowValidator;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 导入草稿：上传后后台解析（规则 + AI + 校验），用户逐行确认后再提交。
 *
 * <p>AI 只出草稿、不写业务数据；提交走现有导入写入流程。解析在固定线程池里跑，线程里手工架设租户与登录用户。
 */
@Slf4j
@Service
public class ChannelImportDraftService {

    private static final int BATCH_SIZE = 15;

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource @org.springframework.context.annotation.Lazy private com.company.sales.module.channel.service.delivery.ChannelDeliveryService deliveryService;
    @Resource private ImportRowSource rowSource;
    @Resource private AiRowInterpreter aiInterpreter;
    @Resource private RowValidator validator;
    @Resource private ChannelExcelImportService excelImportService;

    /** 后台解析线程池（Spring 托管、有界队列、优雅停机，R6-15） */
    @org.springframework.beans.factory.annotation.Qualifier("channelImportDraftExecutor")
    @Resource
    private org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor pool;

    /** 上传文件，建草稿并开始后台解析 */
    @Transactional(rollbackFor = Exception.class)
    public Long create(byte[] bytes, String fileName, Long userId) {
        businessGuard.requirePermission("channel:opportunity:import");
        // 模型卡住或中途重启会留下永远「解析中」的草稿；超过 30 分钟自动标失败，否则再也建不了新草稿
        jdbcTemplate.update("UPDATE channel_import_draft SET status='failed', error='解析超时（超过 30 分钟没完成），请重新导入'"
                        + " WHERE tenant_id=? AND deleted=0 AND status='parsing' AND creator=?"
                        + " AND create_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE)",
                ChannelTenantContext.tenantId(), String.valueOf(userId));
        Long parsing = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_import_draft WHERE tenant_id=? AND deleted=0"
                + " AND status='parsing' AND creator=?", Long.class, ChannelTenantContext.tenantId(), String.valueOf(userId));
        if (parsing != null && parsing > 0) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "你已有一个正在解析的导入草稿，请稍后再试");
        }
        String hash = cn.hutool.crypto.digest.DigestUtil.sha256Hex(bytes);
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement("INSERT INTO channel_import_draft"
                    + "(file_name, file_hash, status, total_rows, done_rows, model_id, prompt_version, creator, updater, tenant_id)"
                    + " VALUES(?,?, 'parsing', 0, 0, 0, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS);
            statement.setString(1, fileName);
            statement.setString(2, hash);
            statement.setString(3, AiRowInterpreter.PROMPT_VERSION);
            statement.setString(4, String.valueOf(userId));
            statement.setString(5, String.valueOf(userId));
            statement.setLong(6, ChannelTenantContext.tenantId());
            return statement;
        }, keyHolder);
        Long draftId = keyHolder.getKey().longValue();
        Long tenantId = ChannelTenantContext.tenantId();
        try {
            pool.submit(() -> runParse(draftId, bytes, fileName, userId, tenantId));
        } catch (java.util.concurrent.RejectedExecutionException rejected) {
            // 队列满：把刚建的草稿标失败，避免永远「解析中」（P1-9）
            jdbcTemplate.update("UPDATE channel_import_draft SET status='failed', error=? WHERE tenant_id=? AND id=?",
                    "解析队列已满，请稍后重新导入", tenantId, draftId);
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "解析队列已满，请稍后重新导入");
        }
        return draftId;
    }

    /** 后台解析：读表 → 规则解析 → AI 分批 → 校验 → 落 draft_row */
    private void runParse(Long draftId, byte[] bytes, String fileName, Long userId, Long tenantId) {
        try {
            TenantContextHolder.setTenantId(tenantId);
            LoginUser loginUser = new LoginUser();
            loginUser.setId(userId);
            loginUser.setUserType(2);
            loginUser.setTenantId(tenantId);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(loginUser, null, List.of()));
            parse(draftId, bytes, fileName);
        } catch (Exception error) {
            log.warn("[ChannelImportDraftService][解析草稿({})失败：{}]", draftId, error.getMessage());
            jdbcTemplate.update("UPDATE channel_import_draft SET status='failed', error=? WHERE id=?", StrUtil.maxLength(error.getMessage(), 990), draftId);
        } finally {
            SecurityContextHolder.clearContext();
            TenantContextHolder.clear();
        }
    }

    private void parse(Long draftId, byte[] bytes, String fileName) throws Exception {
        Long tenantId = ChannelTenantContext.tenantId();
        List<ImportRowSource.RawRow> rawRows = rowSource.read(new ByteArrayInputStream(bytes));
        List<ChannelExcelImportService.ExcelRow> ruleRows = excelImportService.parse(new ByteArrayInputStream(bytes), new ArrayList<>());
        Map<String, ChannelExcelImportService.ExcelRow> ruleByKey = new HashMap<>();
        for (ChannelExcelImportService.ExcelRow row : ruleRows) {
            ruleByKey.put(row.sheet + "#" + row.rowNo, row);
        }
        jdbcTemplate.update("UPDATE channel_import_draft SET total_rows=? WHERE id=?", rawRows.size(), draftId);

        LocalDate importDate = LocalDate.now();
        Map<String, InterpretedRow> aiByKey = new HashMap<>();
        List<ChannelAgentLlmClient.LlmResult> llmResults = new ArrayList<>();
        StringBuilder aiWarning = new StringBuilder();
        for (int from = 0; from < rawRows.size(); from += BATCH_SIZE) {
            List<ImportRowSource.RawRow> batch = new ArrayList<>(rawRows.subList(from, Math.min(rawRows.size(), from + BATCH_SIZE)));
            AiRowInterpreter.BatchResult result = aiInterpreter.interpret(batch, importDate);
            llmResults.add(result.llm());
            // 每行带工作表名与行号：按这两项对应，数量或行号对不上就整批退回规则解析
            if (!align(batch, result.rows(), aiByKey) && aiWarning.length() == 0) {
                aiWarning.append("AI 返回的行与工作表/行号对不上，相关行改用规则解析");
            }
            jdbcTemplate.update("UPDATE channel_import_draft SET done_rows=? WHERE id=?", Math.min(rawRows.size(), from + BATCH_SIZE), draftId);
        }
        Long modelId = llmResults.stream().filter(java.util.Objects::nonNull).map(ChannelAgentLlmClient.LlmResult::modelId)
                .filter(java.util.Objects::nonNull).findFirst().orElse(0L);
        jdbcTemplate.update("UPDATE channel_import_draft SET model_id=?, error=? WHERE id=?", modelId,
                aiWarning.length() == 0 ? null : aiWarning.toString(), draftId);

        for (ImportRowSource.RawRow raw : rawRows) {
            String key = raw.getSheet() + "#" + raw.getRowNo();
            ChannelExcelImportService.ExcelRow ruleRow = ruleByKey.get(key);
            InterpretedRow ruleInterpreted = ruleRow == null ? null
                    : new RuleRowInterpreter().interpret(ruleRow, RemarkTimeline.parse(ruleRow.remark, importDate, Map.of()));
            InterpretedRow aiRow = aiByKey.get(key);
            boolean aiProcessed = aiRow != null;
            // 识别项目用的渠道/客户/项目名与原文一律取规则行；AI 只覆盖理解出来的值
            InterpretedRow finalRow = aiProcessed ? merge(ruleInterpreted, aiRow) : ruleInterpreted;
            List<RowValidator.Flag> flags = validator.validate(aiRow, ruleInterpreted, raw.getCells(), aiProcessed);
            // AI 判定「不导入」的行不直接跳过：标黄、保持待确认，由用户决定（判错就会漏导，且没人发现）
            insertRow(tenantId, draftId, raw, ruleInterpreted, aiRow, finalRow, aiProcessed ? "ai" : "rule", "pending", flags);
        }
        jdbcTemplate.update("UPDATE channel_import_draft SET status='ready' WHERE id=?", draftId);
    }

    /** 把 AI 结果按「工作表#行号」对到原始行；数量、行号对不上就整批丢弃（返回 false） */
    private static boolean align(List<ImportRowSource.RawRow> batch, List<InterpretedRow> rows, Map<String, InterpretedRow> out) {
        if (rows == null || rows.size() != batch.size()) {
            return false;
        }
        Map<String, InterpretedRow> matched = new HashMap<>();
        for (int index = 0; index < batch.size(); index++) {
            ImportRowSource.RawRow raw = batch.get(index);
            InterpretedRow item = rows.get(index);
            if (item == null) {
                return false;
            }
            String sheet = StrUtil.blankToDefault(item.getSheet(), raw.getSheet());
            Integer rowNo = item.getRowNo() == null ? raw.getRowNo() : item.getRowNo();
            if (!sheet.equals(raw.getSheet()) || rowNo != raw.getRowNo()) {
                return false;
            }
            matched.put(raw.getSheet() + "#" + raw.getRowNo(), item);
        }
        out.putAll(matched);
        return true;
    }

    /** 合并：识别与原文取规则行，理解出来的值取 AI */
    private static InterpretedRow merge(InterpretedRow rule, InterpretedRow ai) {
        if (rule == null) {
            return ai;
        }
        InterpretedRow merged = new InterpretedRow();
        merged.setSheet(rule.getSheet());
        merged.setRowNo(rule.getRowNo());
        merged.setChannels(rule.getChannels());
        merged.setChannelText(rule.getChannelText());
        merged.setCollectionAgent(rule.getCollectionAgent());
        merged.setCustomer(rule.getCustomer());
        merged.setProject(rule.getProject());
        merged.setLatest(rule.getLatest());
        merged.setRemark(rule.getRemark());
        merged.setDevMode(rule.getDevMode());
        merged.setDevStatus(rule.getDevStatus());
        merged.setSkip(ai.getSkip());
        merged.setSkipReason(ai.getSkipReason());
        merged.setStage(ai.getStage());
        merged.setCompanySigned(ai.getCompanySigned());
        merged.setTelecomAmount(ai.getTelecomAmount());
        merged.setCostPrice(ai.getCostPrice());
        merged.setAgreedPrice(ai.getAgreedPrice());
        merged.setContractAmount(ai.getContractAmount());
        merged.setInvoiced(ai.getInvoiced());
        merged.setRetained(ai.getRetained());
        merged.setReceived(ai.getReceived());
        merged.setSettlementMethod(ai.getSettlementMethod());
        merged.setAmountSources(ai.getAmountSources());
        merged.setTimeline(ai.getTimeline());
        merged.setClues(ai.getClues());
        merged.setDoubts(ai.getDoubts());
        return merged;
    }

    private void insertRow(Long tenantId, Long draftId, ImportRowSource.RawRow raw, InterpretedRow rule, InterpretedRow ai,
                           InterpretedRow finalRow, String source, String status, List<RowValidator.Flag> flags) {
        String rowHash = SecureUtil.md5(raw.getSheet() + "|" + JsonUtils.toJsonString(raw.getCells()));
        jdbcTemplate.update("INSERT INTO channel_import_draft_row(draft_id, sheet, row_no, raw_json, row_hash, rule_json, ai_json,"
                        + " final_json, source, flags_json, status, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                draftId, raw.getSheet(), raw.getRowNo(), JsonUtils.toJsonString(raw.getCells()), rowHash,
                JsonUtils.toJsonString(rule), JsonUtils.toJsonString(ai), JsonUtils.toJsonString(finalRow), source,
                JsonUtils.toJsonString(flags), status, String.valueOf(businessGuard.actor()), String.valueOf(businessGuard.actor()), tenantId);
    }

    public Map<String, Object> get(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        return jdbcTemplate.queryForMap("SELECT id, file_name, file_hash, status, total_rows, done_rows, model_id, prompt_version, batch_id, error"
                + " FROM channel_import_draft WHERE tenant_id=? AND deleted=0 AND id=?", ChannelTenantContext.tenantId(), id);
    }

    /** 我未提交的草稿（解析中 / 待确认），供「导入记录」找回 */
    public List<Map<String, Object>> list() {
        businessGuard.requirePermission("channel:opportunity:import");
        return jdbcTemplate.queryForList("SELECT id, file_name, status, total_rows, done_rows, model_id, create_time"
                + " FROM channel_import_draft WHERE tenant_id=? AND deleted=0 AND status IN ('parsing','ready','applying') AND creator=?"
                + " ORDER BY id DESC", ChannelTenantContext.tenantId(), String.valueOf(businessGuard.actor()));
    }

    /** 预演：用最终结果跑一次 dryRun，返回现有 ExcelImportResultVO */
    public ExcelImportResultVO preview(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        Map<String, Object> draft = get(id);
        return excelImportService.importInterpreted(finalRows(id), (String) draft.get("file_name"),
                (String) draft.get("file_hash"), true);
    }

    /**
     * 补验收：把本次导入建出来、原表标记已完成/已上线但停在「验收中」的项目补上终验并推到「已验收」。
     * 只处理本次导入创建的项目（来自导入记录），返回补了几个。
     */
    @Transactional(rollbackFor = Exception.class)
    public int supplementAcceptance(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        Map<String, Object> draft = get(id);
        Object batchId = draft.get("batch_id");
        if (batchId == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "草稿还没提交，先提交再补验收");
        }
        int done = 0;
        List<Map<String, Object>> changes = jdbcTemplate.queryForList("SELECT target_id FROM channel_import_change"
                + " WHERE tenant_id=? AND deleted=0 AND batch_id=? AND change_type='create_project'",
                ChannelTenantContext.tenantId(), batchId);
        for (Map<String, Object> change : changes) {
            Long projectId = ((Number) change.get("target_id")).longValue();
            List<Map<String, Object>> projects = jdbcTemplate.queryForList("SELECT status, dev_status_text FROM channel_project"
                    + " WHERE tenant_id=? AND deleted=0 AND id=?", ChannelTenantContext.tenantId(), projectId);
            if (projects.isEmpty()) {
                continue;
            }
            String status = String.valueOf(projects.get(0).get("status"));
            String devStatus = (String) projects.get(0).get("dev_status_text");
            if (!"accepting".equals(status) || !"accepted".equals(
                    com.company.sales.module.channel.service.delivery.ChannelDeliveryService.mapDevStatus(devStatus))) {
                continue;
            }
            deliveryService.acceptProjectFromImport(projectId, "Excel 导入：原表标记「" + devStatus + "」");
            done++;
        }
        return done;
    }

    /** 提交：检查通过后跑现有写入，草稿记下 batch_id；提交不再调用 AI */
    public ExcelImportResultVO apply(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        List<String> blockers = submitBlockers(id);
        if (!blockers.isEmpty()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), String.join("；", blockers));
        }
        // 先把状态从「待确认」改成「提交中」：改不成功说明已在提交，直接拒绝（防重复点击导入两遍）
        int claimed = jdbcTemplate.update("UPDATE channel_import_draft SET status='applying', updater=?"
                        + " WHERE tenant_id=? AND deleted=0 AND id=? AND status='ready'",
                String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), id);
        if (claimed == 0) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "这份草稿正在提交，请勿重复提交");
        }
        try {
            Map<String, Object> draft = get(id);
            ExcelImportResultVO result = excelImportService.importInterpreted(finalRows(id), (String) draft.get("file_name"),
                    (String) draft.get("file_hash"), false);
            jdbcTemplate.update("UPDATE channel_import_draft SET status='applied', batch_id=? WHERE tenant_id=? AND id=?",
                    result.getBatchId(), ChannelTenantContext.tenantId(), id);
            return result;
        } catch (RuntimeException error) {
            // 单行写入失败不影响其他行；这里只把草稿放回待确认，让用户改完再提交
            jdbcTemplate.update("UPDATE channel_import_draft SET status='ready', error=? WHERE tenant_id=? AND id=?",
                    StrUtil.maxLength(error.getMessage(), 990), ChannelTenantContext.tenantId(), id);
            throw error;
        }
    }

    /** 读最终结果（跳过的行不导入） */
    private List<InterpretedRow> finalRows(Long id) {
        List<InterpretedRow> rows = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT final_json FROM channel_import_draft_row"
                + " WHERE tenant_id=? AND deleted=0 AND draft_id=? AND status<>'skipped' ORDER BY id",
                ChannelTenantContext.tenantId(), id)) {
            Object json = row.get("final_json");
            if (json != null && StrUtil.isNotBlank(String.valueOf(json))) {
                InterpretedRow item = JsonUtils.parseObject(String.valueOf(json), InterpretedRow.class);
                if (item != null) {
                    rows.add(item);
                }
            }
        }
        return rows;
    }

    public List<Map<String, Object>> rows(Long id, String filter) {
        businessGuard.requirePermission("channel:opportunity:import");
        StringBuilder sql = new StringBuilder("SELECT id, sheet, row_no, raw_json, rule_json, ai_json, final_json, source, flags_json, status"
                + " FROM channel_import_draft_row WHERE tenant_id=? AND deleted=0 AND draft_id=?");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        args.add(id);
        if ("flagged".equals(filter)) {
            sql.append(" AND JSON_LENGTH(flags_json) > 0");
        } else if (StrUtil.isNotBlank(filter)) {
            sql.append(" AND status=?");
            args.add(filter);
        }
        sql.append(" ORDER BY id");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRow(Long rowId, Map<String, Object> finalJson, String field, Object aiValue, Object finalValue, String rawText) {
        businessGuard.requirePermission("channel:opportunity:import");
        Map<String, Object> existing = jdbcTemplate.queryForMap("SELECT raw_json, rule_json, ai_json"
                + " FROM channel_import_draft_row WHERE tenant_id=? AND deleted=0 AND id=?", ChannelTenantContext.tenantId(), rowId);
        // 改完立刻重新核对这一行，改对了标记就消失
        InterpretedRow finalRow = JsonUtils.parseObject(JsonUtils.toJsonString(finalJson), InterpretedRow.class);
        List<RowValidator.Flag> flags = validator.validate(finalRow, withoutEditedAmount(parseRow(existing.get("rule_json")), field),
                parseCells(existing.get("raw_json")), existing.get("ai_json") != null);
        jdbcTemplate.update("UPDATE channel_import_draft_row SET final_json=?, flags_json=?, status='edited', updater=?"
                        + " WHERE tenant_id=? AND deleted=0 AND id=?",
                JsonUtils.toJsonString(finalJson), JsonUtils.toJsonString(flags),
                String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), rowId);
        if (StrUtil.isNotBlank(field)) {
            jdbcTemplate.update("INSERT INTO channel_import_feedback(field, raw_text, ai_value, final_value, creator, updater, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?)", field, StrUtil.maxLength(rawText, 490),
                    aiValue == null ? null : StrUtil.maxLength(String.valueOf(aiValue), 490),
                    finalValue == null ? null : StrUtil.maxLength(String.valueOf(finalValue), 490),
                    String.valueOf(businessGuard.actor()), String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId());
        }
    }

    /**
     * 用户改过的金额以用户为准：把规则值里这一项清掉，否则规则本身解析错（如「19.89/15.13」只取第一个数）时，
     * 这一行会被规则值一直卡住、永远提交不了。
     */
    private static InterpretedRow withoutEditedAmount(InterpretedRow rule, String field) {
        if (rule == null || field == null) {
            return rule;
        }
        InterpretedRow copy = JsonUtils.parseObject(JsonUtils.toJsonString(rule), InterpretedRow.class);
        if (copy == null) {
            return rule;
        }
        switch (field) {
            case "telecomAmount" -> copy.setTelecomAmount(null);
            case "costPrice" -> copy.setCostPrice(null);
            case "agreedPrice" -> copy.setAgreedPrice(null);
            case "contractAmount" -> copy.setContractAmount(null);
            case "invoiced" -> copy.setInvoiced(null);
            case "received" -> copy.setReceived(null);
            default -> { }
        }
        return copy;
    }

    private static InterpretedRow parseRow(Object json) {
        return json == null || StrUtil.isBlank(String.valueOf(json)) ? null
                : JsonUtils.parseObject(String.valueOf(json), InterpretedRow.class);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, String> parseCells(Object json) {
        Map<String, String> result = new LinkedHashMap<>();
        if (json == null || StrUtil.isBlank(String.valueOf(json))) {
            return result;
        }
        Map<String, Object> cells = JsonUtils.parseObject(String.valueOf(json), Map.class);
        if (cells != null) {
            cells.forEach((key, value) -> result.put(key, value == null ? null : String.valueOf(value)));
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRowStatus(List<Long> rowIds, String status) {
        businessGuard.requirePermission("channel:opportunity:import");
        for (Long rowId : rowIds) {
            jdbcTemplate.update("UPDATE channel_import_draft_row SET status=?, updater=? WHERE tenant_id=? AND deleted=0 AND id=?",
                    status, String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), rowId);
        }
    }

    /** 接受所有没有标记的行 */
    @Transactional(rollbackFor = Exception.class)
    public void acceptCleanRows(Long draftId) {
        businessGuard.requirePermission("channel:opportunity:import");
        jdbcTemplate.update("UPDATE channel_import_draft_row SET status='accepted', updater=? WHERE tenant_id=? AND deleted=0 AND draft_id=?"
                + " AND status='pending' AND (flags_json IS NULL OR JSON_LENGTH(flags_json)=0)",
                String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), draftId);
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        businessGuard.requirePermission("channel:opportunity:import");
        jdbcTemplate.update("UPDATE channel_import_draft SET status='cancelled', updater=? WHERE tenant_id=? AND deleted=0 AND id=?",
                String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), id);
    }

    /** 提交前检查：状态 ready、没有未处理的 error、没有 pending 行 */
    public List<String> submitBlockers(Long id) {
        List<String> blockers = new ArrayList<>();
        Map<String, Object> draft = get(id);
        if (!"ready".equals(draft.get("status"))) {
            blockers.add("草稿还没准备好");
        }
        Long pending = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_import_draft_row WHERE tenant_id=? AND deleted=0"
                + " AND draft_id=? AND status='pending'", Long.class, ChannelTenantContext.tenantId(), id);
        if (pending != null && pending > 0) {
            blockers.add("还有 " + pending + " 行没确认");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT flags_json FROM channel_import_draft_row"
                + " WHERE tenant_id=? AND deleted=0 AND draft_id=? AND status<>'skipped' AND flags_json IS NOT NULL", ChannelTenantContext.tenantId(), id);
        long errors = rows.stream().filter(row -> String.valueOf(row.get("flags_json")).contains("\"level\":\"error\"")).count();
        if (errors > 0) {
            blockers.add("还有 " + errors + " 行有必须处理的错误标记");
        }
        return blockers;
    }

}
