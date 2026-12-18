package com.company.sales.module.channel.service.push;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import com.company.sales.module.channel.dal.dataobject.push.PushRoleGroupDO;
import com.company.sales.module.channel.dal.mysql.push.PushRoleGroupMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 角色群零金额推送（十期 Batch 2）。
 *
 * <p>按 7 个标准角色各配一个群 Webhook，把该角色所有成员当日待办按 taskId 并集去重后，
 * 汇总成一条零金额群消息（只有「分组标题 N 件 / 涉及项目 M 个 / 站内链接」）。
 *
 * <p>铁律：正文严禁出现项目名、金额、渠道名、客户电话与 Emoji；
 * 群消息推人不推事，明细只在站内看。
 */
@Service
@Slf4j
public class ChannelPushRoleGroupService {

    /** 7 个标准角色码（与库中真实角色逐字一致，绝不臆造） */
    static final Set<String> ROLES = Set.of("channel_boss", "channel_sales_mgr", "channel_sales",
            "channel_pm", "channel_impl", "channel_dev", "channel_finance");

    /** 角色码 → 群标题用的中文名 */
    static final Map<String, String> ROLE_LABELS = Map.of(
            "channel_boss", "老板 / 总控",
            "channel_sales_mgr", "商务主管",
            "channel_sales", "商务跟单",
            "channel_pm", "交付 PM",
            "channel_impl", "现场实施",
            "channel_dev", "研发",
            "channel_finance", "财务");

    private static final int MAX_ATTEMPTS = 3;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private PushRoleGroupMapper roleGroupMapper;
    @Resource
    private ChannelPushDigestService digestService;
    @Resource
    private ChannelPushSender sender;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 全部角色群配置（Webhook / 密钥打码回显） */
    public List<PushRoleGroupDO> list() {
        List<PushRoleGroupDO> masked = new ArrayList<>();
        for (PushRoleGroupDO group : roleGroupMapper.selectAllOrdered()) {
            masked.add(maskView(group));
        }
        return masked;
    }

    /** 保存某个角色的群推送；打码值回传表示不修改该字段，走 lock_version 乐观锁。 */
    @Transactional(rollbackFor = Exception.class)
    public PushRoleGroupDO save(PushRoleGroupDO request) {
        String roleCode = StrUtil.trimToNull(request.getRoleCode());
        if (roleCode == null || !ROLES.contains(roleCode)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "角色码只能是 7 个标准角色之一");
        }
        String platform = StrUtil.trimToNull(request.getPlatform());
        if (platform == null || !ChannelPushEndpointService.PLATFORMS.contains(platform)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "推送平台只能是企微、飞书或钉钉");
        }
        PushRoleGroupDO current = roleGroupMapper.selectByRoleAndPlatform(roleCode, platform);
        String webhook = StrUtil.trimToNull(request.getWebhookUrl());
        if (webhook != null && webhook.contains("...")) {
            webhook = null;
        }
        String secret = StrUtil.trimToNull(request.getSignSecret());
        if (secret != null && secret.contains("...")) {
            secret = null;
        }
        if (webhook != null && !sender.allowedHost(webhook)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "Webhook 必须是 https 且主机在白名单内");
        }
        if (current == null) {
            if (webhook == null) {
                throw new com.company.sales.framework.common.exception.ServiceException(
                        INVALID_CONFIGURATION.getCode(), "请填写 Webhook 地址");
            }
            PushRoleGroupDO created = PushRoleGroupDO.builder()
                    .roleCode(roleCode).platform(platform)
                    .webhookUrl(webhook).signSecret(secret)
                    .enabled(request.getEnabled() == null || request.getEnabled())
                    .lockVersion(0).build();
            roleGroupMapper.insert(created);
            return maskView(roleGroupMapper.selectById(created.getId()));
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        PushRoleGroupDO update = PushRoleGroupDO.builder()
                .id(current.getId())
                .enabled(request.getEnabled() == null ? current.getEnabled() : request.getEnabled())
                .lockVersion(expected + 1).build();
        if (webhook != null) {
            update.setWebhookUrl(webhook);
        }
        if (secret != null) {
            update.setSignSecret(secret);
        }
        if (roleGroupMapper.updateById(update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        return maskView(roleGroupMapper.selectById(current.getId()));
    }

    /** 发一条不含业务数据的测试消息，验证群 Webhook 是否通。 */
    public String test(Long id) {
        PushRoleGroupDO group = roleGroupMapper.selectById(id);
        if (group == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "角色群配置不存在");
        }
        ChannelPushSender.SendResult result = sender.send(endpointOf(group),
                "【推送测试】\n这是一条测试消息，不含任何业务数据。收到即表示群推送配置可用。");
        return result.ok() ? "已发送" : result.message();
    }

    /** 删除某个角色的群推送配置（软删）。 */
    public void delete(Long id) {
        if (roleGroupMapper.selectById(id) == null) {
            throw exception(INVALID_REFERENCE);
        }
        if (roleGroupMapper.deleteById(id) != 1) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /**
     * 把每个启用角色群的当日待办汇总成一条零金额群消息推出去（挂在每日简报末尾）。
     *
     * <p>每个群独立 try/catch，当日去重走 channel_push_log（dedup_key = group:{id}:{yyyyMMdd}）。
     *
     * @return 实际推送成功的群数
     */
    public int pushAll() {
        List<PushRoleGroupDO> groups;
        try {
            groups = roleGroupMapper.selectEnabled();
        } catch (RuntimeException error) {
            log.warn("[pushAll][读取角色群端点失败：{}]", error.getMessage());
            return 0;
        }
        int pushed = 0;
        for (PushRoleGroupDO group : groups) {
            try {
                if (pushOne(group)) {
                    pushed++;
                }
            } catch (RuntimeException error) {
                log.warn("[pushAll][角色群 {} 推送异常：{}]", group.getId(), error.getMessage());
            }
        }
        return pushed;
    }

    /** 单群推送：INSERT IGNORE 防当日重推，失败 attempts+1 且仅在 attempts 小于 3 时重试。 */
    private boolean pushOne(PushRoleGroupDO group) {
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate today = LocalDate.now();
        String dedupKey = dedupKey(group.getId(), today);
        int inserted = jdbcTemplate.update("INSERT IGNORE INTO channel_push_log(endpoint_id, user_id, dedup_key, status,"
                        + " attempts, item_count, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,'sending',0,0,'system','system',?)",
                group.getId(), 0L, dedupKey, tenant);
        if (inserted == 0) {
            Map<String, Object> existing = jdbcTemplate.queryForList(
                            "SELECT status, attempts FROM channel_push_log WHERE tenant_id=? AND dedup_key=?",
                            tenant, dedupKey)
                    .stream().findFirst().orElse(null);
            if (existing == null || !"failed".equals(str(existing.get("status")))) {
                return false;
            }
            Long attempts = number(existing.get("attempts"));
            if (attempts != null && attempts >= MAX_ATTEMPTS) {
                return false;
            }
        }
        Aggregate aggregate = aggregateForRole(group.getRoleCode());
        if (aggregate.total == 0) {
            finishLog(tenant, dedupKey, "sent", 0, "当日没有要提醒的待办");
            return false;
        }
        String text = renderGroupText(ROLE_LABELS.getOrDefault(group.getRoleCode(), group.getRoleCode()),
                today, aggregate);
        ChannelPushSender.SendResult result = sender.send(endpointOf(group), text);
        if (result.ok()) {
            finishLog(tenant, dedupKey, "sent", aggregate.total, null);
            markGroup(group, "sent");
            return true;
        }
        finishLog(tenant, dedupKey, "failed", aggregate.total, StrUtil.maxLength(result.message(), 480));
        markGroup(group, "failed");
        return false;
    }

    /** 把该角色所有成员的当日摘要按 taskId 并集去重后汇总。 */
    Aggregate aggregateForRole(String roleCode) {
        Aggregate aggregate = new Aggregate();
        for (Long userId : userIdsOfRole(roleCode)) {
            ChannelPushDigestService.DigestResult digest;
            try {
                digest = digestService.digestFor(userId);
            } catch (RuntimeException error) {
                continue;
            }
            for (ChannelPushDigestService.DigestGroup group : digest.groups()) {
                Set<Long> seen = aggregate.taskIds.computeIfAbsent(group.title(), key -> new LinkedHashSet<>());
                for (ChannelPushDigestService.DigestItem item : group.items()) {
                    Long taskId = item.taskId();
                    if (taskId == null || !seen.add(taskId)) {
                        continue;
                    }
                    aggregate.counts.merge(group.title(), 1, Integer::sum);
                    if (item.opportunityId() != null) {
                        aggregate.opportunityIds.add(item.opportunityId());
                    }
                    aggregate.total++;
                }
            }
        }
        return aggregate;
    }

    /** 某角色下本租户有效用户编号。 */
    private List<Long> userIdsOfRole(String roleCode) {
        return jdbcTemplate.queryForList("SELECT u.id FROM system_users u"
                        + " JOIN system_user_role ur ON ur.user_id=u.id AND ur.tenant_id=u.tenant_id AND ur.deleted=0"
                        + " JOIN system_role r ON r.id=ur.role_id AND r.tenant_id=u.tenant_id AND r.deleted=0"
                        + " WHERE u.tenant_id=? AND u.deleted=0 AND u.status=0 AND r.status=0 AND r.code=?"
                        + " ORDER BY u.id",
                Long.class, ChannelTenantContext.tenantId(), roleCode);
    }

    /**
     * 拼群消息正文：零金额、零渠道名、零客户电话、零项目名、零 Emoji。
     *
     * <p>只有「角色群 · 经营风险提醒（日期）」「共 N 件」「分组标题 N 件」「涉及项目 M 个」「站内链接」。
     */
    static String renderGroupText(String roleLabel, LocalDate date, Aggregate aggregate) {
        StringBuilder sb = new StringBuilder();
        sb.append(roleLabel).append("群 · 经营风险提醒（").append(date).append("）\n");
        if (aggregate.total == 0) {
            sb.append("今天没有要提醒的待办。");
            return sb.toString();
        }
        sb.append("共 ").append(aggregate.total).append(" 件\n");
        for (Map.Entry<String, Integer> entry : aggregate.counts.entrySet()) {
            sb.append("\n").append(entry.getKey()).append(" ").append(entry.getValue()).append(" 件\n");
        }
        sb.append("\n涉及项目 ").append(aggregate.opportunityIds.size()).append(" 个");
        sb.append("\n打开工作台：").append(ChannelPushDigestService.link());
        return sb.toString();
    }

    /** 当日去重键：group:{groupId}:{yyyyMMdd} */
    static String dedupKey(Long groupId, LocalDate date) {
        return "group:" + groupId + ":" + date.format(DateTimeFormatter.BASIC_ISO_DATE);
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

    private void markGroup(PushRoleGroupDO group, String status) {
        jdbcTemplate.update("UPDATE channel_push_role_group SET last_status=?, last_time=?, lock_version=lock_version+1"
                        + " WHERE id=? AND tenant_id=?", status, LocalDateTime.now(),
                group.getId(), ChannelTenantContext.tenantId());
    }

    /** 打码：只留主机名 + 末尾 4 位，密钥一律以「...」回显。 */
    static PushRoleGroupDO maskView(PushRoleGroupDO source) {
        if (source == null) {
            return null;
        }
        PushRoleGroupDO view = PushRoleGroupDO.builder()
                .id(source.getId()).roleCode(source.getRoleCode()).platform(source.getPlatform())
                .enabled(source.getEnabled()).lastStatus(source.getLastStatus())
                .lastTime(source.getLastTime()).lockVersion(source.getLockVersion())
                .webhookUrl(ChannelPushEndpointService.maskWebhook(source.getWebhookUrl()))
                .signSecret(StrUtil.isBlank(source.getSignSecret()) ? null : "...")
                .build();
        view.setCreateTime(source.getCreateTime());
        view.setUpdateTime(source.getUpdateTime());
        return view;
    }

    /** 复用推送端点结构，交给同一个发送器（含 https + 主机白名单判定）。 */
    private static PushEndpointDO endpointOf(PushRoleGroupDO group) {
        return PushEndpointDO.builder()
                .id(group.getId())
                .platform(group.getPlatform())
                .webhookUrl(group.getWebhookUrl())
                .signSecret(group.getSignSecret())
                .build();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static Long number(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }

    /** 汇总：分组标题 → 条数、分组标题 → 已计 taskId、涉及项目编号集合、总条数。 */
    static final class Aggregate {
        final Map<String, Integer> counts = new LinkedHashMap<>();
        final Map<String, Set<Long>> taskIds = new LinkedHashMap<>();
        final Set<Long> opportunityIds = new LinkedHashSet<>();
        int total;
    }
}
