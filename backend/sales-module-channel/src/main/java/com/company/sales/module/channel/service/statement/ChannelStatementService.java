package com.company.sales.module.channel.service.statement;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.RetainedLedgerRespVO;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementRespVO;
import com.company.sales.module.channel.controller.admin.statement.vo.StatementStatusReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 渠道对账单：按渠道、截至某日，把项目三价、两项差额、留存利润、还款冻结成快照，供打印给对方核对。
 *
 * <p>快照生成后不再变化；通道费是内部数据，不出现在对账单上。状态：草稿 → 已发出 → 对方确认 / 有异议；可作废。
 * 对方确认的日期会作为诉讼时效的中断事件（第 53 条）。
 */
@Service
public class ChannelStatementService {

    static final List<String> STATUSES = List.of("sent", "confirmed", "disputed", "void");

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDebtService debtService;
    @Resource private ChannelPriceEvidenceService evidenceService;

    /** 预览：按当前数据算出对账单内容，不保存 */
    public Map<String, Object> preview(StatementCreateReqVO request) {
        businessGuard.requirePermission("channel:debt:query");
        return build(request, "（预览）");
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(StatementCreateReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        Long tenant = tenant();
        String key = StrUtil.isBlank(request.getRequestKey()) ? "statement-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_debt_statement WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        LocalDate asOf = request.getAsOfDate() == null ? LocalDate.now() : request.getAsOfDate();
        String prefix = "DZ-" + asOf.format(DateTimeFormatter.BASIC_ISO_DATE) + "-";
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_debt_statement WHERE tenant_id=? AND statement_no LIKE ?",
                Integer.class, tenant, prefix + "%");
        String statementNo = prefix + String.format("%02d", (count == null ? 0 : count) + 1);
        Map<String, Object> snapshot = build(request, statementNo);
        @SuppressWarnings("unchecked")
        Map<String, Object> totals = (Map<String, Object>) snapshot.get("totals");
        String actor = businessGuard.actor().toString();
        Long channel = request.getChannelPartyId() == null || request.getChannelPartyId() == 0L ? null : request.getChannelPartyId();
        jdbcTemplate.update("INSERT INTO channel_debt_statement(statement_no, channel_party_id, as_of_date, snapshot, total_owed, status, request_key,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,'draft',?,?,?,?)", statementNo, channel, Date.valueOf(asOf),
                JSONUtil.toJsonStr(snapshot), totals.get("outstanding"), key, actor, actor, tenant);
        return jdbcTemplate.queryForObject("SELECT id FROM channel_debt_statement WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
    }

    /** 对账单内容（快照） */
    Map<String, Object> build(StatementCreateReqVO request, String statementNo) {
        LocalDate asOf = request.getAsOfDate() == null ? LocalDate.now() : request.getAsOfDate();
        Long channel = request.getChannelPartyId();
        DebtSummaryRespVO summary = channel == null ? debtService.summary() : debtService.summary(channel);
        List<DebtProjectRespVO> projects = debtService.projects(channel);
        var evidence = evidenceService.strongestAgreed(projects.stream().map(DebtProjectRespVO::getOpportunityId).toList());

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("statementNo", statementNo);
        snapshot.put("ourName", StrUtil.blankToDefault(StrUtil.trimToNull(request.getOurName()), "我方"));
        snapshot.put("channelPartyId", channel);
        snapshot.put("channelName", channel == null ? "全部渠道" : StrUtil.blankToDefault(summary.getChannelName(), "未指定渠道"));
        snapshot.put("asOfDate", asOf.toString());
        snapshot.put("generatedTime", LocalDateTime.now().withNano(0).toString().replace('T', ' '));

        List<Map<String, Object>> rows = new ArrayList<>();
        List<Map<String, Object>> negatives = new ArrayList<>();
        BigDecimal costGap = BigDecimal.ZERO;
        BigDecimal collectionGap = BigDecimal.ZERO;
        for (DebtProjectRespVO project : projects) {
            BigDecimal cost = positive(project.getCostGap());
            BigDecimal collection = positive(project.getCollectionGap());
            if (project.getCollectionGap() != null && project.getCollectionGap().signum() < 0) {
                Map<String, Object> negative = new LinkedHashMap<>();
                negative.put("name", project.getOpportunityName());
                negative.put("agreedPrice", project.getAgreedPrice());
                negative.put("contractAmount", project.getContractAmount());
                negative.put("amount", project.getCollectionGap());
                negatives.add(negative);
            }
            if (cost.signum() == 0 && collection.signum() == 0) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("opportunityId", project.getOpportunityId());
            row.put("name", project.getOpportunityName());
            row.put("costPrice", project.getCostPrice());
            row.put("agreedPrice", project.getAgreedPrice());
            row.put("contractAmount", project.getContractAmount());
            row.put("costGap", cost);
            row.put("collectionGap", collection);
            row.put("subtotal", cost.add(collection));
            var best = evidence.get(project.getOpportunityId());
            row.put("evidence", best == null ? null
                    : ChannelPriceEvidenceService.EVIDENCE_LABEL.get(best.getEvidenceType()) + " " + best.getOccurredDate());
            rows.add(row);
            costGap = costGap.add(cost);
            collectionGap = collectionGap.add(collection);
        }
        snapshot.put("projects", rows);
        snapshot.put("negatives", negatives);

        RetainedLedgerRespVO ledger = debtService.retainedLedger(channel);
        Map<String, Object> retained = new LinkedHashMap<>();
        retained.put("projectAmount", ledger.getProjectAmount());
        retained.put("inAmount", ledger.getInAmount());
        retained.put("outAmount", ledger.getOutAmount());
        retained.put("balance", ledger.getBalance());
        List<Map<String, Object>> retainedProjects = new ArrayList<>();
        ledger.getProjects().forEach(item -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("name", item.getOpportunityName());
            entry.put("amount", item.getAmount());
            entry.put("origin", item.getOrigin());
            retainedProjects.add(entry);
        });
        retained.put("projects", retainedProjects);
        List<Map<String, Object>> retainedEntries = new ArrayList<>();
        ledger.getEntries().stream().filter(item -> item.getOccurredDate() == null || !item.getOccurredDate().isAfter(asOf)).forEach(item -> {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("date", String.valueOf(item.getOccurredDate()));
            entry.put("direction", item.getDirection());
            entry.put("amount", item.getAmount());
            entry.put("purpose", item.getPurpose());
            retainedEntries.add(entry);
        });
        retained.put("entries", retainedEntries);
        snapshot.put("retained", retained);

        List<Map<String, Object>> repayments = new ArrayList<>();
        BigDecimal repaid = BigDecimal.ZERO;
        for (DebtRepaymentRespVO repayment : debtService.repayments()) {
            Long key = repayment.getChannelPartyId() == null ? 0L : repayment.getChannelPartyId();
            if (channel != null && !channel.equals(key)) {
                continue;
            }
            if (repayment.getRepaidDate() != null && repayment.getRepaidDate().isAfter(asOf)) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("date", String.valueOf(repayment.getRepaidDate()));
            item.put("amount", repayment.getAmount());
            item.put("remark", repayment.getRemark());
            repayments.add(item);
            repaid = repaid.add(repayment.getAmount());
        }
        snapshot.put("repayments", repayments);

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("costGap", costGap);
        totals.put("collectionGap", collectionGap);
        totals.put("owed", costGap.add(collectionGap));
        totals.put("repaid", repaid);
        totals.put("outstanding", costGap.add(collectionGap).subtract(repaid));
        snapshot.put("totals", totals);

        List<String> notes = new ArrayList<>();
        notes.add("开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价（经回款通道签约时扣除的费用不计入）。两项只计正数。");
        notes.add("留存利润为约定价高于成本价的部分（或双方另行确认的金额），单独列示，不与欠款抵扣。");
        notes.add("合同价高于约定价的项目单独列示，不与欠款抵扣。");
        notes.add("还款统计截至 " + asOf + "；金额均为含税金额（税率 6%）。");
        if (summary.getMissingCount() != null && summary.getMissingCount() > 0) {
            notes.add("另有 " + summary.getMissingCount() + " 个项目价格待确认，未计入本对账单。");
        }
        snapshot.put("notes", notes);
        return snapshot;
    }

    public List<StatementRespVO> list(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        StringBuilder sql = new StringBuilder("SELECT s.*, p.name AS channel_name FROM channel_debt_statement s"
                + " LEFT JOIN channel_party p ON p.id=s.channel_party_id AND p.tenant_id=s.tenant_id WHERE s.tenant_id=? AND s.deleted=0");
        List<Object> args = new ArrayList<>(List.of(tenant()));
        if (channelPartyId != null && channelPartyId != 0L) {
            sql.append(" AND s.channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY s.id DESC LIMIT 100");
        List<StatementRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(vo(row, false));
        }
        return result;
    }

    public StatementRespVO get(Long id) {
        businessGuard.requirePermission("channel:debt:query");
        return vo(require(id), true);
    }

    /** 发出、对方确认、有异议、作废；作废后不能再改 */
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(StatementStatusReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        if (!STATUSES.contains(request.getStatus())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "状态无效");
        }
        Map<String, Object> current = require(request.getId());
        String from = (String) current.get("status");
        if ("void".equals(from)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "对账单已作废");
        }
        if ("confirmed".equals(from) && !"void".equals(request.getStatus())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "对方已确认的对账单只能作废");
        }
        String actor = businessGuard.actor().toString();
        switch (request.getStatus()) {
            case "sent" -> jdbcTemplate.update("UPDATE channel_debt_statement SET status='sent', sent_time=?, updater=? WHERE id=? AND tenant_id=?",
                    Timestamp.valueOf(LocalDateTime.now()), actor, request.getId(), tenant());
            case "confirmed" -> {
                String files = StrUtil.isBlank(request.getFileIds()) || "[]".equals(request.getFileIds().trim()) ? null : request.getFileIds().trim();
                businessGuard.attachments(files);
                LocalDate date = request.getConfirmedDate() == null ? LocalDate.now() : request.getConfirmedDate();
                jdbcTemplate.update("UPDATE channel_debt_statement SET status='confirmed', confirmed_date=?, confirm_by=?, confirm_file_ids=?,"
                                + " sent_time=COALESCE(sent_time, ?), updater=? WHERE id=? AND tenant_id=?", Date.valueOf(date),
                        StrUtil.maxLength(StrUtil.trimToNull(request.getConfirmBy()), 90), files, Timestamp.valueOf(LocalDateTime.now()), actor,
                        request.getId(), tenant());
            }
            case "disputed" -> {
                if (StrUtil.isBlank(request.getNote())) {
                    throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请写明对方的异议");
                }
                jdbcTemplate.update("UPDATE channel_debt_statement SET status='disputed', dispute_note=?, updater=? WHERE id=? AND tenant_id=?",
                        request.getNote().trim(), actor, request.getId(), tenant());
            }
            default -> jdbcTemplate.update("UPDATE channel_debt_statement SET status='void', dispute_note=COALESCE(?, dispute_note), updater=?"
                    + " WHERE id=? AND tenant_id=?", StrUtil.trimToNull(request.getNote()), actor, request.getId(), tenant());
        }
    }

    private Map<String, Object> require(Long id) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT s.*, p.name AS channel_name FROM channel_debt_statement s"
                + " LEFT JOIN channel_party p ON p.id=s.channel_party_id AND p.tenant_id=s.tenant_id WHERE s.id=? AND s.tenant_id=? AND s.deleted=0",
                id, tenant());
        if (rows.isEmpty()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "对账单不存在");
        }
        return rows.get(0);
    }

    private static StatementRespVO vo(Map<String, Object> row, boolean withSnapshot) {
        StatementRespVO vo = new StatementRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setStatementNo((String) row.get("statement_no"));
        vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
        vo.setChannelName(StrUtil.blankToDefault((String) row.get("channel_name"), "全部渠道"));
        vo.setAsOfDate(toDate(row.get("as_of_date")));
        vo.setTotalOwed((BigDecimal) row.get("total_owed"));
        vo.setStatus((String) row.get("status"));
        vo.setSentTime(toTime(row.get("sent_time")));
        vo.setConfirmedDate(toDate(row.get("confirmed_date")));
        vo.setConfirmBy((String) row.get("confirm_by"));
        Object files = row.get("confirm_file_ids");
        vo.setConfirmFileIds(files == null ? null : files.toString());
        vo.setDisputeNote((String) row.get("dispute_note"));
        vo.setCreator((String) row.get("creator"));
        vo.setCreateTime(toTime(row.get("create_time")));
        if (withSnapshot && row.get("snapshot") != null) {
            JSONObject json = JSONUtil.parseObj(row.get("snapshot").toString());
            vo.setSnapshot(new LinkedHashMap<>(json));
        }
        return vo;
    }

    private static LocalDate toDate(Object value) {
        return value instanceof Date date ? date.toLocalDate() : value instanceof LocalDate local ? local : null;
    }

    private static LocalDateTime toTime(Object value) {
        return value instanceof Timestamp timestamp ? timestamp.toLocalDateTime() : value instanceof LocalDateTime time ? time : null;
    }

    private static BigDecimal positive(BigDecimal value) {
        return value == null || value.signum() <= 0 ? BigDecimal.ZERO : value;
    }

    private static Long tenant() {
        return ChannelTenantContext.tenantId();
    }
}
