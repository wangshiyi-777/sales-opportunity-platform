package com.company.sales.module.channel.service.similarproject;

import com.company.sales.module.channel.controller.admin.similarproject.vo.SimilarProjectRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;
import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;

/**
 * 相似项目参考（路线图 55）：按名称分词与同一主渠道，找历史相似商机。
 *
 * <p>相似度简化处理：同一 primary_channel_party_id，或名称包含目标商机名称的关键词（分词 + 中文二元组）。
 */
@Service
public class ChannelSimilarProjectService {

    private static final int MAX_RESULT = 20;
    private static final int MAX_TOKENS = 10;

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<SimilarProjectRespVO> list(Long opportunityId) {
        businessGuard.requirePermission("channel:finance:presales");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();

        List<Map<String, Object>> targets = jdbcTemplate.queryForList(
                "SELECT op.id, op.name, op.primary_channel_party_id FROM channel_opportunity op"
                        + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", opportunityId, tenant);
        if (targets.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        String name = (String) targets.get(0).get("name");
        Long channelPartyId = targets.get(0).get("primary_channel_party_id") == null ? null
                : ((Number) targets.get(0).get("primary_channel_party_id")).longValue();
        List<String> tokens = tokens(name);

        StringBuilder sql = new StringBuilder("SELECT op.id, op.name, op.stage, op.cost_price, op.agreed_price, op.closed_time,"
                + " op.primary_channel_party_id,"
                + " (SELECT p.name FROM channel_party p WHERE p.id=op.primary_channel_party_id AND p.tenant_id=op.tenant_id) AS channel_name,"
                + " (SELECT SUM(" + EFFECTIVE_AMOUNT + ") FROM channel_contract c WHERE c.opportunity_id=op.id"
                + "   AND c.tenant_id=op.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") AS contract_amount,"
                + " CASE WHEN op.primary_channel_party_id=? THEN 1 ELSE 0 END AS same_channel"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND op.id<>? AND (");
        List<Object> args = new ArrayList<>();
        args.add(channelPartyId == null ? -1L : channelPartyId);
        args.add(tenant);
        args.add(opportunityId);
        if (channelPartyId != null) {
            sql.append("op.primary_channel_party_id=?");
            args.add(channelPartyId);
        } else {
            sql.append("1=0");
        }
        for (String token : tokens) {
            sql.append(" OR op.name LIKE ?");
            args.add("%" + token + "%");
        }
        // 只给「当前账号看得见」的商机：以前这里只按租户过滤，别人的单也会出现在「相似项目」里
        sql.append(") AND ").append(businessGuard.visibility("op", false));
        sql.append(" ORDER BY same_channel DESC, op.closed_time IS NULL, op.closed_time DESC, op.id DESC LIMIT ").append(MAX_RESULT);

        List<SimilarProjectRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            SimilarProjectRespVO vo = new SimilarProjectRespVO();
            vo.setOpportunityId(((Number) row.get("id")).longValue());
            vo.setName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            vo.setChannelPartyId(row.get("primary_channel_party_id") == null ? null
                    : ((Number) row.get("primary_channel_party_id")).longValue());
            vo.setChannelName((String) row.get("channel_name"));
            vo.setContractAmount(decimal(row.get("contract_amount")));
            vo.setCostPrice(decimal(row.get("cost_price")));
            vo.setAgreedPrice(decimal(row.get("agreed_price")));
            Timestamp closed = row.get("closed_time") instanceof java.time.LocalDateTime ldt ? Timestamp.valueOf(ldt) : (Timestamp) row.get("closed_time");
            vo.setClosedTime(closed == null ? null : closed.toLocalDateTime());
            boolean sameChannel = ((Number) row.get("same_channel")).intValue() == 1;
            vo.setSameChannel(sameChannel);
            int matched = countMatched(name, tokens);
            vo.setMatchedTokens(matched);
            vo.setMatchReason(buildReason(sameChannel, matched));
            result.add(priceMasker.mask(vo));
        }
        return result;
    }

    private static String buildReason(boolean sameChannel, int matched) {
        List<String> reasons = new ArrayList<>();
        if (sameChannel) {
            reasons.add("同一渠道");
        }
        if (matched > 0) {
            reasons.add("名称命中 " + matched + " 个关键词");
        }
        return reasons.isEmpty() ? "历史项目" : String.join("、", reasons);
    }

    private static int countMatched(String name, List<String> tokens) {
        if (name == null) {
            return 0;
        }
        int matched = 0;
        for (String token : tokens) {
            if (name.contains(token)) {
                matched++;
            }
        }
        return matched;
    }

    /** 名称分词：按分隔符切分，并对中文补二元组，提升模糊匹配命中率。 */
    private static List<String> tokens(String name) {
        if (name == null || name.isBlank()) {
            return List.of();
        }
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : name.split("[\\s、，,;；:：/\\\\|\\-_（）()\\[\\]【】]+")) {
            if (part.length() >= 2 && tokens.size() < MAX_TOKENS) {
                tokens.add(part);
            }
        }
        String compact = name.replaceAll("[\\s、，,;；:：/\\\\|\\-_（）()\\[\\]【】]+", "");
        for (int i = 0; i + 2 <= compact.length() && tokens.size() < MAX_TOKENS; i++) {
            tokens.add(compact.substring(i, i + 2));
        }
        return new ArrayList<>(tokens);
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal bd ? bd : new BigDecimal(value.toString());
    }
}
