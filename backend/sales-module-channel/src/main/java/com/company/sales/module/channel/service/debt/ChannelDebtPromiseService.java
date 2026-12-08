package com.company.sales.module.channel.service.debt;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseReminderVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseRespVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseStatsVO;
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
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 还款承诺跟踪（第 28 条）：登记、修改、删除承诺，按渠道统计兑现率与平均延迟天数，
 * 并给出到期前 3 天与到期当天的提醒数据。
 */
@Service
public class ChannelDebtPromiseService {

    private static final Set<String> STATUSES = Set.of("open", "partial", "fulfilled", "broken", "cancelled");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<DebtPromiseRespVO> list(Long channelPartyId, String status) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        StringBuilder sql = new StringBuilder("SELECT pr.*, p.name AS channel_name FROM channel_debt_promise pr"
                + " LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + " WHERE pr.tenant_id=? AND pr.deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (channelPartyId != null) {
            sql.append(" AND pr.channel_party_id=?");
            args.add(channelPartyId);
        }
        if (StrUtil.isNotBlank(status)) {
            sql.append(" AND pr.status=?");
            args.add(status.trim());
        }
        sql.append(" ORDER BY FIELD(pr.status,'open','partial','broken','fulfilled','cancelled'), pr.promised_date ASC, pr.id DESC");
        List<DebtPromiseRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(vo(row));
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(DebtPromiseSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requirePermission("channel:finance:secret");
        if (request.getPromisedDate() == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getAmount() != null) {
            businessGuard.amount(request.getAmount(), true);
        }
        Long tenant = ChannelTenantContext.tenantId();
        if (request.getChannelPartyId() != null) {
            requireParty(request.getChannelPartyId(), tenant);
        }
        String fileIds = StrUtil.trimToNull(request.getFileIds());
        businessGuard.attachments(fileIds);
        String key = StrUtil.isBlank(request.getRequestKey()) ? "promise-" + UUID.randomUUID() : request.getRequestKey().trim();
        List<Long> existing = jdbcTemplate.queryForList("SELECT id FROM channel_debt_promise WHERE tenant_id=? AND request_key=?",
                Long.class, tenant, key);
        if (!existing.isEmpty()) {
            return existing.get(0);
        }
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_debt_promise(channel_party_id, contact_name, amount, promised_date, made_date,"
                        + " written, source, file_ids, status, fulfilled_amount, request_key, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                request.getChannelPartyId(), StrUtil.maxLength(StrUtil.trimToNull(request.getContactName()), 90),
                request.getAmount(), Date.valueOf(request.getPromisedDate()), Date.valueOf(LocalDate.now()),
                Boolean.TRUE.equals(request.getWritten()), StrUtil.maxLength(StrUtil.trimToNull(request.getSource()), 990),
                fileIds, "open", BigDecimal.ZERO, key, actor, actor, tenant);
        return jdbcTemplate.queryForObject("SELECT id FROM channel_debt_promise WHERE tenant_id=? AND request_key=?", Long.class, tenant, key);
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(DebtPromiseSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:create");
        businessGuard.requirePermission("channel:finance:secret");
        if (request.getId() == null || request.getPromisedDate() == null) {
            throw exception(INVALID_REFERENCE);
        }
        if (request.getAmount() != null) {
            businessGuard.amount(request.getAmount(), true);
        }
        if (request.getFulfilledAmount() != null) {
            businessGuard.amount(request.getFulfilledAmount(), false);
        }
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT channel_party_id, contact_name, amount, promised_date,"
                + " made_date, written, source, status, fulfilled_amount, fulfilled_date, file_ids"
                + " FROM channel_debt_promise WHERE id=? AND tenant_id=? AND deleted=0", request.getId(), tenant);
        if (rows.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        Map<String, Object> current = rows.get(0);
        String status = StrUtil.blankToDefault(StrUtil.trimToNull(request.getStatus()), String.valueOf(current.get("status")));
        if (!STATUSES.contains(status)) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (request.getChannelPartyId() != null) {
            requireParty(request.getChannelPartyId(), tenant);
        }
        String fileIds = StrUtil.trimToNull(request.getFileIds());
        businessGuard.attachments(fileIds, String.valueOf(current.get("file_ids") == null ? "" : current.get("file_ids")));
        // E-81：部分更新（台账里「记没兑现」只改状态与备注）不能把原登记的渠道 / 日期 / 金额冲成空
        Object promisedValue = request.getPromisedDate() != null ? request.getPromisedDate() : date(current.get("promised_date"));
        if (promisedValue == null) {
            throw exception(INVALID_REFERENCE);
        }
        Object partyValue = request.getChannelPartyId() != null ? request.getChannelPartyId() : current.get("channel_party_id");
        Object amountValue = request.getAmount() != null ? request.getAmount() : current.get("amount");
        Object contactValue = StrUtil.trimToNull(request.getContactName()) != null ? request.getContactName() : current.get("contact_name");
        Object writtenValue = request.getWritten() != null ? request.getWritten() : current.get("written");
        Object sourceValue = StrUtil.trimToNull(request.getSource()) != null ? request.getSource() : current.get("source");
        BigDecimal fulfilled = request.getFulfilledAmount() != null ? request.getFulfilledAmount()
                : decimal(current.get("fulfilled_amount"));
        LocalDate fulfilledDate = request.getFulfilledDate() != null ? request.getFulfilledDate()
                : date(current.get("fulfilled_date"));
        LocalDate made = request.getMadeDate() != null ? request.getMadeDate() : date(current.get("made_date"));
        if (made == null) {
            made = LocalDate.now();
        }
        int updated = jdbcTemplate.update("UPDATE channel_debt_promise SET channel_party_id=?, contact_name=?, amount=?,"
                        + " promised_date=?, made_date=?, written=?, source=?, file_ids=?, status=?, fulfilled_amount=?,"
                        + " fulfilled_date=?, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                partyValue, StrUtil.maxLength(contactValue == null ? null : contactValue.toString(), 90),
                amountValue, promisedValue instanceof LocalDate ? Date.valueOf((LocalDate) promisedValue) : promisedValue, Date.valueOf(made),
                Boolean.TRUE.equals(writtenValue), StrUtil.maxLength(sourceValue == null ? null : sourceValue.toString(), 990),
                fileIds, status, fulfilled, fulfilledDate == null ? null : Date.valueOf(fulfilledDate),
                businessGuard.actor().toString(), request.getId(), tenant);
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:debt:delete");
        businessGuard.requirePermission("channel:finance:secret");
        int updated = jdbcTemplate.update("UPDATE channel_debt_promise SET deleted=1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /** 按渠道统计兑现率与平均延迟天数 */
    public List<DebtPromiseStatsVO> stats(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate today = LocalDate.now();
        StringBuilder sql = new StringBuilder("SELECT pr.channel_party_id, p.name AS channel_name, pr.amount, pr.fulfilled_amount,"
                + " pr.promised_date, pr.fulfilled_date, pr.status FROM channel_debt_promise pr"
                + " LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + " WHERE pr.tenant_id=? AND pr.deleted=0");
        List<Object> args = new ArrayList<>(List.of(tenant));
        if (channelPartyId != null) {
            sql.append(" AND pr.channel_party_id=?");
            args.add(channelPartyId);
        }
        Map<Long, DebtPromiseStatsVO> grouped = new LinkedHashMap<>();
        Map<Long, BigDecimal> delaySum = new LinkedHashMap<>();
        Map<Long, Integer> delayCount = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            Long key = row.get("channel_party_id") == null ? 0L : ((Number) row.get("channel_party_id")).longValue();
            DebtPromiseStatsVO vo = grouped.computeIfAbsent(key, k -> {
                DebtPromiseStatsVO item = new DebtPromiseStatsVO();
                item.setChannelPartyId(k == 0L ? null : k);
                item.setChannelName((String) row.get("channel_name"));
                return item;
            });
            String status = (String) row.get("status");
            BigDecimal amount = decimal(row.get("amount"));
            BigDecimal fulfilled = decimal(row.get("fulfilled_amount"));
            LocalDate promised = date(row.get("promised_date"));
            LocalDate fulfilledDate = date(row.get("fulfilled_date"));
            if (promised != null && !promised.isAfter(today)) {
                vo.setDueCount(vo.getDueCount() + 1);
                if ("fulfilled".equals(status)) {
                    if (fulfilledDate != null && !fulfilledDate.isAfter(promised)) {
                        vo.setOnTimeCount(vo.getOnTimeCount() + 1);
                    } else {
                        vo.setLateCount(vo.getLateCount() + 1);
                        if (fulfilledDate != null) {
                            delaySum.merge(key, BigDecimal.valueOf(ChronoUnit.DAYS.between(promised, fulfilledDate)), BigDecimal::add);
                            delayCount.merge(key, 1, Integer::sum);
                        }
                    }
                } else if (!"cancelled".equals(status)) {
                    vo.setBrokenCount(vo.getBrokenCount() + 1);
                }
            }
            if ("open".equals(status) || "partial".equals(status)) {
                vo.setOpenCount(vo.getOpenCount() + 1);
                BigDecimal remaining = amount.subtract(fulfilled == null ? BigDecimal.ZERO : fulfilled);
                if (remaining.signum() > 0) {
                    vo.setOpenAmount(vo.getOpenAmount().add(remaining));
                }
            }
        }
        for (DebtPromiseStatsVO vo : grouped.values()) {
            if (vo.getDueCount() > 0) {
                vo.setOnTimeRate(BigDecimal.valueOf(vo.getOnTimeCount())
                        .divide(BigDecimal.valueOf(vo.getDueCount()), 4, RoundingMode.HALF_UP));
            }
            Long key = vo.getChannelPartyId() == null ? 0L : vo.getChannelPartyId();
            Integer count = delayCount.get(key);
            if (count != null && count > 0) {
                vo.setAverageDelayDays(delaySum.get(key).divide(BigDecimal.valueOf(count), 2, RoundingMode.HALF_UP));
            }
        }
        return new ArrayList<>(grouped.values());
    }

    /**
     * 到期提醒数据（供接口或任务使用）：待兑现且已到期或 3 天内到期的承诺。
     * 不做权限校验，调用方自行校验。
     */
    public List<DebtPromiseReminderVO> dueReminders(Long channelPartyId) {
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate today = LocalDate.now();
        StringBuilder sql = new StringBuilder("SELECT pr.id, pr.channel_party_id, p.name AS channel_name, pr.contact_name,"
                + " pr.amount, pr.promised_date, pr.written, pr.source FROM channel_debt_promise pr"
                + " LEFT JOIN channel_party p ON p.id=pr.channel_party_id AND p.tenant_id=pr.tenant_id"
                + " WHERE pr.tenant_id=? AND pr.deleted=0 AND pr.status IN ('open','partial')"
                + " AND pr.promised_date<=?");
        List<Object> args = new ArrayList<>(List.of(tenant, Date.valueOf(today.plusDays(3))));
        if (channelPartyId != null) {
            sql.append(" AND pr.channel_party_id=?");
            args.add(channelPartyId);
        }
        sql.append(" ORDER BY pr.promised_date ASC, pr.id DESC");
        List<DebtPromiseReminderVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            DebtPromiseReminderVO vo = new DebtPromiseReminderVO();
            vo.setId(((Number) row.get("id")).longValue());
            vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
            vo.setChannelName((String) row.get("channel_name"));
            vo.setContactName((String) row.get("contact_name"));
            vo.setAmount(decimal(row.get("amount")));
            LocalDate promised = date(row.get("promised_date"));
            vo.setPromisedDate(promised);
            long daysLeft = promised == null ? 0 : ChronoUnit.DAYS.between(today, promised);
            vo.setDaysLeft(daysLeft);
            vo.setRemindKind(daysLeft < 0 ? "overdue" : daysLeft == 0 ? "due_today" : "due_soon");
            vo.setWritten(bool(row.get("written")));
            vo.setSource((String) row.get("source"));
            result.add(vo);
        }
        return result;
    }

    private void requireParty(Long partyId, Long tenant) {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0",
                Integer.class, partyId, tenant);
        if (count == null || count == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    private static DebtPromiseRespVO vo(Map<String, Object> row) {
        DebtPromiseRespVO vo = new DebtPromiseRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setChannelPartyId(row.get("channel_party_id") == null ? null : ((Number) row.get("channel_party_id")).longValue());
        vo.setChannelName((String) row.get("channel_name"));
        vo.setContactName((String) row.get("contact_name"));
        vo.setAmount(decimal(row.get("amount")));
        LocalDate promised = date(row.get("promised_date"));
        vo.setPromisedDate(promised);
        vo.setMadeDate(date(row.get("made_date")));
        vo.setWritten(bool(row.get("written")));
        vo.setSource((String) row.get("source"));
        Object files = row.get("file_ids");
        vo.setFileIds(files == null ? null : files.toString());
        String status = (String) row.get("status");
        vo.setStatus(status);
        vo.setFulfilledAmount(decimal(row.get("fulfilled_amount")));
        vo.setFulfilledDate(date(row.get("fulfilled_date")));
        long daysLeft = promised == null ? 0 : ChronoUnit.DAYS.between(LocalDate.now(), promised);
        vo.setDaysLeft(daysLeft);
        boolean open = "open".equals(status) || "partial".equals(status);
        vo.setDisplayStatus(open && promised != null && promised.isBefore(LocalDate.now()) ? "overdue" : status);
        vo.setCreator((String) row.get("creator"));
        return vo;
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
        return value != null && "true".equalsIgnoreCase(value.toString());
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
        return LocalDate.parse(value.toString().substring(0, 10));
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
