package com.company.sales.module.channel.service.debt;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionLogSaveReqVO;
import com.company.sales.module.channel.controller.admin.debt.vo.CollectionPackRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtAgingRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.StuckDealRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.WriteoffRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.WriteoffSaveReqVO;
import com.company.sales.module.channel.controller.admin.partycontact.vo.PartyContactProfileRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.DUPLICATE_BUSINESS_KEY;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.IDEMPOTENCY_CONFLICT;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 阶段六「收款闭环」：卡住天数(5)、欠款账龄(11)、催款日志(29)、坏账核销(31)、
 * 项目抵债(10)、催款材料包(27)。签了未开票/开了未回款(17)、年费提醒(18) 走提醒规则链路。
 */
@Service
public class ChannelDebtCollectionService {

    private static final Set<String> WAYS = Set.of("call", "wechat", "visit", "letter", "email", "other");
    private static final Set<String> RESULTS = Set.of("promised", "paid", "rejected", "no_answer", "pushed", "other");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    // ============================== 5. 卡了多久 ==============================

    public List<StuckDealRespVO> stuckDeals(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();
        String vis = businessGuard.visibility("op", false);
        String channelFilter = channelPartyId == null ? "" : " AND op.primary_channel_party_id=" + channelPartyId;
        List<StuckDealRespVO> result = new ArrayList<>();

        // 赢单但还没有已签本方合同
        String unsignedSql = "SELECT op.id,op.name,op.stage,op.primary_channel_party_id,op.owner_user_id,op.closed_time,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage='won'"
                + " AND NOT EXISTS (SELECT 1 FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated'))"
                + channelFilter + " AND " + vis;
        for (Map<String, Object> row : jdbcTemplate.queryForList(unsignedSql, tenant)) {
            StuckDealRespVO vo = new StuckDealRespVO();
            vo.setType("unsigned_contract");
            vo.setOpportunityId(((Number) row.get("id")).longValue());
            vo.setOpportunityName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setChannelPartyId(row.get("primary_channel_party_id") == null ? null : ((Number) row.get("primary_channel_party_id")).longValue());
            vo.setChannelName((String) row.get("channel_name"));
            LocalDate since = date(row.get("closed_time"));
            vo.setSinceDate(since);
            int pendingDays = since == null ? 0 : (int) ChronoUnit.DAYS.between(since, LocalDate.now());
            long days = Math.max(pendingDays, progressDays(vo.getOpportunityId(), since, tenant));
            vo.setStuckDays((int) days);
            vo.setDaysSinceProgress(progressDays(vo.getOpportunityId(), null, tenant));
            result.add(vo);
        }

        // 已签本方合同但未收完（合同额大于已收）
        String unpaidSql = "SELECT op.id,op.name,op.stage,op.primary_channel_party_id,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT SUM(" + com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT + ")"
                + "   FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own'"
                + "   AND " + com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED + ") AS contract_amount,"
                + " (SELECT SUM(" + com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED + ")"
                + "   FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own'"
                + "   AND " + com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED + ") AS received_amount,"
                + " (SELECT MIN(c.signed_date) FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED + ") AS signed_date,"
                // 工作台「这周要催的钱」行尾直接催办：带上最新已签本方合同编号
                + " (SELECT c.id FROM channel_contract c WHERE c.opportunity_id=op.id AND c.tenant_id=op.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND " + com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED
                + " ORDER BY c.signed_date DESC, c.id DESC LIMIT 1) AS contract_id"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.stage<>'lost'" + channelFilter + " AND " + vis;
        for (Map<String, Object> row : jdbcTemplate.queryForList(unpaidSql, tenant)) {
            Long opportunityId = ((Number) row.get("id")).longValue();
            BigDecimal contract = decimal(row.get("contract_amount"));
            BigDecimal received = decimal(row.get("received_amount"));
            if (contract == null || contract.signum() <= 0) {
                continue;
            }
            // 与欠款台账同一口径：回款时被渠道扣掉的通道费不算「未收」，否则扣了费的单永远收不完、天天挂在这里
            BigDecimal receiptFee = receiptFee(opportunityId, tenant);
            BigDecimal unpaid = contract.subtract(received == null ? BigDecimal.ZERO : received).subtract(receiptFee);
            if (unpaid.signum() <= 0) {
                continue;
            }
            StuckDealRespVO vo = new StuckDealRespVO();
            vo.setType("signed_not_received");
            vo.setOpportunityId(opportunityId);
            vo.setContractId(row.get("contract_id") == null ? null : ((Number) row.get("contract_id")).longValue());
            vo.setOpportunityName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setChannelPartyId(row.get("primary_channel_party_id") == null ? null : ((Number) row.get("primary_channel_party_id")).longValue());
            vo.setChannelName((String) row.get("channel_name"));
            vo.setContractAmount(contract);
            vo.setReceivedAmount(received == null ? BigDecimal.ZERO : received);
            vo.setUnpaidAmount(unpaid);
            LocalDate since = date(row.get("signed_date"));
            vo.setSinceDate(since);
            int pendingDays = since == null ? 0 : (int) ChronoUnit.DAYS.between(since, LocalDate.now());
            vo.setStuckDays(Math.max(pendingDays, progressDays(vo.getOpportunityId(), since, tenant)));
            vo.setDaysSinceProgress(progressDays(vo.getOpportunityId(), null, tenant));
            result.add(vo);
        }

        result.sort((a, b) -> Integer.compare(b.getStuckDays() == null ? 0 : b.getStuckDays(), a.getStuckDays() == null ? 0 : a.getStuckDays()));
        return result;
    }

    /**
     * 该项目「回款时扣」的通道费合计（季总等扣，实收少于应收）。
     * 与欠款台账 receiptFee 同源：channel_collection_fee，deduct_mode='receipt'，只算这一个项目。
     */
    private BigDecimal receiptFee(Long opportunityId, Long tenant) {
        if (opportunityId == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal fee = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(f.amount),0) FROM channel_collection_fee f"
                + " WHERE f.opportunity_id=? AND f.tenant_id=? AND f.deleted=0 AND f.deduct_mode='receipt'",
                BigDecimal.class, opportunityId, tenant);
        return fee == null ? BigDecimal.ZERO : fee;
    }

    /** 最近真实进展距今天数：取最新跟进时间与最新业务事件时间的较大者 */
    private int progressDays(Long opportunityId, LocalDate fallback, Long tenant) {
        List<Timestamp> follow = jdbcTemplate.queryForList("SELECT MAX(occurred_time) FROM channel_follow_up WHERE opportunity_id=?"
                + " AND tenant_id=? AND deleted=0", Timestamp.class, opportunityId, tenant);
        List<Timestamp> event = jdbcTemplate.queryForList("SELECT MAX(occurred_time) FROM channel_event WHERE opportunity_id=?"
                + " AND tenant_id=? AND deleted=0", Timestamp.class, opportunityId, tenant);
        LocalDate latest = null;
        for (List<Timestamp> list : List.of(follow, event)) {
            if (list != null && !list.isEmpty() && list.get(0) != null) {
                LocalDate d = list.get(0).toLocalDateTime().toLocalDate();
                if (latest == null || d.isAfter(latest)) {
                    latest = d;
                }
            }
        }
        if (latest == null) {
            latest = fallback;
        }
        return latest == null ? 0 : (int) ChronoUnit.DAYS.between(latest, LocalDate.now());
    }

    // ============================== 11. 欠款账龄 ==============================

    public List<DebtAgingRespVO> aging(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();
        List<DebtProjectRespVO> projects = debtService.projects(channelPartyId);
        Map<String, DebtAgingRespVO> buckets = new LinkedHashMap<>();
        for (DebtProjectRespVO project : projects) {
            BigDecimal amount = positiveGap(project);
            if (amount.signum() <= 0) {
                continue;
            }
            LocalDate since = jdbcTemplate.queryForObject("SELECT debt_since_date FROM channel_opportunity WHERE id=? AND tenant_id=?",
                    (rs, i) -> rs.getDate("debt_since_date") == null ? null : rs.getDate("debt_since_date").toLocalDate(),
                    project.getOpportunityId(), tenant);
            String key;
            String label;
            if (since == null) {
                key = "unknown";
                label = "未知（缺欠款产生日）";
            } else {
                int quarter = (since.getMonthValue() - 1) / 3 + 1;
                key = "y" + since.getYear() + "q" + quarter;
                label = since.getYear() + " 年第 " + quarter + " 季度";
            }
            DebtAgingRespVO bucket = buckets.computeIfAbsent(key, k -> {
                DebtAgingRespVO vo = new DebtAgingRespVO();
                vo.setBucket(k);
                vo.setLabel(label);
                vo.setAmount(BigDecimal.ZERO);
                vo.setProjectCount(0);
                vo.setProjects(new ArrayList<>());
                return vo;
            });
            bucket.setAmount(bucket.getAmount().add(amount));
            bucket.setProjectCount(bucket.getProjectCount() + 1);
            bucket.getProjects().add(project);
        }
        return new ArrayList<>(buckets.values());
    }

    private static BigDecimal positiveGap(DebtProjectRespVO project) {
        BigDecimal cost = project.getCostGap() == null || project.getCostGap().signum() <= 0 ? BigDecimal.ZERO : project.getCostGap();
        BigDecimal collection = project.getCollectionGap() == null || project.getCollectionGap().signum() <= 0 ? BigDecimal.ZERO : project.getCollectionGap();
        return cost.add(collection);
    }

    // ============================== 29. 催款日志 ==============================

    public List<CollectionLogRespVO> logs(Long channelPartyId, Long opportunityId, int limit) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        StringBuilder sql = new StringBuilder("SELECT l.id,l.channel_party_id,p.name AS channel_name,l.opportunity_id,op.name AS opportunity_name,"
                + " l.contact_id,c.name AS contact_name,l.log_date,l.way,l.result,l.next_action,l.next_date,l.content,l.file_ids,"
                + " l.creator,l.create_time FROM channel_collection_log l"
                + " LEFT JOIN channel_party p ON p.id=l.channel_party_id AND p.tenant_id=l.tenant_id"
                + " LEFT JOIN channel_opportunity op ON op.id=l.opportunity_id AND op.tenant_id=l.tenant_id"
                + " LEFT JOIN channel_party_contact c ON c.id=l.contact_id AND c.tenant_id=l.tenant_id"
                + " WHERE l.tenant_id=? AND l.deleted=0");
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        if (channelPartyId != null) {
            sql.append(" AND l.channel_party_id=?").append("");
            args.add(channelPartyId);
        }
        if (opportunityId != null) {
            sql.append(" AND l.opportunity_id=?");
            args.add(opportunityId);
        }
        sql.append(" ORDER BY l.log_date DESC,l.id DESC LIMIT ").append(Math.min(Math.max(limit, 1), 200));
        return jdbcTemplate.query(sql.toString(), (rs, index) -> {
            CollectionLogRespVO vo = new CollectionLogRespVO();
            vo.setId(rs.getLong("id"));
            long party = rs.getLong("channel_party_id");
            vo.setChannelPartyId(rs.wasNull() ? null : party);
            vo.setChannelName(rs.getString("channel_name"));
            long opp = rs.getLong("opportunity_id");
            vo.setOpportunityId(rs.wasNull() ? null : opp);
            vo.setOpportunityName(rs.getString("opportunity_name"));
            long contact = rs.getLong("contact_id");
            vo.setContactId(rs.wasNull() ? null : contact);
            vo.setContactName(rs.getString("contact_name"));
            Date date = rs.getDate("log_date");
            vo.setLogDate(date == null ? null : date.toLocalDate());
            vo.setWay(rs.getString("way"));
            vo.setResult(rs.getString("result"));
            vo.setNextAction(rs.getString("next_action"));
            Date next = rs.getDate("next_date");
            vo.setNextDate(next == null ? null : next.toLocalDate());
            vo.setContent(rs.getString("content"));
            vo.setFileIds(rs.getString("file_ids"));
            vo.setCreator(rs.getString("creator"));
            Timestamp created = rs.getTimestamp("create_time");
            vo.setCreateTime(created == null ? null : created.toLocalDateTime());
            return vo;
        }, args.toArray());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createLog(CollectionLogSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:collection-log");
        businessGuard.requirePermission("channel:finance:secret");
        if (!WAYS.contains(request.getWay()) || !RESULTS.contains(request.getResult())) {
            throw exception(INVALID_CONFIGURATION);
        }
        Long tenant = ChannelTenantContext.tenantId();
        if (request.getChannelPartyId() != null) {
            requireParty(request.getChannelPartyId(), tenant);
        }
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), true);
        }
        String key = requireCollectionKey(request.getRequestKey(), "催款记录");
        // R5-06：预查命中同 requestKey 也要比对载荷（一致幂等返回、不一致报冲突）
        Long replayed = idempotentCollectionLog(key, request);
        if (replayed != null) {
            return replayed;
        }
        String actor = businessGuard.actor().toString();
        try {
            jdbcTemplate.update("INSERT INTO channel_collection_log(channel_party_id,opportunity_id,contact_id,log_date,way,result,next_action,"
                            + "next_date,content,file_ids,request_key,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    request.getChannelPartyId(), request.getOpportunityId(), request.getContactId(),
                    Date.valueOf(request.getLogDate() == null ? LocalDate.now() : request.getLogDate()), request.getWay(), request.getResult(),
                    StrUtil.maxLength(StrUtil.trimToNull(request.getNextAction()), 190),
                    request.getNextDate() == null ? null : Date.valueOf(request.getNextDate()),
                    StrUtil.trimToNull(request.getContent()), StrUtil.trimToNull(request.getFileIds()), key, actor, actor, tenant);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // R5-06：并发重放撞 uk_collection_log_request —— 回查已存在那笔并比对催款要点，一致按幂等返回，不一致报业务错误
            return idempotentCollectionLog(key, request);
        }
        Long id = jdbcTemplate.queryForObject("SELECT id FROM channel_collection_log WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
        if (request.getOpportunityId() != null) {
            businessGuard.record(request.getOpportunityId(), "debt", id, "collection_log", null,
                    Map.of("way", request.getWay(), "result", request.getResult()), "记录催款");
        }
        return id;
    }

    public void deleteLog(Long id) {
        businessGuard.requirePermission("channel:debt:collection-log");
        businessGuard.requirePermission("channel:finance:secret");
        int updated = jdbcTemplate.update("UPDATE channel_collection_log SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    // ============================== 31. 坏账核销 ==============================

    public List<WriteoffRespVO> writeoffs() {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        return jdbcTemplate.query("SELECT w.id,w.channel_party_id,p.name AS channel_name,w.opportunity_id,op.name AS opportunity_name,"
                        + " w.amount,w.reason,w.approve_note,w.writeoff_date,w.file_ids,w.creator,w.create_time"
                        + " FROM channel_debt_writeoff w"
                        + " LEFT JOIN channel_party p ON p.id=w.channel_party_id AND p.tenant_id=w.tenant_id"
                        + " LEFT JOIN channel_opportunity op ON op.id=w.opportunity_id AND op.tenant_id=w.tenant_id"
                        + " WHERE w.tenant_id=? AND w.deleted=0 ORDER BY w.writeoff_date DESC,w.id DESC",
                (rs, index) -> {
                    WriteoffRespVO vo = new WriteoffRespVO();
                    vo.setId(rs.getLong("id"));
                    long party = rs.getLong("channel_party_id");
                    vo.setChannelPartyId(rs.wasNull() ? null : party);
                    vo.setChannelName(rs.getString("channel_name"));
                    long opp = rs.getLong("opportunity_id");
                    vo.setOpportunityId(rs.wasNull() ? null : opp);
                    vo.setOpportunityName(rs.getString("opportunity_name"));
                    vo.setAmount(rs.getBigDecimal("amount"));
                    vo.setReason(rs.getString("reason"));
                    vo.setApproveNote(rs.getString("approve_note"));
                    Date date = rs.getDate("writeoff_date");
                    vo.setWriteoffDate(date == null ? null : date.toLocalDate());
                    vo.setFileIds(rs.getString("file_ids"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long createWriteoff(WriteoffSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:writeoff");
        businessGuard.requirePermission("channel:finance:secret");
        businessGuard.amount(request.getAmount(), true);
        Long tenant = ChannelTenantContext.tenantId();
        if (request.getChannelPartyId() != null) {
            requireParty(request.getChannelPartyId(), tenant);
        }
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), true);
        }
        String key = requireCollectionKey(request.getRequestKey(), "坏账核销");
        // R5-06：预查命中同 requestKey 也要比对载荷（一致幂等返回、不一致报冲突）
        Long replayed = idempotentWriteoff(key, request);
        if (replayed != null) {
            return replayed;
        }
        String actor = businessGuard.actor().toString();
        try {
            jdbcTemplate.update("INSERT INTO channel_debt_writeoff(channel_party_id,opportunity_id,amount,reason,approve_note,writeoff_date,"
                            + "request_key,file_ids,creator,updater,tenant_id) VALUES(?,?,?,?,?,?,?,?,?,?,?)",
                    request.getChannelPartyId(), request.getOpportunityId(), request.getAmount(),
                    StrUtil.maxLength(StrUtil.blankToDefault(StrUtil.trimToNull(request.getReason()), "坏账核销"), 490),
                    StrUtil.maxLength(StrUtil.trimToNull(request.getApproveNote()), 490),
                    Date.valueOf(request.getWriteoffDate() == null ? LocalDate.now() : request.getWriteoffDate()),
                    key, StrUtil.trimToNull(request.getFileIds()), actor, actor, tenant);
        } catch (org.springframework.dao.DuplicateKeyException duplicate) {
            // R5-06：并发重放撞 uk_writeoff_request —— 回查已存在那笔并比对金额/主体，一致按幂等返回，不一致报业务错误
            return idempotentWriteoff(key, request);
        }
        return jdbcTemplate.queryForObject("SELECT id FROM channel_debt_writeoff WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
    }

    public void deleteWriteoff(Long id) {
        businessGuard.requirePermission("channel:debt:writeoff");
        businessGuard.requirePermission("channel:finance:secret");
        int updated = jdbcTemplate.update("UPDATE channel_debt_writeoff SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /** 坏账核销合计（不计入还款） */
    public BigDecimal writeoffAmount() {
        BigDecimal value = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_debt_writeoff WHERE tenant_id=? AND deleted=0",
                BigDecimal.class, ChannelTenantContext.tenantId());
        return value == null ? BigDecimal.ZERO : value;
    }

    // ============================== 27. 催款材料包 ==============================

    public CollectionPackRespVO collectionPack(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:collection-pack");
        businessGuard.requirePermission("channel:finance:secret");
        DebtSummaryRespVO summary = debtService.summary(channelPartyId);
        CollectionPackRespVO pack = new CollectionPackRespVO();
        pack.setChannelPartyId(channelPartyId);
        pack.setChannelName(summary.getChannelName());
        pack.setAsOfDate(LocalDate.now());
        pack.setOwedAmount(summary.getOwedAmount());
        pack.setRepaidAmount(summary.getRepaidAmount());
        pack.setOutstandingAmount(summary.getOutstandingAmount());
        pack.setCostGapAmount(summary.getCostGapAmount());
        pack.setCollectionGapAmount(summary.getCollectionGapAmount());
        pack.setProjects(debtService.projects(channelPartyId));
        pack.setAging(aging(channelPartyId));
        pack.setLogs(logs(channelPartyId, null, 20));
        pack.setRepayments(debtService.repayments());
        pack.setTalkingPoints(talkingPoints(pack));
        pack.setTextVersion(textVersion(pack));
        return pack;
    }

    private List<String> talkingPoints(CollectionPackRespVO pack) {
        List<String> points = new ArrayList<>();
        points.add("先确认金额：累计欠款 " + money(pack.getOwedAmount()) + " 元，已还 " + money(pack.getRepaidAmount())
                + " 元，尚欠 " + money(pack.getOutstandingAmount()) + " 元。");
        for (DebtAgingRespVO bucket : pack.getAging()) {
            if (bucket.getAmount().signum() > 0) {
                points.add("账龄 " + bucket.getLabel() + "：" + bucket.getProjectCount() + " 个项目，合计 "
                        + money(bucket.getAmount()) + " 元，优先处理。");
            }
        }
        int stuck = 0;
        for (DebtProjectRespVO project : pack.getProjects()) {
            if (project.getMissing() == null && positiveGap(project).signum() > 0) {
                stuck++;
            }
            if (stuck >= 3) {
                break;
            }
        }
        points.add("建议动作：发对账单取得书面确认（可中断时效）；对逾期项目约定还款计划并留书面记录。");
        return points;
    }

    private String textVersion(CollectionPackRespVO pack) {
        StringBuilder sb = new StringBuilder();
        sb.append("【欠款对账】").append(pack.getChannelName() == null ? "全部渠道" : pack.getChannelName())
                .append("　截至 ").append(pack.getAsOfDate()).append("\n");
        sb.append("欠款合计：").append(money(pack.getOwedAmount())).append(" 元；已还：")
                .append(money(pack.getRepaidAmount())).append(" 元；尚欠：").append(money(pack.getOutstandingAmount())).append(" 元\n");
        sb.append("其中开发成本差额 ").append(money(pack.getCostGapAmount())).append(" 元，实际收款差额 ")
                .append(money(pack.getCollectionGapAmount())).append(" 元\n");
        for (DebtProjectRespVO project : pack.getProjects()) {
            BigDecimal gap = positiveGap(project);
            if (gap.signum() <= 0) {
                continue;
            }
            sb.append("· ").append(project.getOpportunityName()).append("：尚欠 ").append(money(gap)).append(" 元\n");
        }
        return sb.toString();
    }

    // ============================== 30. 对接人档案 ==============================

    /** 对接人档案：联系人关联的价格凭证、还款承诺、催款记录 */
    public PartyContactProfileRespVO contactProfile(Long contactId) {
        businessGuard.requirePermission("channel:party-contact:query");
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT c.id,c.party_id,p.name AS party_name,c.name,c.position,"
                        + " c.phone,c.email,c.is_primary,c.remark FROM channel_party_contact c"
                        + " LEFT JOIN channel_party p ON p.id=c.party_id AND p.tenant_id=c.tenant_id"
                        + " WHERE c.id=? AND c.tenant_id=? AND c.deleted=0", contactId, tenant);
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> row = rows.get(0);
        PartyContactProfileRespVO vo = new PartyContactProfileRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        Long partyId = row.get("party_id") == null ? null : ((Number) row.get("party_id")).longValue();
        vo.setPartyId(partyId);
        vo.setPartyName((String) row.get("party_name"));
        vo.setName((String) row.get("name"));
        vo.setPosition((String) row.get("position"));
        vo.setPhone((String) row.get("phone"));
        vo.setEmail((String) row.get("email"));
        vo.setIsPrimary(bit(row.get("is_primary")));
        vo.setRemark((String) row.get("remark"));
        String name = vo.getName();

        List<PartyContactProfileRespVO.EvidenceItem> evidences = new ArrayList<>();
        if (StrUtil.isNotBlank(name)) {
            StringBuilder sql = new StringBuilder("SELECT e.id,e.opportunity_id,op.name AS opportunity_name,e.price_type,e.amount,"
                    + " e.evidence_type,e.occurred_date,e.content FROM channel_price_evidence e"
                    + " LEFT JOIN channel_opportunity op ON op.id=e.opportunity_id AND op.tenant_id=e.tenant_id"
                    + " WHERE e.tenant_id=? AND e.deleted=0 AND e.counterpart=?");
            List<Object> args = new ArrayList<>(List.of(tenant, name.trim()));
            if (partyId != null) {
                sql.append(" AND op.primary_channel_party_id=?");
                args.add(partyId);
            }
            sql.append(" ORDER BY e.occurred_date DESC,e.id DESC");
            for (Map<String, Object> item : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
                PartyContactProfileRespVO.EvidenceItem evidence = new PartyContactProfileRespVO.EvidenceItem();
                evidence.setId(((Number) item.get("id")).longValue());
                evidence.setOpportunityId(item.get("opportunity_id") == null ? null : ((Number) item.get("opportunity_id")).longValue());
                evidence.setOpportunityName((String) item.get("opportunity_name"));
                evidence.setPriceType((String) item.get("price_type"));
                evidence.setAmount(decimal(item.get("amount")));
                evidence.setEvidenceType((String) item.get("evidence_type"));
                evidence.setOccurredDate(date(item.get("occurred_date")));
                evidence.setContent((String) item.get("content"));
                evidences.add(evidence);
            }
        }
        vo.setEvidences(evidences);
        vo.setEvidenceCount(evidences.size());

        List<PartyContactProfileRespVO.PromiseItem> promises = new ArrayList<>();
        if (partyId != null && StrUtil.isNotBlank(name)) {
            BigDecimal openAmount = BigDecimal.ZERO;
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT id,amount,promised_date,made_date,written,status,"
                            + " fulfilled_amount,source FROM channel_debt_promise WHERE tenant_id=? AND deleted=0"
                            + " AND channel_party_id=? AND contact_name=? ORDER BY promised_date DESC,id DESC",
                    tenant, partyId, name.trim())) {
                PartyContactProfileRespVO.PromiseItem promise = new PartyContactProfileRespVO.PromiseItem();
                promise.setId(((Number) item.get("id")).longValue());
                promise.setAmount(decimal(item.get("amount")));
                promise.setPromisedDate(date(item.get("promised_date")));
                promise.setMadeDate(date(item.get("made_date")));
                promise.setWritten(bit(item.get("written")));
                promise.setStatus((String) item.get("status"));
                promise.setFulfilledAmount(decimal(item.get("fulfilled_amount")));
                promise.setSource((String) item.get("source"));
                if (promise.getAmount() != null && ("open".equals(promise.getStatus()) || "partial".equals(promise.getStatus()))) {
                    BigDecimal fulfilled = promise.getFulfilledAmount() == null ? BigDecimal.ZERO : promise.getFulfilledAmount();
                    openAmount = openAmount.add(promise.getAmount().subtract(fulfilled));
                }
                promises.add(promise);
            }
            vo.setOpenPromiseAmount(openAmount);
        } else {
            vo.setOpenPromiseAmount(BigDecimal.ZERO);
        }
        vo.setPromises(promises);
        vo.setPromiseCount(promises.size());

        List<CollectionLogRespVO> logs = logs(null, null, 50).stream()
                .filter(log -> contactId.equals(log.getContactId())).toList();
        vo.setLogs(logs);
        vo.setLogCount(logs.size());
        vo.setLastLogDate(logs.isEmpty() ? null : logs.get(0).getLogDate());
        return vo;
    }

    // ============================== 工具 ==============================

    /**
     * R5-06：催款记录 / 坏账核销缺幂等键时不再回退随机 UUID（那等于没有幂等，双击就落两条），直接拒绝，
     * 由调用方（前端 / 移动端）生成一次并在重试时复用。
     */
    private static String requireCollectionKey(String requestKey, String action) {
        if (StrUtil.isBlank(requestKey)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), action + "缺少幂等键（requestKey），请刷新页面后重试");
        }
        return requestKey.trim();
    }

    private Long idempotentCollectionLog(String key, CollectionLogSaveReqVO request) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, channel_party_id, opportunity_id, way, result FROM channel_collection_log"
                        + " WHERE tenant_id=? AND request_key=? AND deleted=0 ORDER BY id LIMIT 1 FOR SHARE",
                ChannelTenantContext.tenantId(), key);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        boolean same = java.util.Objects.equals(longOrNull(row.get("channel_party_id")), request.getChannelPartyId())
                && java.util.Objects.equals(longOrNull(row.get("opportunity_id")), request.getOpportunityId())
                && java.util.Objects.equals(String.valueOf(row.get("way")), request.getWay())
                && java.util.Objects.equals(String.valueOf(row.get("result")), request.getResult());
        if (!same) {
            throw new ServiceException(IDEMPOTENCY_CONFLICT.getCode(), "幂等键已用于不同业务内容");
        }
        return ((Number) row.get("id")).longValue();
    }

    private Long idempotentWriteoff(String key, WriteoffSaveReqVO request) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, channel_party_id, opportunity_id, amount FROM channel_debt_writeoff"
                        + " WHERE tenant_id=? AND request_key=? AND deleted=0 ORDER BY id LIMIT 1 FOR SHARE",
                ChannelTenantContext.tenantId(), key);
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        BigDecimal amount = decimal(row.get("amount"));
        boolean same = amount != null && amount.compareTo(request.getAmount()) == 0
                && java.util.Objects.equals(longOrNull(row.get("channel_party_id")), request.getChannelPartyId())
                && java.util.Objects.equals(longOrNull(row.get("opportunity_id")), request.getOpportunityId());
        if (!same) {
            throw new ServiceException(IDEMPOTENCY_CONFLICT.getCode(), "幂等键已用于不同业务内容");
        }
        return ((Number) row.get("id")).longValue();
    }

    private static Long longOrNull(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private void requireParty(Long partyId, Long tenant) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                Integer.class, partyId, tenant);
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private static LocalDate date(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof java.time.LocalDateTime localDateTime) {
            return localDateTime.toLocalDate();
        }
        throw new IllegalArgumentException("无法转换日期: " + value.getClass());
    }

    /** MySQL bit(1) 通过 JDBC 返回 Boolean，其它场景可能是 Number */
    private static boolean bit(Object value) {
        if (value instanceof Boolean flag) {
            return flag;
        }
        return value instanceof Number number && number.intValue() != 0;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private static String money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }
}
