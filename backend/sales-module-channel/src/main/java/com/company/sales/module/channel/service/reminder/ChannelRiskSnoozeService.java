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
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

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
    @Resource
    private ChannelBusinessGuard businessGuard;

    public static String fingerprint(ChannelRiskRespVO risk) {
        return risk.getKind() + "|" + risk.getTargetType() + "|" + risk.getTargetId() + "|" + risk.getDueTime();
    }

    @Transactional(rollbackFor = Exception.class)
    public void snooze(String kind, Long opportunityId, Long channelPartyId, String fingerprint, LocalDate untilDate) {
        // 静默是写操作，用写权限而不是「查询待办」
        businessGuard.requirePermission("channel:task:update");
        if (StrUtil.isBlank(fingerprint)) {
            throw exception(INVALID_CONFIGURATION);
        }
        String actor = String.valueOf(businessGuard.actor());
        // 唯一键是 (tenant_id, fingerprint)：命中已存在（含被逻辑删除的）行时复活它并改到期日，避免撞唯一约束
        jdbcTemplate.update("INSERT INTO channel_risk_snooze(kind, opportunity_id, channel_party_id, fingerprint, until_date,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE kind=VALUES(kind), opportunity_id=VALUES(opportunity_id),"
                        + " channel_party_id=VALUES(channel_party_id), until_date=VALUES(until_date),"
                        + " deleted=b'0', updater=VALUES(updater), update_time=NOW()",
                kind, opportunityId, channelPartyId, fingerprint, untilDate, actor, actor, ChannelTenantContext.tenantId());
    }

    public List<RiskSnoozeDO> list() {
        businessGuard.requirePermission("channel:task:query");
        return snoozeMapper.selectActive();
    }

    @Transactional(rollbackFor = Exception.class)
    public void resume(Long id) {
        businessGuard.requirePermission("channel:task:update");
        // 物理删除：逻辑删除会让 (tenant_id, fingerprint) 继续占位，导致再静默同一件事时报唯一键冲突
        jdbcTemplate.update("DELETE FROM channel_risk_snooze WHERE id=? AND tenant_id=?",
                id, ChannelTenantContext.tenantId());
    }

    /** 过滤掉静默中的风险（看板和待办页共用） */
    public List<ChannelRiskRespVO> filter(List<ChannelRiskRespVO> risks) {
        Set<String> muted = snoozeMapper.selectActive().stream()
                .map(RiskSnoozeDO::getFingerprint).collect(Collectors.toSet());
        if (muted.isEmpty()) {
            return risks;
        }
        return risks.stream().filter(risk -> !muted.contains(fingerprint(risk))).collect(Collectors.toList());
    }

}
