package com.company.sales.module.channel.service.negotiation;

import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationReplyReqVO;
import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationReplyRespVO;
import com.company.sales.module.channel.controller.admin.negotiation.vo.NegotiationStartRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 谈判陪练（路线图 58）：按渠道画像扮演对接人，并给出规则化策略提示。
 *
 * <p>不调用外部 AI：开场白与策略提示均由渠道画像指标（平均压价、当前欠款、承诺兑现率、回款周期）规则生成。
 */
@Service
public class ChannelNegotiationRoleplayService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public NegotiationStartRespVO start(Long channelPartyId) {
        businessGuard.requirePermission("channel:debt:query");
        if (channelPartyId == null) {
            throw exception(INVALID_REFERENCE);
        }
        Profile profile = loadProfile(channelPartyId);
        NegotiationStartRespVO vo = new NegotiationStartRespVO();
        vo.setChannelPartyId(channelPartyId);
        vo.setChannelName(profile.channelName);
        vo.setAvgPriceCut(profile.avgPriceCut);
        vo.setCurrentDebt(profile.currentDebt);
        vo.setPromiseFulfillRate(profile.promiseFulfillRate);
        vo.setAvgCollectionDays(profile.avgCollectionDays);
        vo.setPersona(persona(profile));
        vo.setOpeningLine(openingLine(profile));
        vo.setTips(tips(profile));
        return vo;
    }

    public NegotiationReplyRespVO reply(NegotiationReplyReqVO request) {
        businessGuard.requirePermission("channel:debt:query");
        String message = request.getMessage() == null ? "" : request.getMessage();
        NegotiationReplyRespVO vo = new NegotiationReplyRespVO();
        List<String> tips = new ArrayList<>();

        if (containsAny(message, "分期", "分批", "缓一缓", "再等等", "下个月")) {
            vo.setStrategy("分期拖延");
            vo.setHint("对方想用时间换空间，先把模糊的口头承诺变成明确的分期与首付款。");
            tips.add("先要一笔诚意首付款，再谈剩余分期；");
            tips.add("把「下个月」改成具体日期和金额；");
            tips.add("书面或消息留痕确认，避免又变成新的口头承诺。");
        } else if (containsAny(message, "没钱", "困难", "紧张", "资金")) {
            vo.setStrategy("资金困难");
            vo.setHint("强调理解困难，但把还款动作与可执行资源绑定，避免继续挂账。");
            tips.add("提出以项目抵债或抵扣后续合作款；");
            tips.add("要求对方给出一个能落地的资金来源和时间点；");
            tips.add("同步更新还款承诺记录，便于后续兑现率统计。");
        } else if (containsAny(message, "承诺", "保证", "一定", "放心")) {
            vo.setStrategy("口头承诺");
            vo.setHint("口头保证价值有限，务必落到书面与具体时间。");
            tips.add("要求写明金额、日期、责任人和违约后果；");
            tips.add("留下书面/聊天记录，作为诉讼时效中断依据；");
            tips.add("把承诺登记到系统，下次自动核对兑现率。");
        } else if (containsAny(message, "价格", "压价", "成本", "报价", "便宜")) {
            vo.setStrategy("价格谈判");
            vo.setHint("用历史压价数据与合作底线回应，不轻易在成本线以下让步。");
            tips.add("引用该渠道历史平均压价幅度说明当前报价已合理；");
            tips.add("把让步与合同额、回款条件或后续项目量绑定；");
            tips.add("守住成本价下限，必要时用报价建议区间支撑。");
        } else if (containsAny(message, "起诉", "诉讼", "法律", "律师", "打官司")) {
            vo.setStrategy("法律施压");
            vo.setHint("法律手段是底牌，先确认证据与时效，再决定是否升级。");
            tips.add("核对欠款产生日与诉讼时效，确认是否临近；");
            tips.add("整理价格凭证、对账单、还款承诺等证据链；");
            tips.add("先发书面催款函，保留送达凭证再考虑诉讼。");
        } else if (containsAny(message, "合作", "以后", "长期", "大项目")) {
            vo.setStrategy("以合作换回款");
            vo.setHint("用未来合作空间交换当前回款，但不要承诺无法兑现的条件。");
            tips.add("把回款进度与后续项目支持挂钩；");
            tips.add("明确「先清旧账再谈新单」的先后顺序；");
            tips.add("避免用降价换回款，防止侵蚀留存利润。");
        } else {
            vo.setStrategy("通用应对");
            vo.setHint("对方表态不明确时，用封闭式问题逼出具体金额与时间。");
            tips.add("追问：具体哪天、多少钱、谁来办；");
            tips.add("把本次沟通结果登记为跟进记录与待办；");
            tips.add("约定下一次跟进时间，形成持续压力。");
        }
        vo.setTips(tips);
        return vo;
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private String persona(Profile profile) {
        StringBuilder builder = new StringBuilder();
        builder.append("你现在扮演「").append(profile.channelName == null ? "渠道对接人" : profile.channelName)
                .append("」的负责人，与我们对账谈判。");
        if (profile.avgPriceCut != null) {
            builder.append("你历史上平均压价约 ")
                    .append(percent(profile.avgPriceCut)).append("，习惯在价格上施压。");
        }
        if (profile.currentDebt != null && profile.currentDebt.signum() > 0) {
            builder.append("目前你方欠款约 ").append(profile.currentDebt.stripTrailingZeros().toPlainString())
                    .append(" 元。");
        }
        if (profile.promiseFulfillRate != null) {
            builder.append("你的承诺兑现率约 ").append(percent(profile.promiseFulfillRate))
                    .append(profile.promiseFulfillRate.compareTo(new BigDecimal("0.6")) < 0 ? "，口头承诺多、兑现少。" : "，承诺相对可靠。");
        }
        if (profile.avgCollectionDays != null) {
            builder.append("平均回款周期约 ").append(profile.avgCollectionDays).append(" 天。");
        }
        return builder.toString();
    }

    private String openingLine(Profile profile) {
        if (profile.currentDebt != null && profile.currentDebt.signum() > 0) {
            return "最近资金确实紧张，你那边再宽限宽限，钱我们肯定给，就是时间上能不能再缓一缓？";
        }
        if (profile.avgPriceCut != null && profile.avgPriceCut.compareTo(new BigDecimal("0.15")) >= 0) {
            return "你们这个报价还是偏高，隔壁给的价格比你们低不少，能不能再让一让？";
        }
        return "合作我们是认的，就是有些细节还得再谈谈，你先说说你的想法？";
    }

    private List<String> tips(Profile profile) {
        List<String> tips = new ArrayList<>();
        if (profile.currentDebt != null && profile.currentDebt.signum() > 0) {
            tips.add("开场先确认欠款金额与账龄，避免被带偏话题；");
            tips.add("要求给出具体还款日期与金额，并登记为还款承诺。");
        }
        if (profile.promiseFulfillRate != null && profile.promiseFulfillRate.compareTo(new BigDecimal("0.6")) < 0) {
            tips.add("该渠道历史承诺兑现率偏低，本次务必落到书面确认；");
        }
        if (profile.avgPriceCut != null && profile.avgPriceCut.compareTo(new BigDecimal("0.15")) >= 0) {
            tips.add("该渠道压价幅度较大，守住成本价下限，不轻易让步。");
        }
        if (tips.isEmpty()) {
            tips.add("先摸清对方真实诉求，再决定让步与交换条件。");
        }
        return tips;
    }

    private static String percent(BigDecimal value) {
        return value.multiply(BigDecimal.valueOf(100)).setScale(1, RoundingMode.HALF_UP) + "%";
    }

    private Profile loadProfile(Long channelPartyId) {
        Profile profile = new Profile();
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> parties = jdbcTemplate.queryForList(
                "SELECT name FROM channel_party WHERE id=? AND tenant_id=? AND deleted=0", channelPartyId, tenant);
        profile.channelName = parties.isEmpty() ? null : (String) parties.get(0).get("name");
        List<Map<String, Object>> profiles = jdbcTemplate.queryForList(
                "SELECT avg_price_cut, avg_collection_days, current_debt, promise_fulfill_rate FROM channel_party_profile"
                        + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=? ORDER BY stat_date DESC, months DESC LIMIT 1",
                tenant, channelPartyId);
        if (!profiles.isEmpty()) {
            Map<String, Object> row = profiles.get(0);
            profile.avgPriceCut = decimal(row.get("avg_price_cut"));
            profile.avgCollectionDays = row.get("avg_collection_days") == null ? null
                    : ((Number) row.get("avg_collection_days")).intValue();
            profile.currentDebt = decimal(row.get("current_debt"));
            profile.promiseFulfillRate = decimal(row.get("promise_fulfill_rate"));
        }
        return profile;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }

    private static class Profile {
        String channelName;
        BigDecimal avgPriceCut;
        Integer avgCollectionDays;
        BigDecimal currentDebt;
        BigDecimal promiseFulfillRate;
    }
}
