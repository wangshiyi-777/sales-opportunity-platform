package com.company.sales.module.channel.service.timeentry;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntryRespVO;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntrySaveReqVO;
import com.company.sales.module.channel.controller.admin.timeentry.vo.TimeEntrySummaryRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 周时间投入：粗略记录每周各人的时间分配，并与本周回款对比给出粗略回报。
 */
@Service
public class ChannelTimeEntryService {

    private static final List<String> CATEGORIES = List.of("follow_up", "bid", "delivery", "collection", "internal", "other");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private AdminUserApi adminUserApi;

    /** 列表：按周或按人筛选，均为空看最近记录 */
    public List<TimeEntryRespVO> list(LocalDate week, Long userId) {
        businessGuard.requirePermission("channel:time-entry:query");
        // R4-09：仅持 secret 底账权限的人可查看全员工时；其他人只能看自己的（防止未来下放后越权查看同事工时）
        boolean all = businessGuard.hasPermission("channel:finance:secret");
        if (!all) {
            Long self = businessGuard.actor();
            if (userId != null && !userId.equals(self)) {
                throw exception(BUSINESS_ACCESS_DENIED);
            }
            userId = self;
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM channel_time_entry WHERE tenant_id=? AND deleted=0");
        List<Object> args = new ArrayList<>(List.of(ChannelTenantContext.tenantId()));
        if (week != null) {
            sql.append(" AND week_start=?");
            args.add(Date.valueOf(weekStart(week)));
        }
        if (userId != null) {
            sql.append(" AND user_id=?");
            args.add(userId);
        }
        sql.append(" ORDER BY week_start DESC, user_id, id DESC");
        List<TimeEntryRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            result.add(entry(row));
        }
        Map<Long, String> names = new LinkedHashMap<>();
        result.stream().map(TimeEntryRespVO::getUserId).filter(Objects::nonNull).forEach(id -> names.put(id, null));
        if (!names.isEmpty()) {
            adminUserApi.getUserMap(names.keySet()).forEach((id, user) -> names.put(id, user.getNickname()));
        }
        result.forEach(vo -> vo.setUserName(names.get(vo.getUserId())));
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(TimeEntrySaveReqVO request) {
        businessGuard.requirePermission("channel:time-entry:create");
        if (!CATEGORIES.contains(request.getCategory())) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "类别不在可选范围内");
        }
        if (request.getHours() == null || request.getHours().signum() < 0) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "投入小时数不能为负");
        }
        Long userId = request.getUserId() == null ? businessGuard.actor() : request.getUserId();
        // R4-09：非 secret 用户只能给自己登记工时，不能代录他人
        if (!businessGuard.hasPermission("channel:finance:secret") && !userId.equals(businessGuard.actor())) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
        adminUserApi.validateUser(userId);
        LocalDate week = weekStart(request.getWeekStart() == null ? LocalDate.now() : request.getWeekStart());
        String actor = businessGuard.actor().toString();
        return com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_time_entry(user_id,week_start,hours,category,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?)",
                userId, Date.valueOf(week), request.getHours(), request.getCategory(),
                StrUtil.maxLength(StrUtil.trimToNull(request.getRemark()), 490), actor, actor, ChannelTenantContext.tenantId());
    }

    public void delete(Long id) {
        businessGuard.requirePermission("channel:time-entry:delete");
        // R4-09：非 secret 用户只能删自己登记的工时
        if (!businessGuard.hasPermission("channel:finance:secret")) {
            Long owner = jdbcTemplate.query("SELECT user_id FROM channel_time_entry WHERE id=? AND tenant_id=? AND deleted=0",
                    (rs, i) -> (Long) rs.getObject(1, Long.class), id, ChannelTenantContext.tenantId())
                    .stream().findFirst().orElse(null);
            if (owner == null || !owner.equals(businessGuard.actor())) {
                throw exception(BUSINESS_ACCESS_DENIED);
            }
        }
        int updated = jdbcTemplate.update("UPDATE channel_time_entry SET deleted=1,updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                businessGuard.actor().toString(), id, ChannelTenantContext.tenantId());
        if (updated != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /** 周汇总：按类别小时数、本周回款额、粗略回报（回款/小时） */
    public TimeEntrySummaryRespVO summary(LocalDate week) {
        businessGuard.requirePermission("channel:time-entry:query");
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate start = weekStart(week == null ? LocalDate.now() : week);
        LocalDate end = start.plusDays(7);
        // R4-09：无 secret 底账权限时只看本人工时，且不返回回款额与粗略回报（那是全公司钱口径）
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        Long self = businessGuard.actor();

        TimeEntrySummaryRespVO vo = new TimeEntrySummaryRespVO();
        vo.setWeekStart(start);
        BigDecimal total = BigDecimal.ZERO;
        List<TimeEntrySummaryRespVO.CategoryHours> byCategory = new ArrayList<>();
        String categorySql = "SELECT category, COALESCE(SUM(hours),0) AS hours FROM channel_time_entry"
                + " WHERE tenant_id=? AND deleted=0 AND week_start=?"
                + (secret ? "" : " AND user_id=?")
                + " GROUP BY category ORDER BY SUM(hours) DESC";
        Object[] categoryArgs = secret ? new Object[]{tenant, Date.valueOf(start)}
                : new Object[]{tenant, Date.valueOf(start), self};
        for (Map<String, Object> row : jdbcTemplate.queryForList(categorySql, categoryArgs)) {
            TimeEntrySummaryRespVO.CategoryHours item = new TimeEntrySummaryRespVO.CategoryHours();
            item.setCategory((String) row.get("category"));
            item.setHours(decimal(row.get("hours")));
            byCategory.add(item);
            total = total.add(item.getHours());
        }
        vo.setTotalHours(total);
        vo.setByCategory(byCategory);
        if (secret) {
            BigDecimal received = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(amount),0) FROM channel_receipt"
                    + " WHERE tenant_id=? AND deleted=0 AND status='confirmed' AND received_time>=? AND received_time<?",
                    BigDecimal.class, tenant, Date.valueOf(start), Date.valueOf(end));
            vo.setReceivedAmount(received == null ? BigDecimal.ZERO : received);
            vo.setReturnPerHour(total.signum() > 0 ? vo.getReceivedAmount().divide(total, 2, RoundingMode.HALF_UP) : null);
        } else {
            // 无 secret：不返回回款额与回报率
            vo.setReceivedAmount(null);
            vo.setReturnPerHour(null);
        }
        return vo;
    }

    private static LocalDate weekStart(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private static TimeEntryRespVO entry(Map<String, Object> row) {
        TimeEntryRespVO vo = new TimeEntryRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setUserId(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue());
        Object week = row.get("week_start");
        vo.setWeekStart(week instanceof Date date ? date.toLocalDate() : week instanceof LocalDate local ? local : null);
        vo.setHours(decimal(row.get("hours")));
        vo.setCategory((String) row.get("category"));
        vo.setRemark((String) row.get("remark"));
        return vo;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
