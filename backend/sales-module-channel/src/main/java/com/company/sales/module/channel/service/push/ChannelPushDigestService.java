package com.company.sales.module.channel.service.push;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.PLAN_SETTLED;

/**
 * 按角色主动推送：只聚合「派给这个人」的未完成待办，推成一条群消息。
 *
 * <p>铁律（AGENTS.md）：Webhook 正文严禁出现金额、渠道名、客户电话，绝不使用带金额的待办 title。
 * 正文只由「风险类型中文名 + 项目名 + 到期日 / 逾期天数 + 站内链接」拼成，零 Emoji。
 * 站内 my-digest 接口可返回带金额明细，供人自己登录查看。
 *
 * <p>能力判定一律按 userId 显式判（不读请求级登录态），后台定时任务里也判得准；
 * 纯交付关系（DELIVERY_ONLY）下剔除回款、承诺、合同三类。
 */
@Service
@Slf4j
public class ChannelPushDigestService {

    static final String GROUP_COLLECT = "collect_due";
    static final String GROUP_MILESTONE = "milestone_overdue";
    static final String GROUP_PROMISE = "debt_promise_due";
    static final String GROUP_CONTRACT = "own_contract_unsigned";

    /** 固定分组顺序：本周必催回款 / 超期里程碑 / 到期还款承诺 / 已签上游待补本方合同 */
    static final List<String> GROUP_ORDER = List.of(GROUP_COLLECT, GROUP_MILESTONE, GROUP_PROMISE, GROUP_CONTRACT);

    private static final Map<String, String> GROUP_TITLE = Map.of(
            GROUP_COLLECT, "本周必催回款",
            GROUP_MILESTONE, "超期里程碑",
            GROUP_PROMISE, "到期还款承诺",
            GROUP_CONTRACT, "已签上游待补本方合同");

    private static final Map<String, String> KIND_GROUP = Map.of(
            "overdue_receivable", GROUP_COLLECT,
            "invoiced_not_received", GROUP_COLLECT,
            "receivable_due_soon", GROUP_COLLECT,
            "milestone_overdue", GROUP_MILESTONE,
            "debt_promise_due", GROUP_PROMISE,
            "own_contract_unsigned", GROUP_CONTRACT);

    private static final Map<String, String> KIND_LABEL = Map.of(
            "overdue_receivable", "逾期回款",
            "invoiced_not_received", "开票未收",
            "receivable_due_soon", "回款临近",
            "milestone_overdue", "里程碑超期",
            "debt_promise_due", "还款承诺到期",
            "own_contract_unsigned", "待补本方合同");

    /** 纯交付关系下一律剔除：回款、承诺、合同（只留交付骨架）。 */
    private static final Set<String> DELIVERY_HIDDEN = Set.of(
            "overdue_receivable", "invoiced_not_received", "receivable_due_soon",
            "debt_promise_due", "own_contract_unsigned");

    private static final int MAX_ATTEMPTS = 3;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelReminderService reminderService;
    @Resource
    private ChannelAccessContext accessContext;
    @Resource
    private ChannelPushEndpointService endpointService;
    @Resource
    private ChannelPushSender sender;

    /** 一条待办摘要（站内可带金额，Webhook 正文不带） */
    public record DigestItem(Long taskId, String kind, String kindLabel, Long opportunityId,
                             String opportunityName, LocalDate dueDate, Integer daysLate,
                             BigDecimal amount) {
    }

    /** 一个分组 */
    public record DigestGroup(String key, String title, List<DigestItem> items) {
    }

    /** 摘要结果：text 为 Webhook 正文（零金额），groups 供站内明细 */
    public record DigestResult(String text, List<DigestGroup> groups, int itemCount) {
    }

    /** 风险类型 -> 分组键；不在推送范围内返回 null */
    static String groupKey(String kind) {
        return kind == null ? null : KIND_GROUP.get(kind);
    }

    /** 纯交付关系是否剔除该类型 */
    static boolean keep(String kind, ChannelAccessContext.Relation relation) {
        if (relation != ChannelAccessContext.Relation.DELIVERY_ONLY) {
            return true;
        }
        return kind != null && !DELIVERY_HIDDEN.contains(kind);
    }

    /** 站内链接（工作台待办） */
    static String link() {
        return "/channel/workbench";
    }

    /** 当日去重键：digest:{endpointId}:{yyyyMMdd} */
    static String dedupKey(Long endpointId, LocalDate date) {
        return "digest:" + endpointId + ":" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
    }

    /** 拼 Webhook 正文：零金额、零渠道名、零 Emoji */
    static String renderText(LocalDate date, List<DigestGroup> groups) {
        StringBuilder sb = new StringBuilder();
        sb.append("经营待办提醒（").append(date).append("）\n");
        int total = groups.stream().mapToInt(group -> group.items().size()).sum();
        if (total == 0) {
            sb.append("今天没有要提醒的待办。");
            return sb.toString();
        }
        sb.append("共 ").append(total).append(" 件\n");
        for (DigestGroup group : groups) {
            if (group.items().isEmpty()) {
                continue;
            }
            sb.append("\n").append(group.title()).append("\n");
            for (DigestItem item : group.items()) {
                sb.append("- ").append(item.kindLabel());
                if (StrUtil.isNotBlank(item.opportunityName())) {
                    sb.append("：").append(item.opportunityName());
                }
                if (item.daysLate() != null && item.daysLate() > 0) {
                    sb.append("，已逾期 ").append(item.daysLate()).append(" 天");
                } else if (item.dueDate() != null) {
                    sb.append("，").append(item.dueDate()).append(" 到期");
                }
                sb.append("\n");
            }
        }
        sb.append("\n打开工作台：").append(link());
        return sb.toString();
    }

    /** 当前人力度的推送摘要（站内接口，可带金额） */
    public DigestResult digestFor(Long userId) {
        LocalDate today = LocalDate.now();
        List<DigestGroup> groups = collect(userId, today);
        return new DigestResult(renderText(today, groups), groups,
                groups.stream().mapToInt(group -> group.items().size()).sum());
    }

    private List<DigestGroup> collect(Long userId, LocalDate today) {
        Map<String, List<DigestItem>> buckets = new LinkedHashMap<>();
        for (String key : GROUP_ORDER) {
            buckets.put(key, new ArrayList<>());
        }
        if (userId == null || userId <= 0) {
            return toGroups(buckets);
        }
        String sql = "SELECT t.id task_id, t.kind, t.opportunity_id, t.target_type, t.target_id, t.due_time,"
                + " op.name AS opportunity_name,"
                + " CASE WHEN t.target_type='receivable_plan' THEN (SELECT (p.amount - " + PLAN_SETTLED + ")"
                + "   FROM channel_receivable_plan p WHERE p.id=t.target_id AND p.tenant_id=t.tenant_id AND p.deleted=0)"
                + " WHEN t.target_type='debt_promise' THEN (SELECT dp.amount FROM channel_debt_promise dp"
                + "   WHERE dp.id=t.target_id AND dp.tenant_id=t.tenant_id AND dp.deleted=0) END AS amount"
                + " FROM channel_task t"
                + " LEFT JOIN channel_opportunity op ON op.id=t.opportunity_id AND op.tenant_id=t.tenant_id AND op.deleted=0"
                + " WHERE t.tenant_id=? AND t.deleted=0 AND t.owner_user_id=? AND t.status IN ('pending','processing')"
                + " ORDER BY t.due_time, t.id";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, ChannelTenantContext.tenantId(), userId);
        for (Map<String, Object> row : rows) {
            String kind = str(row.get("kind"));
            String group = groupKey(kind);
            if (group == null || !reminderService.canReadRiskKind(kind, userId)) {
                continue;
            }
            Long opportunityId = number(row.get("opportunity_id"));
            ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
            if (!keep(kind, relation)) {
                continue;
            }
            LocalDate due = date(row.get("due_time"));
            int daysLate = due == null ? 0 : (int) ChronoUnit.DAYS.between(due, today);
            DigestItem item = new DigestItem(number(row.get("task_id")), kind,
                    KIND_LABEL.getOrDefault(kind, kind), opportunityId, str(row.get("opportunity_name")),
                    due, Math.max(daysLate, 0), decimal(row.get("amount")));
            buckets.get(group).add(item);
        }
        return toGroups(buckets);
    }

    private static List<DigestGroup> toGroups(Map<String, List<DigestItem>> buckets) {
        List<DigestGroup> groups = new ArrayList<>();
        for (String key : GROUP_ORDER) {
            List<DigestItem> items = buckets.getOrDefault(key, List.of());
            if (!items.isEmpty()) {
                groups.add(new DigestGroup(key, GROUP_TITLE.get(key), List.copyOf(items)));
            }
        }
        return groups;
    }

    /**
     * 给所有启用端点的人各推一条当日摘要（挂在每日简报末尾，整体 try/catch，不阻断简报）。
     *
     * @return 实际推送成功的人数
     */
    public int pushDigestAll() {
        List<PushEndpointDO> endpoints;
        try {
            endpoints = endpointService.enabledAll();
        } catch (RuntimeException error) {
            log.warn("[pushDigestAll][读取推送端点失败：{}]", error.getMessage());
            return 0;
        }
        int pushed = 0;
        for (PushEndpointDO endpoint : endpoints) {
            try {
                if (pushOne(endpoint)) {
                    pushed++;
                }
            } catch (RuntimeException error) {
                log.warn("[pushDigestAll][端点 {} 推送异常：{}]", endpoint.getId(), error.getMessage());
            }
        }
        return pushed;
    }

    /** 单端点推送：INSERT IGNORE 防当日重推，失败 attempts+1 且仅在 attempts 小于 3 时重试 */
    private boolean pushOne(PushEndpointDO endpoint) {
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate today = LocalDate.now();
        String dedupKey = dedupKey(endpoint.getId(), today);
        int inserted = jdbcTemplate.update("INSERT IGNORE INTO channel_push_log(endpoint_id, user_id, dedup_key, status,"
                        + " attempts, item_count, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,'sending',0,0,'system','system',?)",
                endpoint.getId(), endpoint.getUserId(), dedupKey, tenant);
        if (inserted == 0) {
            Map<String, Object> existing = jdbcTemplate.queryForList(
                            "SELECT status, attempts FROM channel_push_log WHERE tenant_id=? AND dedup_key=?",
                            tenant, dedupKey)
                    .stream().findFirst().orElse(null);
            if (existing == null || !"failed".equals(str(existing.get("status")))) {
                // 已发送 / 正在发送：当日不再重推
                return false;
            }
            Long attempts = number(existing.get("attempts"));
            if (attempts != null && attempts >= MAX_ATTEMPTS) {
                return false;
            }
        }
        DigestResult digest = digestFor(endpoint.getUserId());
        if (digest.itemCount() == 0) {
            finishLog(tenant, dedupKey, "sent", digest.itemCount(), "当日没有要提醒的待办");
            return false;
        }
        ChannelPushSender.SendResult result = sender.send(endpoint, digest.text());
        if (result.ok()) {
            finishLog(tenant, dedupKey, "sent", digest.itemCount(), null);
            markEndpoint(endpoint, "sent");
            return true;
        }
        finishLog(tenant, dedupKey, "failed", digest.itemCount(), StrUtil.maxLength(result.message(), 480));
        markEndpoint(endpoint, "failed");
        return false;
    }

    private void finishLog(Long tenant, String dedupKey, String status, int itemCount, String errorSummary) {
        if ("failed".equals(status)) {
            jdbcTemplate.update("UPDATE channel_push_log SET status='failed', attempts=attempts+1, item_count=?,"
                            + " error_summary=?, update_time=NOW() WHERE tenant_id=? AND dedup_key=?",
                    itemCount, errorSummary, tenant, dedupKey);
            return;
        }
        jdbcTemplate.update("UPDATE channel_push_log SET status=?, item_count=?, error_summary=?, update_time=NOW()"
                + " WHERE tenant_id=? AND dedup_key=?", status, itemCount, errorSummary, tenant, dedupKey);
    }

    private void markEndpoint(PushEndpointDO endpoint, String status) {
        jdbcTemplate.update("UPDATE channel_push_endpoint SET last_status=?, last_time=?, lock_version=lock_version+1"
                        + " WHERE id=? AND tenant_id=?", status, LocalDateTime.now(),
                endpoint.getId(), ChannelTenantContext.tenantId());
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long number(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    private static BigDecimal decimal(Object value) {
        return value == null ? null : new BigDecimal(value.toString());
    }

    private static LocalDate date(Object value) {
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDateTime time) {
            return time.toLocalDate();
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        if (value instanceof LocalDate date) {
            return date;
        }
        return null;
    }
}
