package com.company.sales.module.channel.service.pipeline;

import com.company.sales.module.channel.service.permission.ChannelAccessContext;
import com.company.sales.module.channel.service.permission.ChannelPriceMasker;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 业务链路查询的行级脱敏（F-02）。
 *
 * <p>链路查询直出三级金额：售前（客户预算/中标）、底账（约定价/结算价/成本）、合同与回款。
 * 原来只校验 {@code channel:opportunity:query} 就整表返回，商务兼实施看同事的单、纯交付角色
 * 都能看到金额。这里按「这一单」的关系拆开：
 * <ul>
 *   <li>{@code COMMERCIAL}：按账号能力保留（与本单有商务关系才看得到售前/底账）；</li>
 *   <li>{@code FINANCE}：只留合同与回款，售前、渠道、约定价全部抹掉；</li>
 *   <li>{@code DELIVERY_ONLY} / 零金额角色：一分钱都不给，只留「卡在哪一步」的骨架。</li>
 * </ul>
 */
@Component
public class PipelineMasker {

    /** 底账/老板级金额键（约定价、确认报价结算额） */
    private static final Set<String> SECRET_KEYS = Set.of(
            "agreedPrice", "agreed_price", "quoteAmount", "quote_amount");
    /** 售前金额键（客户预算、中标） */
    private static final Set<String> PRESALES_KEYS = Set.of(
            "customerBudget", "customer_budget", "awardedAmount", "awarded_amount");
    /** 售前线索键（下一步 / 跟进时间）：非 COMMERCIAL 关系一律抹掉，与 ChannelPriceMasker.maskFor 同口径 */
    private static final Set<String> SALES_LEAD_KEYS = Set.of(
            "nextAction", "next_action", "lastFollowUpTime", "last_follow_up_time",
            "nextFollowUpTime", "next_follow_up_time");
    /** 合同与回款金额键 */
    private static final Set<String> CONTRACT_KEYS = Set.of(
            "contractAmount", "contract_amount", "invoicedAmount", "invoiced_amount",
            "receivedAmount", "received_amount", "outstandingAmount", "outstanding_amount",
            "overdueAmount", "overdue_amount", "unplannedAmount", "unplanned_amount",
            "plannedAmount", "planned_amount", "uninvoicedAmount", "uninvoiced_amount",
            "unreceivedAmount", "unreceived_amount", "deductedAmount", "deducted_amount");

    private final ChannelAccessContext accessContext;
    private final ChannelPriceMasker priceMasker;

    public PipelineMasker(ChannelAccessContext accessContext, ChannelPriceMasker priceMasker) {
        this.accessContext = accessContext;
        this.priceMasker = priceMasker;
    }

    /**
     * 按关系脱敏一行结果。
     *
     * @param row            结果行（Map，含 opportunityId / opportunity_id）
     * @param userId         当前用户
     * @param contractIncluded 是否只含合同/回款金额（如「已签未收」这种本身就只看合同）
     */
    @SuppressWarnings("unchecked")
    public void mask(java.util.Map<String, Object> row, Long userId, boolean contractIncluded) {
        if (row == null) {
            return;
        }
        Long opportunityId = toLong(row.get("opportunityId"));
        if (opportunityId == null) {
            opportunityId = toLong(row.get("opportunity_id"));
        }
        ChannelAccessContext.Relation relation = accessContext.relation(opportunityId, userId);
        switch (relation) {
            case COMMERCIAL -> {
                // 商务关系：按账号能力保留。无边账权限则抹掉底账级（约定价/结算额）。
                if (!priceMasker.secret()) {
                    remove(row, SECRET_KEYS);
                }
                // 无售前权限则抹掉预算/中标
                if (!priceMasker.presales()) {
                    remove(row, PRESALES_KEYS);
                }
                if (!priceMasker.contract()) {
                    remove(row, CONTRACT_KEYS);
                }
                // 部分查询只暴露合同口径：即便有底账能力也不应出现售前键，这里安全处理
                if (contractIncluded) {
                    remove(row, PRESALES_KEYS);
                }
            }
            case FINANCE -> {
                // 财务核账：只留合同与回款，售前、底账、渠道、下一步/跟进时间一律抹掉
                remove(row, SECRET_KEYS);
                remove(row, PRESALES_KEYS);
                remove(row, SALES_LEAD_KEYS);
            }
            default -> {
                // 纯交付协助 / 零金额角色：一分钱都不给，也不给售前线索
                remove(row, SECRET_KEYS);
                remove(row, PRESALES_KEYS);
                remove(row, CONTRACT_KEYS);
                remove(row, SALES_LEAD_KEYS);
            }
        }
    }

    private static void remove(java.util.Map<String, Object> row, Set<String> keys) {
        keys.forEach(row::remove);
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
