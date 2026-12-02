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
 * <p>四期（B-10）收紧了两条自动兑现口径（宁可少兑现、留人工，也不能算错账）：
 * <ol>
 *   <li><b>没写金额的承诺（只说某天前还）不自动兑现</b>：原来任何一笔还款进来就把它记成「已兑现」，
 *       但这条承诺到底还了多少、够不够，无从判断。现在只做「不自动兑现」，由人工在承诺页处理。</li>
 *   <li><b>承诺日期在还款日之后的未来承诺不提前兑现</b>：客户今天先还了一笔，不代表未来那笔计划也提前还了；
 *       提前兑现会导致到期提醒提前消失、对账口径失真。只有「承诺日期 ≤ 实际还款日期」的承诺才参与冲抵。</li>
 * </ol>
 */
@Component
public class ChannelPromiseSettlement {

    @Resource
    private JdbcTemplate jdbcTemplate;

    /** 在登记还款的同一事务里调用 */
    public void apply(Long repaymentId, Long channelPartyId, BigDecimal amount, LocalDate repaidDate, String actor) {
        if (channelPartyId == null || amount == null || amount.signum() <= 0 || repaidDate == null) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        // 只取已到期（承诺日期不晚于本次还款日期）且写了金额的承诺；没写金额的留给人工处理，
        // 未来日期的留给以后到期的还款，避免提前兑现。
        List<Map<String, Object>> promises = jdbcTemplate.queryForList("SELECT id, amount, fulfilled_amount FROM channel_debt_promise"
                + " WHERE tenant_id=? AND deleted=0 AND channel_party_id=? AND status IN ('open','partial')"
                + " AND amount IS NOT NULL AND promised_date<=?"
                + " ORDER BY promised_date, id FOR UPDATE", tenant, channelPartyId, Date.valueOf(repaidDate));
        BigDecimal left = amount;
        for (Map<String, Object> promise : promises) {
            Long promiseId = ((Number) promise.get("id")).longValue();
            BigDecimal promised = (BigDecimal) promise.get("amount");
            if (promised == null) {
                // 双保险：SQL 已排除金额为空的承诺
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
