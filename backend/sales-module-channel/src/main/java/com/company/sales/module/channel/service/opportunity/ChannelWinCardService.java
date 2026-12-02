package com.company.sales.module.channel.service.opportunity;

import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 商机「拿单作战卡」：赢单把握度、卡点标签、关键决策人、竞争对手。
 *
 * <p>依据 docs/product/二期智能收件箱与交付效能管控方案.md §2.2。
 * 只改这几个售前情报字段，不碰阶段机（阶段仍走 {@code changeStage}）；
 * 写操作要「商机写权限」，读回来的内容由 {@code ChannelPriceMasker} 按售前四权脱敏。
 */
@Service
public class ChannelWinCardService {

    /** 允许的把握度档位（赢单 100 / 丢单 0 由阶段机写入，这里也接受） */
    private static final List<Integer> PROBABILITIES = List.of(0, 20, 50, 80, 95, 100);

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 保存作战卡 */
    @Transactional(rollbackFor = Exception.class)
    public void save(WinCardRequest request) {
        businessGuard.requirePermission("channel:opportunity:update");
        businessGuard.lockOpportunity(request.opportunityId());
        Map<String, Object> current = jdbcTemplate.queryForList(
                        "SELECT stage, win_probability, blocker_tags, decision_maker, competitor_info"
                                + " FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                        request.opportunityId(), ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(OPPORTUNITY_NOT_EXISTS));

        Integer probability = request.winProbability();
        if (probability != null && !PROBABILITIES.contains(probability)) {
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_CONFIGURATION.getCode(), "赢单把握度只能是 20、50、80、95");
        }
        String tags = normalizeTags(request.blockerTags());

        Integer before = (Integer) current.get("win_probability");
        boolean probabilityChanged = probability != null && !probability.equals(before);

        jdbcTemplate.update("UPDATE channel_opportunity SET win_probability=?, blocker_tags=?, decision_maker=?,"
                        + " competitor_info=?, win_probability_changed_time=CASE WHEN ? THEN NOW() ELSE win_probability_changed_time END,"
                        + " lock_version=lock_version+1, updater=? WHERE id=? AND tenant_id=? AND deleted=0",
                probability, tags, trimTo(request.decisionMaker(), 100), trimTo(request.competitorInfo(), 300),
                probabilityChanged, String.valueOf(businessGuard.actor()), request.opportunityId(),
                ChannelTenantContext.tenantId());

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("winProbability", probability);
        Map<String, Object> prev = new LinkedHashMap<>();
        prev.put("winProbability", before);
        businessGuard.record(request.opportunityId(), "opportunity", request.opportunityId(), "win_card",
                prev, after, "更新拿单作战卡");
    }

    /** 读作战卡（供商机详情顶部展示；财务/PM/研发由 PriceMasker 抹除） */
    public WinCard read(Long opportunityId) {
        businessGuard.requireOpportunity(opportunityId, false);
        // 售前情报（把握度 / 卡点 / 竞品 / 决策人）只对售前可见：财务、PM、研发直接调接口也拿不到
        businessGuard.requirePermission("channel:finance:presales");
        Map<String, Object> row = jdbcTemplate.queryForList(
                        "SELECT win_probability, blocker_tags, decision_maker, competitor_info, lost_reason_code"
                                + " FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                        opportunityId, ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(OPPORTUNITY_NOT_EXISTS));
        Integer probability = (Integer) row.get("win_probability");
        // 注意：queryForList 在字段为 NULL 时会给出 [null]，Stream.findFirst() 遇到 null 元素会抛 NPE
        List<LocalDateTime> followUps = jdbcTemplate.queryForList(
                "SELECT last_follow_up_time FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                LocalDateTime.class, opportunityId, ChannelTenantContext.tenantId());
        LocalDateTime lastFollowUp = followUps.isEmpty() ? null : followUps.getFirst();
        return new WinCard(probability, parseTags((String) row.get("blocker_tags")),
                (String) row.get("decision_maker"), (String) row.get("competitor_info"),
                (String) row.get("lost_reason_code"),
                // 红灯口径（7 天未跟进 + 近 7 天下调）在后端统一算，前端直接用，避免两边算法不一致
                redFlag(opportunityId, probability, lastFollowUp));
    }

    /**
     * 红灯判定（满足任一即亮红灯）：
     * 1）把握度 ≥ 50% 的重点商机超过 7 天无新跟进；
     * 2）把握度最近一次下调发生在最近 7 天内（从更高档跌回）。
     */
    public boolean redFlag(Long opportunityId, Integer winProbability, LocalDateTime lastFollowUpTime) {
        if (winProbability == null || winProbability < 50) {
            return false;
        }
        // ① 重点商机超过 7 天没跟进
        if (lastFollowUpTime == null || lastFollowUpTime.isBefore(LocalDateTime.now().minusDays(7))) {
            return true;
        }
        // ② 近 7 天把握度被下调过：作战卡保存时写了 win_card 事件，beforeState 里带原把握度
        List<String> events = jdbcTemplate.queryForList(
                "SELECT before_state FROM channel_event WHERE tenant_id=? AND target_id=? AND action='win_card'"
                        + " AND occurred_time >= ? ORDER BY id DESC LIMIT 1",
                String.class, ChannelTenantContext.tenantId(), opportunityId, LocalDateTime.now().minusDays(7));
        if (events.isEmpty() || events.get(0) == null) {
            return false;
        }
        try {
            var node = cn.hutool.json.JSONUtil.parseObj(events.get(0));
            Integer before = node.getInt("winProbability");
            return before != null && before > winProbability;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static String normalizeTags(List<String> tags) {
        if (tags == null || tags.isEmpty()) {
            return null;
        }
        JSONArray array = new JSONArray();
        for (String tag : tags) {
            String value = trimTo(tag, 60);
            if (value != null && !value.isBlank()) {
                array.add(value);
            }
        }
        return array.isEmpty() ? null : array.toString();
    }

    private static List<String> parseTags(String json) {
        List<String> result = new ArrayList<>();
        if (json == null || !JSONUtil.isTypeJSONArray(json)) {
            return result;
        }
        JSONArray array = JSONUtil.parseArray(json);
        for (Object item : array) {
            result.add(String.valueOf(item));
        }
        return result;
    }

    private static String trimTo(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    /** 作战卡入参 */
    public record WinCardRequest(Long opportunityId, Integer winProbability, List<String> blockerTags,
                                 String decisionMaker, String competitorInfo) {
    }

    /** 作战卡出参 */
    public record WinCard(Integer winProbability, List<String> blockerTags, String decisionMaker,
                          String competitorInfo, String lostReasonCode, boolean redFlag) {
    }
}
