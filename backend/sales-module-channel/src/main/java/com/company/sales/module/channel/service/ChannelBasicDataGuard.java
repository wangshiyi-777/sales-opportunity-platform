package com.company.sales.module.channel.service;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.reminderrule.vo.ReminderRuleSaveReqVO;
import com.company.sales.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Component
public class ChannelBasicDataGuard {

    private static final List<String[]> PARTY_REFERENCES = List.of(
            new String[]{"channel_party_contact", "party_id"},
            new String[]{"channel_opportunity", "primary_channel_party_id"},
            new String[]{"channel_opportunity_party", "party_id"},
            new String[]{"channel_quote_version", "channel_party_id"},
            new String[]{"channel_contract", "settlement_channel_party_id"},
            new String[]{"channel_contract_party", "party_id"},
            new String[]{"channel_receivable_plan", "payer_party_id"},
            new String[]{"channel_receipt", "payer_party_id"},
            new String[]{"channel_opportunity", "collection_party_id"},
            new String[]{"channel_collection_fee", "collection_party_id"},
            new String[]{"channel_debt_repayment", "channel_party_id"},
            // 四期（B-14）：原来漏了这几处，删掉主体后会留下指向不存在主体的数据
            new String[]{"channel_invoice", "buyer_party_id"},
            new String[]{"channel_debt_promise", "channel_party_id"},
            new String[]{"channel_retained_profit_entry", "channel_party_id"},
            new String[]{"channel_task", "channel_party_id"},
            new String[]{"channel_collection_log", "channel_party_id"},
            // 主体自身的上级引用：有下级时不能删
            new String[]{"channel_party", "parent_id"});

    private static final List<String[]> CONTACT_REFERENCES = List.of(
            new String[]{"channel_opportunity_party", "contact_id"},
            new String[]{"channel_follow_up", "contact_id"},
            new String[]{"channel_requirement", "confirmed_contact_id"},
            new String[]{"channel_solution_version", "confirmed_contact_id"},
            new String[]{"channel_quote_version", "confirmed_contact_id"},
            new String[]{"channel_contract_party", "contact_id"},
            new String[]{"channel_contract_adjustment", "confirmed_contact_id"},
            new String[]{"channel_change", "requested_contact_id"},
            new String[]{"channel_change", "confirmed_contact_id"},
            new String[]{"channel_acceptance", "confirmed_contact_id"},
            new String[]{"channel_notification_draft", "recipient_contact_id"});

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private AdminUserApi adminUserApi;

    public void validateOwner(Long userId) {
        adminUserApi.validateUser(userId);
    }

    public void lockParty(Long partyId) {
        List<Long> rows = jdbcTemplate.queryForList(
                "SELECT id FROM channel_party WHERE id=? AND tenant_id=? AND deleted=b'0' FOR UPDATE",
                Long.class, partyId, ChannelTenantContext.tenantId());
        if (rows.isEmpty()) {
            throw exception(PARTY_NOT_EXISTS);
        }
    }

    public void assertPartyNotReferenced(Long partyId) {
        assertNoReferences(PARTY_REFERENCES, partyId);
    }

    public void assertContactNotReferenced(Long contactId) {
        assertNoReferences(CONTACT_REFERENCES, contactId);
    }

    public void assertRuleNotReferenced(Long ruleId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM channel_task WHERE rule_id=? AND tenant_id=? AND deleted=b'0'",
                Long.class, ruleId, ChannelTenantContext.tenantId());
        if (count != null && count > 0) {
            throw exception(REMINDER_RULE_REFERENCED);
        }
    }

    public void validateReminderConfiguration(ReminderRuleSaveReqVO request) {
        try {
            List<?> channels = JsonUtils.parseObject(request.getNotifyChannels(), List.class);
            if (channels == null || channels.size() != 1 || !"internal_task".equals(channels.getFirst())) {
                throw exception(INVALID_CONFIGURATION);
            }
            if (request.getParameters() != null && !request.getParameters().isBlank()) {
                Map<?, ?> parameters = JsonUtils.parseObject(request.getParameters(), Map.class);
                if (parameters == null) {
                    throw exception(INVALID_CONFIGURATION);
                }
            } else {
                request.setParameters(null);
            }
        } catch (Exception error) {
            throw exception(INVALID_CONFIGURATION);
        }
    }

    /**
     * 有 deleted 列的表（绝大多数）。少数几张物流意义的关联表没有 deleted 列，
     * 统一按 deleted=b'0' 过滤会直接报 Unknown column，删除校验整条挂掉。
     */
    private static final java.util.concurrent.ConcurrentMap<String, Boolean> SOFT_DELETE_TABLES =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 这张表有没有软删列；查一次缓存起来（表结构不会在运行时变） */
    private boolean hasSoftDelete(String table) {
        return SOFT_DELETE_TABLES.computeIfAbsent(table, name -> {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=?"
                            + " AND column_name='deleted'", Long.class, name);
            return count != null && count > 0;
        });
    }

    private void assertNoReferences(List<String[]> references, Long resourceId) {
        Long tenantId = ChannelTenantContext.tenantId();
        for (String[] reference : references) {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM " + reference[0] + " WHERE " + reference[1]
                            + "=? AND tenant_id=?" + (hasSoftDelete(reference[0]) ? " AND deleted=b'0'" : ""),
                    Long.class, resourceId, tenantId);
            if (count != null && count > 0) {
                throw exception(RECORD_REFERENCED);
            }
        }
    }
}
