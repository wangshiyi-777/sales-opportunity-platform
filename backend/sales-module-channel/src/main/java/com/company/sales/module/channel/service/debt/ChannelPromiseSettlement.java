package com.company.sales.module.channel.service.debt;

import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 还款自动兑现承诺（28）：登记渠道还款时，按承诺日期从早到晚冲抵该渠道未兑现的承诺，
 * 记入 channel_debt_promise_repayment；删除还款时按关联原路退回。
 * 这样「还款承诺到期」提醒在电信还了钱之后自动消失，兑现率也不用手工维护。
 *
 * <p>没写金额的承诺（只说某天前还）：该日期前后有任何还款即视为兑现，不占用还款金额。
 */
@Component
public class ChannelPromiseSettlement {

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 在登记还款的同一事务里调用 */
    public void apply(Long repaymentId, Long channelPartyId, BigDecimal amount, LocalDate repaidDate, String actor) {
        if (channelPartyId == null || amount == null || amount.signum() <= 0) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> promises = jdbcTemplate.queryForList("SELECT id, amount, fulfilled_amount FROM channel_debt_promise"
                + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=? AND status IN ('open','partial')"
                + " ORDER BY promised_date, id FOR UPDATE", tenant, channelPartyId);
        BigDecimal left = amount;
        for (Map<String, Object> promise : promises) {
            Long promiseId = ((Number) promise.get("id")).longValue();
            BigDecimal promised = (BigDecimal) promise.get("amount");
            if (promised == null) {
                link(promiseId, repaymentId, BigDecimal.ZERO, actor, tenant);
                jdbcTemplate.update("UPDATE channel_debt_promise SET status='fulfilled', fulfilled_date=?, updater=?"
                        + " WHERE id=? AND tenant_id=?", Date.valueOf(repaidDate), actor, promiseId, tenant);
                continue;
            }
            if (left.signum() <= 0) {
                break;
            }
            BigDecimal fulfilled = promise.get("fulfilled_amount") == null ? BigDecimal.ZERO : (BigDecimal) promise.get("fulfilled_amount");
            BigDecimal need = promised.subtract(fulfilled);
            if (need.signum() <= 0) {
                continue;
            }
            BigDecimal take = need.min(left);
            left = left.subtract(take);
            BigDecimal after = fulfilled.add(take);
            boolean done = after.compareTo(promised) >= 0;
            link(promiseId, repaymentId, take, actor, tenant);
            jdbcTemplate.update("UPDATE channel_debt_promise SET fulfilled_amount=?, status=?, fulfilled_date=?, updater=?"
                            + " WHERE id=? AND tenant_id=?", after, done ? "fulfilled" : "partial",
                    done ? Date.valueOf(repaidDate) : null, actor, promiseId, tenant);
        }
    }

    /** 删除还款时调用：把这笔还款冲抵的承诺金额退回 */
    public void revert(Long repaymentId, String actor) {
        Long tenant = ChannelTenantContext.tenantId();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT l.id, l.promise_id, l.amount, p.amount AS promised,"
                + " p.fulfilled_amount FROM channel_debt_promise_repayment l"
                + " JOIN channel_debt_promise p ON p.id=l.promise_id AND p.tenant_id=l.tenant_id"
                + " WHERE l.tenant_id=? AND l.deleted=0 AND l.repayment_id=? FOR UPDATE", tenant, repaymentId)) {
            BigDecimal promised = (BigDecimal) row.get("promised");
            BigDecimal fulfilled = row.get("fulfilled_amount") == null ? BigDecimal.ZERO : (BigDecimal) row.get("fulfilled_amount");
            BigDecimal after = fulfilled.subtract((BigDecimal) row.get("amount")).max(BigDecimal.ZERO);
            String status = promised == null || after.signum() == 0 ? "open" : "partial";
            jdbcTemplate.update("UPDATE channel_debt_promise SET fulfilled_amount=?, status=?, fulfilled_date=NULL, updater=?"
                    + " WHERE id=? AND tenant_id=?", after, status, actor, ((Number) row.get("promise_id")).longValue(), tenant);
            jdbcTemplate.update("UPDATE channel_debt_promise_repayment SET deleted=1, updater=? WHERE id=? AND tenant_id=?",
                    actor, ((Number) row.get("id")).longValue(), tenant);
        }
    }

    private void link(Long promiseId, Long repaymentId, BigDecimal amount, String actor, Long tenant) {
        jdbcTemplate.update("INSERT INTO channel_debt_promise_repayment(promise_id, repayment_id, amount, creator, updater, tenant_id)"
                + " VALUES(?,?,?,?,?,?)", promiseId, repaymentId, amount, actor, actor, tenant);
    }
}
