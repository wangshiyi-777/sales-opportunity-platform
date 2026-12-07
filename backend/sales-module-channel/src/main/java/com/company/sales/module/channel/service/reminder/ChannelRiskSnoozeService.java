package com.company.sales.module.channel.service.reminder;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.risksnooze.RiskSnoozeDO;
import com.company.sales.module.channel.dal.mysql.risksnooze.RiskSnoozeMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.NOT_SNOOZED_BY_ME;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.SNOOZE_NOT_VISIBLE;

/**
 * 待办静默：稍后提醒（3 天 / 7 天 / 到月底）与不再提醒这件事。
 *
 * <p>指纹 = kind|targetType|targetId|dueTime；指纹变了（例如又出现新的逾期）就重新提醒。
 * 指纹由后端生成（见 {@link #fingerprint(ChannelRiskRespVO)}），前端原样回传。
 */
@Service
public class ChannelRiskSnoozeService {

    @Resource
    private RiskSnoozeMapper snoozeMapper;
    @Resource
    private JdbcTemplate jdbcTemplate;
    /** 四期：静默前要用它按商机/渠道算出「这个人的可见风险」，指纹以它为准 */
    @Resource
    @org.springframework.context.annotation.Lazy
    private ChannelReminderService reminderService;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public static String fingerprint(ChannelRiskRespVO risk) {
        return risk.getKind() + "|" + risk.getTargetType() + "|" + risk.getTargetId() + "|" + risk.getDueTime();
    }

    /**
     * 静默一条风险。
     *
     * <p>四期安全修复：原来直接信任调用方传来的 {@code fingerprint}，而指纹格式是
     * {@code kind|targetType|targetId|dueTime}，不含商机编号——
     * 只要传一个自己可见的商机编号 + 别人那条风险的指纹，就能静默别人的提醒。
     * 而且不校验风险类型，总控专属的还款承诺/诉讼时效谁都能关。
     *
     * <p>现在：先按商机（或渠道）把这个人的可见风险算出来，用「风险类型」比对，
     * 命中才用服务端算出的指纹写库；客户端传的指纹只作为提示，不参与落库。
     */
    @Transactional(rollbackFor = Exception.class)
    public void snooze(String kind, Long opportunityId, Long channelPartyId, String fingerprint, LocalDate untilDate) {
        // 静默是写操作，用写权限而不是「查询待办」
        businessGuard.requirePermission("channel:task:update");
        if (StrUtil.isBlank(kind)) {
            throw exception(INVALID_CONFIGURATION);
        }
        // 只允许静默「自己看得见且这个角色能看」的风险类型
        if (!reminderService.canReadRiskKind(kind)) {
            throw exception(INVALID_CONFIGURATION);
        }
        if (opportunityId == null && channelPartyId == null) {
            throw exception(INVALID_CONFIGURATION);
        }
        // 渠道级风险带着商机编号时，仍要确认这单自己看得见
        // 四期（H-2）：静默对全租户生效，只读可见不够，要写权限或本人是这单的交付负责人
        if (opportunityId != null) {
            businessGuard.requireOpportunityWritableOrAssignee(opportunityId);
            requireMyListedRisk(kind, opportunityId);
        } else if (!isPartyDeliverableByMe(channelPartyId)) {
            // 渠道级风险没有商机可校验，只读用户不能替全租户静默。
            // 与商机那档一样只报「无权访问」，以免把「这单有没有风险 / 这家渠道你熟不熟」当成探测口
            throw exception(BUSINESS_ACCESS_DENIED);
        }
        String canonical = resolveFingerprint(kind, opportunityId, channelPartyId);
        String actor = String.valueOf(businessGuard.actor());
        // 唯一键是 (tenant_id, fingerprint)：命中已存在（含被逻辑删除的）行时复活它并改到期日，避免撞唯一约束
        jdbcTemplate.update("INSERT INTO channel_risk_snooze(kind, opportunity_id, channel_party_id, fingerprint, until_date,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE kind=VALUES(kind), opportunity_id=VALUES(opportunity_id),"
                        + " channel_party_id=VALUES(channel_party_id), until_date=VALUES(until_date),"
                        + " deleted=b'0', updater=VALUES(updater), update_time=NOW()",
                kind, opportunityId, channelPartyId, canonical, untilDate, actor, actor, ChannelTenantContext.tenantId());
    }

    /**
     * 四期（H-2）：只能关「自己待办里真的列着」的那一条。
     *
     * <p>提醒按收件人过滤：指派给财务的收款类待办，商务跟单能看见这单、也有写权限，
     * 但那条根本不进他的待办。不比对收件人，就会出现「看不见的提醒被关了、真正的负责人还不知道」。
     * 与恢复（resume）同口径：finish 列出来的那条，这里也一定列得出来。
     */
    private void requireMyListedRisk(String kind, Long opportunityId) {
        java.util.List<ChannelRiskRespVO> all = reminderService.risksForOpportunity(opportunityId, false);
        Long actor = businessGuard.actor();
        boolean seesOthers = businessGuard.hasPermission("channel:finance:secret");
        for (ChannelRiskRespVO risk : all) {
            if (!kind.equals(risk.getKind()) || !java.util.Objects.equals(opportunityId, risk.getOpportunityId())) {
                continue;
            }
            // 有老板权限的人本来就看得见全租户的这类提醒；其他人只能关派给自己的。
            // 收件人为空的（尚未指派到人）不在这里拦，交由后面的可见性与风险命中判定。
            if (seesOthers || risk.getOwnerUserId() == null || java.util.Objects.equals(actor, risk.getOwnerUserId())) {
                return;
            }
        }
        // 回「你没这项待办」，不回显这单有哪些风险
        throw exception(INVALID_REFERENCE);
    }

    /**
     * 渠道级静默的落库校验：这名用户在这家渠道下的商机里，至少有这单的写权限或交付指派。
     *
     * <p>老板私账（还款承诺、诉讼时效）本来就只算给总控，这里再兜一层：只读角色点了也关不掉。
     */
    private boolean isPartyDeliverableByMe(Long channelPartyId) {
        Long tenant = ChannelTenantContext.tenantId();
        Long actor = businessGuard.actor();
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_opportunity op"
                        + " WHERE op.tenant_id=? AND op.deleted=0 AND op.primary_channel_party_id=? AND ("
                        + "EXISTS(SELECT 1 FROM channel_delivery_item di WHERE di.opportunity_id=op.id AND di.tenant_id=op.tenant_id"
                        + " AND di.deleted=0 AND di.assignee_user_id=?) OR "
                        + businessGuard.visibility("op", true) + ")",
                Integer.class, tenant, channelPartyId, actor);
        return count != null && count > 0;
    }

    /**
     * 服务端算出这条风险的指纹：只认「按商机/渠道算出来的、当前可见的」风险。
     *
     * <p>找不到就拒绝——说明这单没风险、或这单不该被这个人看到。
     */
    private String resolveFingerprint(String kind, Long opportunityId, Long channelPartyId) {
        List<ChannelRiskRespVO> risks = opportunityId != null
                ? reminderService.risksForOpportunity(opportunityId)
                : reminderService.visibleRisksIncludingSnoozed();
        for (ChannelRiskRespVO risk : risks) {
            if (!kind.equals(risk.getKind())) {
                continue;
            }
            if (opportunityId != null && !opportunityId.equals(risk.getOpportunityId())) {
                continue;
            }
            if (channelPartyId != null && !channelPartyId.equals(risk.getChannelPartyId())) {
                continue;
            }
            return fingerprint(risk);
        }
        throw exception(INVALID_REFERENCE);
    }

    public List<RiskSnoozeDO> list() {
        businessGuard.requirePermission("channel:task:query");
        return snoozeMapper.selectActive();
    }

    /**
     * 「看已静默的」列表：每条带上它被关掉的那件事是什么。
     *
     * <p>原来只返回类型和日期——满屏「还款承诺到期 · 3 天后恢复」，看不出是哪家渠道、哪一期。
     * 指纹是服务端算的（{@code kind|targetType|targetId|dueTime}），这里反过来找到对应风险，
     * 带上标题与商机/渠道编号，前端就能写清「是哪一件事」。
     * 找不到（情况已经变了）的条目不丢，标成「情况已变」，免得人以为记录没了。
     */
    public List<java.util.Map<String, Object>> listWithTitle() {
        businessGuard.requirePermission("channel:task:query");
        List<RiskSnoozeDO> rows = snoozeMapper.selectActive();
        if (rows.isEmpty()) {
            return List.of();
        }
        java.util.Map<String, ChannelRiskRespVO> byFingerprint = new java.util.HashMap<>();
        for (ChannelRiskRespVO risk : reminderService.visibleRisksIncludingSnoozed()) {
            byFingerprint.putIfAbsent(fingerprint(risk), risk);
        }
        List<java.util.Map<String, Object>> result = new java.util.ArrayList<>(rows.size());
        for (RiskSnoozeDO row : rows) {
            ChannelRiskRespVO risk = byFingerprint.get(row.getFingerprint());
            java.util.Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("id", row.getId());
            item.put("kind", row.getKind());
            item.put("untilDate", row.getUntilDate());
            item.put("opportunityId", risk == null ? row.getOpportunityId() : risk.getOpportunityId());
            item.put("channelPartyId", risk == null ? row.getChannelPartyId() : risk.getChannelPartyId());
            item.put("title", risk == null ? null : risk.getTitle());
            item.put("stale", risk == null);
            result.add(item);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void resume(Long id) {
        businessGuard.requirePermission("channel:task:update");
        Long tenantId = ChannelTenantContext.tenantId();
        RiskSnoozeDO row = jdbcTemplate.query(
                "SELECT id, kind, opportunity_id, channel_party_id, fingerprint FROM channel_risk_snooze"
                        + " WHERE id=? AND tenant_id=? AND deleted=b'0'",
                rs -> rs.next() ? RiskSnoozeDO.builder()
                        .id(rs.getLong("id"))
                        .kind(rs.getString("kind"))
                        .opportunityId(rs.getObject("opportunity_id", Long.class))
                        .channelPartyId(rs.getObject("channel_party_id", Long.class))
                        .fingerprint(rs.getString("fingerprint"))
                        .build() : null,
                id, tenantId);
        if (row == null) {
            throw exception(INVALID_REFERENCE);
        }
        // 四期安全修复：原来只按编号删除，谁都能把别人静默的提醒恢复（或反过来把别人的记录删掉）。
        // 只有总控可以恢复任意一条，其他人只能恢复自己静默的、且这单自己看得见的。
        boolean secret = businessGuard.hasPermission("channel:finance:secret");
        if (!secret) {
            // 先查后删：原来「creator=?」写在 DELETE 里，命中不到就报「引用不存在」，
            // 页面拿不到原因——点「恢复」失败时人以为系统坏了。
            Integer owner = jdbcTemplate.query(
                    "SELECT COUNT(*) FROM channel_risk_snooze WHERE id=? AND tenant_id=? AND creator=?",
                    rs -> rs.next() ? rs.getInt(1) : 0,
                    id, tenantId, String.valueOf(businessGuard.actor()));
            if (owner == null || owner == 0) {
                throw exception(NOT_SNOOZED_BY_ME);
            }
            if (!visibleToMe(row)) {
                throw exception(SNOOZE_NOT_VISIBLE);
            }
        }
        // 物理删除：逻辑删除会让 (tenant_id, fingerprint) 继续占位，导致再静默同一件事时报唯一键冲突
        int deleted = jdbcTemplate.update("DELETE FROM channel_risk_snooze WHERE id=? AND tenant_id=?",
                id, tenantId);
        if (deleted == 0) {
            throw exception(INVALID_REFERENCE);
        }
    }

    /**
     * 这条被静默的风险，现在这个人还看得见吗。
     *
     * <p>「看已静默的」会把整租户的静默都列出来，某条对当前这个人不可见时仍标标题（情况已变）。
     * 恢复是写操作：别人按别的角色建的那条，不该让我把它的静默解掉。
     * 用与静默同一套「服务端算出的可见风险」判断，内外层口径一致。
     */
    private boolean visibleToMe(RiskSnoozeDO row) {
        if (row.getOpportunityId() == null && row.getChannelPartyId() == null) {
            return false;
        }
        List<ChannelRiskRespVO> risks = row.getOpportunityId() != null
                ? reminderService.risksForOpportunity(row.getOpportunityId())
                : reminderService.visibleRisksIncludingSnoozed();
        for (ChannelRiskRespVO risk : risks) {
            if (fingerprint(risk).equals(row.getFingerprint())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 过滤掉静默中的风险（看板和待办页共用）。
     *
     * <p>静默按「谁关的」生效：别人把一条提醒顺延到下周一，不该让这条提醒从我自己的待办里消失。
     * 只有总控（能看老板私账的人）才按全租户的静默算——他本来就是统一调度的那个人。
     */
    public List<ChannelRiskRespVO> filter(List<ChannelRiskRespVO> risks) {
        boolean all = businessGuard.hasPermission("channel:finance:secret");
        String actor = String.valueOf(businessGuard.actor());
        Set<String> muted = snoozeMapper.selectActive().stream()
                .filter(row -> all || actor.equals(row.getCreator()))
                .map(RiskSnoozeDO::getFingerprint).collect(Collectors.toSet());
        if (muted.isEmpty()) {
            return risks;
        }
        return risks.stream().filter(risk -> !muted.contains(fingerprint(risk))).collect(Collectors.toList());
    }

}
