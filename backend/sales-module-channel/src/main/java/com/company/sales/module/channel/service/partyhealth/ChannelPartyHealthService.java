package com.company.sales.module.channel.service.partyhealth;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.partyhealth.vo.PartyHealthRespVO;
import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyProfileRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 渠道健康度（路线图 57）：画像指标合成分数，按日留存快照，下降超阈值预警。
 *
 * <p>加权口径（分项归一化到 0-1）：
 * 平均压价幅度越低越好（权重 0.30）、当前欠款越低越好（0.30）、
 * 承诺兑现率越高越好（0.25）、平均回款周期越短越好（0.15）。
 */
@Service
public class ChannelPartyHealthService {

    private static final BigDecimal CUT_CAP = new BigDecimal("0.30");
    private static final BigDecimal DAYS_CAP = new BigDecimal("180");
    private static final BigDecimal DROP_THRESHOLD = new BigDecimal("10");
    private static final String RULE_VERSION = "v1";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelPartyProfileService profileService;

    public PartyHealthRespVO get(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        // R6-14：健康度由渠道画像（含全量欠款）算得，与画像/欠款页一致需 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        PartyProfileRespVO profile = profileService.get(channelPartyId);
        PartyHealthRespVO vo = compute(profile);
        applyTrend(vo);
        save(vo);
        return vo;
    }

    public List<PartyHealthRespVO> list() {
        businessGuard.requirePermission("channel:debt:query");
        // R6-14：同上，需 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        List<PartyHealthRespVO> result = new ArrayList<>();
        for (PartyProfileRespVO profile : profileService.list()) {
            PartyHealthRespVO vo = compute(profile);
            applyTrend(vo);
            save(vo);
            result.add(vo);
        }
        result.sort(Comparator.comparing(PartyHealthRespVO::getScore, Comparator.nullsLast(Comparator.naturalOrder())));
        return result;
    }

    private PartyHealthRespVO compute(PartyProfileRespVO profile) {
        PartyHealthRespVO vo = new PartyHealthRespVO();
        vo.setChannelPartyId(profile.getChannelPartyId());
        vo.setChannelName(profile.getChannelName());
        vo.setStatDate(LocalDate.now());
        vo.setAvgPriceCut(profile.getAvgPriceCut());
        vo.setCurrentDebt(profile.getCurrentDebt());
        vo.setPromiseFulfillRate(profile.getPromiseFulfillRate());
        vo.setAvgCollectionDays(profile.getAvgCollectionDays());
        vo.setContractAmount(profile.getContractAmount());

        double cutScore = profile.getAvgPriceCut() == null ? 0.5
                : clamp(1 - profile.getAvgPriceCut().doubleValue() / CUT_CAP.doubleValue());
        double debtScore = debtScore(profile);
        double promiseScore = profile.getPromiseFulfillRate() == null ? 0.5
                : clamp(profile.getPromiseFulfillRate().doubleValue());
        double daysScore = profile.getAvgCollectionDays() == null ? 0.5
                : clamp(1 - profile.getAvgCollectionDays() / DAYS_CAP.doubleValue());
        double score = (0.30 * cutScore + 0.30 * debtScore + 0.25 * promiseScore + 0.15 * daysScore) * 100;
        vo.setScore(BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP));
        vo.setLevel(level(score));

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("cutScore", round(cutScore));
        detail.put("debtScore", round(debtScore));
        detail.put("promiseScore", round(promiseScore));
        detail.put("daysScore", round(daysScore));
        detail.put("avgPriceCut", profile.getAvgPriceCut());
        detail.put("currentDebt", profile.getCurrentDebt());
        detail.put("promiseFulfillRate", profile.getPromiseFulfillRate());
        detail.put("avgCollectionDays", profile.getAvgCollectionDays());
        detail.put("contractAmount", profile.getContractAmount());
        vo.setDetail(JsonUtils.toJsonString(detail));
        return vo;
    }

    private static double debtScore(PartyProfileRespVO profile) {
        BigDecimal debt = profile.getCurrentDebt();
        if (debt == null) {
            return 0.5;
        }
        if (debt.signum() <= 0) {
            return 1;
        }
        BigDecimal contract = profile.getContractAmount();
        double base = contract == null ? 0 : contract.doubleValue();
        if (base <= 0) {
            return 0;
        }
        return clamp(1 - debt.doubleValue() / base);
    }

    private void applyTrend(PartyHealthRespVO vo) {
        if (vo.getChannelPartyId() == null) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> previous = jdbcTemplate.queryForList(
                "SELECT stat_date, score FROM channel_party_health WHERE tenant_id=? AND deleted=0"
                        + " AND channel_party_id=? AND stat_date<? ORDER BY stat_date DESC LIMIT 1",
                tenant, vo.getChannelPartyId(), Date.valueOf(vo.getStatDate()));
        if (previous.isEmpty()) {
            vo.setWarn(false);
            return;
        }
        BigDecimal prevScore = decimal(previous.get(0).get("score"));
        Date prevDate = (Date) previous.get(0).get("stat_date");
        vo.setPrevScore(prevScore);
        vo.setPrevStatDate(prevDate == null ? null : prevDate.toLocalDate());
        if (prevScore != null && vo.getScore() != null) {
            BigDecimal trend = vo.getScore().subtract(prevScore);
            vo.setTrend(trend);
            if (trend.compareTo(DROP_THRESHOLD.negate()) <= 0) {
                vo.setWarn(true);
                vo.setLevel("warning");
            }
        }
        if (vo.getWarn() == null) {
            vo.setWarn(false);
        }
    }

    private void save(PartyHealthRespVO vo) {
        if (vo.getChannelPartyId() == null) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        String actor = businessGuard.actor().toString();
        jdbcTemplate.update("INSERT INTO channel_party_health(channel_party_id,stat_date,score,level,detail,audit,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?)"
                        + " ON DUPLICATE KEY UPDATE score=VALUES(score),level=VALUES(level),detail=VALUES(detail),"
                        + "audit=VALUES(audit),updater=VALUES(updater)",
                vo.getChannelPartyId(), Date.valueOf(vo.getStatDate()), vo.getScore(), vo.getLevel(), vo.getDetail(),
                RULE_VERSION, actor, actor, tenant);
    }

    private static String level(double score) {
        if (score >= 85) {
            return "excellent";
        }
        if (score >= 70) {
            return "good";
        }
        if (score >= 55) {
            return "fair";
        }
        return "warning";
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_UP);
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }
}
