package com.company.sales.module.channel.service.reminder;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.risksnooze.RiskSnoozeDO;
import com.company.sales.module.channel.dal.mysql.risksnooze.RiskSnoozeMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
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
 */
@Service
public class ChannelRiskSnoozeService {

    @Resource
    private RiskSnoozeMapper snoozeMapper;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public static String fingerprint(ChannelRiskRespVO risk) {
        return risk.getKind() + "|" + risk.getTargetType() + "|" + risk.getTargetId() + "|" + risk.getDueTime();
    }

    @Transactional(rollbackFor = Exception.class)
    public void snooze(String kind, Long opportunityId, Long channelPartyId, String fingerprint, LocalDate untilDate) {
        businessGuard.requirePermission("channel:task:query");
        if (StrUtil.isBlank(fingerprint)) {
            throw exception(INVALID_CONFIGURATION);
        }
        RiskSnoozeDO existing = snoozeMapper.selectByFingerprint(fingerprint);
        if (existing != null) {
            snoozeMapper.update(null, new LambdaUpdateWrapper<RiskSnoozeDO>()
                    .eq(RiskSnoozeDO::getId, existing.getId()).set(RiskSnoozeDO::getUntilDate, untilDate));
            return;
        }
        snoozeMapper.insert(RiskSnoozeDO.builder().kind(kind).opportunityId(opportunityId).channelPartyId(channelPartyId)
                .fingerprint(fingerprint).untilDate(untilDate).build());
    }

    public List<RiskSnoozeDO> list() {
        businessGuard.requirePermission("channel:task:query");
        return snoozeMapper.selectActive();
    }

    @Transactional(rollbackFor = Exception.class)
    public void resume(Long id) {
        businessGuard.requirePermission("channel:task:query");
        snoozeMapper.deleteById(id);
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
