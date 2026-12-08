package com.company.sales.module.channel.service.party;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartyAliasRespVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartyOpportunityRespVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartyOverviewRespVO;
import com.company.sales.module.channel.controller.admin.partyprofile.vo.PartyProfileRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.amount.ChannelAmountSql.CONTRACT_RECEIVED;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.SIGNED;

/**
 * 渠道与客户：一次查出列表上的所有数字（项目数、合同额/已收、还欠、承诺兑现率、最近联系、主要联系人），
 * 以及导入确认过的 Excel 别名。
 *
 * <p>还欠与电信欠款页 byChannel 完全一致；没有 channel:debt:query 权限时钱相关的列为空。
 */
@Service
public class ChannelPartyOverviewService {

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDebtService debtService;
    @Resource private ChannelPartyProfileService profileService;

    public List<PartyOverviewRespVO> overview(String type) {
        businessGuard.requirePermission("channel:party:query");
        // 四期（P-3）：欠款是老板私账口径，与欠款页一致要求 debt:query + finance:secret
        boolean money = businessGuard.hasPermission("channel:debt:query")
                && businessGuard.hasPermission("channel:finance:secret");
        String value = StrUtil.isBlank(type) ? "all" : type.trim();
        Map<Long, BigDecimal> owed = new HashMap<>();
        Map<Long, BigDecimal> fulfill = new HashMap<>();
        Map<Long, Integer> fulfillSample = new HashMap<>();
        if (money) {
            for (DebtSummaryRespVO summary : debtService.byChannel()) {
                owed.put(summary.getChannelPartyId(), summary.getOutstandingAmount());
            }
            for (PartyProfileRespVO profile : profileService.list()) {
                fulfill.put(profile.getChannelPartyId(), profile.getPromiseFulfillRate());
                fulfillSample.put(profile.getChannelPartyId(), profile.getPromiseSampleCount());
            }
        }
        Long tenant = ChannelTenantContext.tenantId();
        // 客户页签按「最终客户角色」列出主体，但合同额/已收/还欠/项目数都是按「主渠道」统计的，
        // 对纯客户没有意义，这里留空让界面显示「—」，避免看起来像这个客户没有业务
        boolean byChannel = !"customer".equals(value);
        List<PartyOverviewRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(SQL + " AND " + businessGuard.partyVisibility("p"),
                tenant, value, value, value, value)) {
            PartyOverviewRespVO vo = new PartyOverviewRespVO();
            vo.setPartyId(((Number) row.get("id")).longValue());
            vo.setName((String) row.get("name"));
            vo.setForm((String) row.get("kind"));
            vo.setAliasCount(intOf(row.get("alias_count")));
            vo.setMainContactName((String) row.get("contact_name"));
            vo.setMainContactPhone((String) row.get("contact_phone"));
            if (!byChannel) {
                result.add(vo);
                continue;
            }
            vo.setProjectCount(intOf(row.get("project_count")));
            vo.setWonCount(intOf(row.get("won_count")));
            vo.setLostCount(intOf(row.get("lost_count")));
            vo.setLastContactDate(toLocalDate(row.get("last_contact")));
            vo.setLastWonDate(toLocalDate(row.get("last_won")));
            if (money) {
                vo.setContractAmount(decimal(row.get("contract_amount")));
                vo.setReceived(decimal(row.get("received")));
                vo.setOwed(owed.getOrDefault(vo.getPartyId(), BigDecimal.ZERO));
                vo.setPromiseFulfillRate(fulfill.get(vo.getPartyId()));
                vo.setPromiseSampleCount(fulfillSample.get(vo.getPartyId()));
            }
            result.add(vo);
        }
        result.sort((a, b) -> {
            BigDecimal left = a.getOwed() == null ? BigDecimal.ZERO : a.getOwed();
            BigDecimal right = b.getOwed() == null ? BigDecimal.ZERO : b.getOwed();
            return right.compareTo(left);
        });
        return result;
    }

    /** 这个主体参与的商机（主渠道 / 回款通道 / 关联角色任一） */
    public List<PartyOpportunityRespVO> opportunities(Long partyId) {
        businessGuard.requirePermission("channel:party:query");
        // 四期（P-3）：欠款是老板私账口径，与欠款页一致要求 debt:query + finance:secret
        boolean money = businessGuard.hasPermission("channel:debt:query")
                && businessGuard.hasPermission("channel:finance:secret");
        Map<Long, BigDecimal> owed = new HashMap<>();
        if (money) {
            for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
                BigDecimal cost = project.getCostGap() == null ? BigDecimal.ZERO : project.getCostGap().max(BigDecimal.ZERO);
                BigDecimal collection = project.getCollectionGap() == null ? BigDecimal.ZERO : project.getCollectionGap().max(BigDecimal.ZERO);
                owed.put(project.getOpportunityId(), cost.add(collection));
            }
        }
        List<PartyOpportunityRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT o.id, o.name, o.stage,"
                + " (SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c WHERE c.opportunity_id=o.id"
                + "   AND c.tenant_id=o.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED + ") contract_amount"
                + " FROM channel_opportunity o"
                + " WHERE o.tenant_id=? AND o.deleted=0 AND (o.primary_channel_party_id=? OR o.collection_party_id=?"
                + "   OR EXISTS (SELECT 1 FROM channel_opportunity_party op WHERE op.opportunity_id=o.id AND op.party_id=?"
                + "     AND op.tenant_id=o.tenant_id AND op.deleted=0)) AND " + businessGuard.visibility("o", false)
                + " ORDER BY o.id DESC",
                ChannelTenantContext.tenantId(), partyId, partyId, partyId)) {
            PartyOpportunityRespVO vo = new PartyOpportunityRespVO();
            vo.setOpportunityId(((Number) row.get("id")).longValue());
            vo.setName((String) row.get("name"));
            vo.setStage((String) row.get("stage"));
            if (money) {
                vo.setContractAmount(decimal(row.get("contract_amount")));
                vo.setOwed(owed.getOrDefault(vo.getOpportunityId(), BigDecimal.ZERO));
            }
            result.add(vo);
        }
        return result;
    }

    /** 导入确认过的 Excel 别名（按主体名称或 party_id 关联） */
    public List<PartyAliasRespVO> aliases(Long partyId) {
        businessGuard.requirePermission("channel:party:query");
        List<PartyAliasRespVO> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT a.id, a.alias, a.canonical_name FROM channel_name_alias a"
                + " WHERE a.tenant_id=? AND a.deleted=0 AND a.kind='party'"
                + " AND (a.party_id=? OR a.canonical_name=(SELECT p.name FROM channel_party p WHERE p.id=? AND p.deleted=0))"
                + " ORDER BY a.id", ChannelTenantContext.tenantId(), partyId, partyId)) {
            PartyAliasRespVO vo = new PartyAliasRespVO();
            vo.setId(((Number) row.get("id")).longValue());
            vo.setAlias((String) row.get("alias"));
            vo.setCanonicalName((String) row.get("canonical_name"));
            result.add(vo);
        }
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteAlias(Long id) {
        businessGuard.requirePermission("channel:party:update");
        jdbcTemplate.update("UPDATE channel_name_alias SET deleted=b'1', updater=? WHERE tenant_id=? AND id=?",
                String.valueOf(businessGuard.actor()), ChannelTenantContext.tenantId(), id);
    }

    /**
     * JDBC 取 DATETIME 列的类型不确定：MySQL 驱动 8+ 返回 LocalDateTime，旧版返回 Timestamp，
     * 直接强转会抛 ClassCastException（渠道页签 500 就是这里）。
     */
    private static LocalDate toLocalDate(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime.toLocalDate();
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().toLocalDate();
        }
        if (value instanceof LocalDate date) {
            return date;
        }
        if (value instanceof java.sql.Date date) {
            return date.toLocalDate();
        }
        return null;
    }

    private static final String SQL = "SELECT p.id, p.name, p.kind,"
            + " (SELECT COUNT(*) FROM channel_name_alias a WHERE a.tenant_id=p.tenant_id AND a.deleted=0"
            + "   AND (a.party_id=p.id OR a.canonical_name=p.name)) alias_count,"
            + " (SELECT COUNT(*) FROM channel_opportunity o WHERE o.tenant_id=p.tenant_id AND o.deleted=0 AND o.primary_channel_party_id=p.id"
            + "   AND o.stage IN ('new','discovery','proposal','quotation','negotiation')) project_count,"
            + " (SELECT COUNT(*) FROM channel_opportunity o WHERE o.tenant_id=p.tenant_id AND o.deleted=0"
            + "   AND o.primary_channel_party_id=p.id AND o.stage='won') won_count,"
            + " (SELECT COUNT(*) FROM channel_opportunity o WHERE o.tenant_id=p.tenant_id AND o.deleted=0"
            + "   AND o.primary_channel_party_id=p.id AND o.stage='lost') lost_count,"
            + " (SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c"
            + "   JOIN channel_opportunity o ON o.id=c.opportunity_id AND o.tenant_id=c.tenant_id AND o.deleted=0"
            + "   WHERE c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED
            + "   AND o.primary_channel_party_id=p.id) contract_amount,"
            + " (SELECT COALESCE(SUM(" + CONTRACT_RECEIVED + "),0) FROM channel_contract c"
            + "   JOIN channel_opportunity o ON o.id=c.opportunity_id AND o.tenant_id=c.tenant_id AND o.deleted=0"
            + "   WHERE c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED
            + "   AND o.primary_channel_party_id=p.id) received,"
            // E-54：最近一次成交 = 这个渠道名下最近一份已签本方合同的签署日（名录摘要要显示「多久没成交」）
            + " (SELECT MAX(c.signed_date) FROM channel_contract c"
            + "   JOIN channel_opportunity o ON o.id=c.opportunity_id AND o.tenant_id=c.tenant_id AND o.deleted=0"
            + "   WHERE c.tenant_id=p.tenant_id AND c.deleted=0 AND c.kind='own' AND " + SIGNED
            + "   AND o.primary_channel_party_id=p.id) last_won,"
            + " (SELECT MAX(f.occurred_time) FROM channel_follow_up f JOIN channel_opportunity o ON o.id=f.opportunity_id AND o.deleted=0"
            + "   WHERE f.tenant_id=p.tenant_id AND f.deleted=0 AND o.primary_channel_party_id=p.id) last_contact,"
            + " (SELECT c2.name FROM channel_party_contact c2 WHERE c2.tenant_id=p.tenant_id AND c2.deleted=0"
            + "   AND c2.party_id=p.id ORDER BY c2.is_primary DESC, c2.id LIMIT 1) contact_name,"
            + " (SELECT c2.phone FROM channel_party_contact c2 WHERE c2.tenant_id=p.tenant_id AND c2.deleted=0"
            + "   AND c2.party_id=p.id ORDER BY c2.is_primary DESC, c2.id LIMIT 1) contact_phone"
            + " FROM channel_party p WHERE p.tenant_id=? AND p.deleted=0"
            + " AND (?='all'"
            + "   OR (?='channel' AND EXISTS (SELECT 1 FROM channel_opportunity o WHERE o.primary_channel_party_id=p.id AND o.tenant_id=p.tenant_id AND o.deleted=0))"
            + "   OR (?='customer' AND EXISTS (SELECT 1 FROM channel_opportunity_party op WHERE op.party_id=p.id AND op.role='end_customer' AND op.tenant_id=p.tenant_id AND op.deleted=0))"
            + "   OR (?='collection' AND EXISTS (SELECT 1 FROM channel_opportunity o WHERE o.collection_party_id=p.id AND o.tenant_id=p.tenant_id AND o.deleted=0)))";

    private static BigDecimal decimal(Object value) {
        return value == null ? BigDecimal.ZERO : (value instanceof BigDecimal b ? b : new BigDecimal(value.toString()));
    }

    private static int intOf(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

}
