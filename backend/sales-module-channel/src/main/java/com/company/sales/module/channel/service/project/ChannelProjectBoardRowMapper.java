package com.company.sales.module.channel.service.project;

import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.service.project.ChannelProjectBoardService.dateTime;
import static com.company.sales.module.channel.service.project.ChannelProjectBoardService.number;

/**
 * 看板一行 SQL 结果 → {@link ChannelProjectBoardRespVO.Row} 的装配。
 *
 * <p>从 {@link ChannelProjectBoardService} 抽出来只为让主类瘦身；列名与类型口径完全不变
 * （{@code NULL} 价格仍是 {@code null}，不在这里补 0）。
 */
final class ChannelProjectBoardRowMapper {

    private ChannelProjectBoardRowMapper() {
    }

    static ChannelProjectBoardRespVO.Row toRow(Map<String, Object> data, Map<String, String> stageLabels,
                                              Map<Long, String> owners) {
        ChannelProjectBoardRespVO.Row row = new ChannelProjectBoardRespVO.Row();
        row.setOpportunityId(number(data.get("id")));
        row.setLockVersion(integer(data.get("lock_version")));
        row.setCode((String) data.get("code"));
        row.setName((String) data.get("name"));
        row.setStage((String) data.get("stage"));
        row.setStageLabel(stageLabels.getOrDefault(row.getStage(), row.getStage()));
        row.setChannelPartyId(number(data.get("primary_channel_party_id")));
        row.setChannelName((String) data.get("channel_name"));
        row.setCustomerName((String) data.get("customer_name"));
        row.setOwnerName(owners.get(number(data.get("owner_user_id"))));
        row.setOwnerUserId(number(data.get("owner_user_id")));
        row.setProjectOwnerUserId(number(data.get("project_owner_user_id")));
        row.setNextAction((String) data.get("next_action"));
        row.setNextFollowUpTime(dateTime(data.get("next_follow_up_time")));
        row.setLastFollowUpTime(dateTime(data.get("last_follow_up_time")));
        row.setCustomerBudget(decimal(data.get("customer_budget")));
        row.setExpectedContractAmount(decimal(data.get("expected_contract_amount")));
        row.setCostPrice(decimal(data.get("cost_price")));
        row.setAgreedPrice(decimal(data.get("agreed_price")));
        row.setSignedContractCount(intValue(data.get("signed_contract_count")));
        row.setPendingContractCount(intValue(data.get("pending_contract_count")));
        row.setContractAmount(decimal(data.get("contract_amount")));
        row.setUpstreamAmount(decimal(data.get("upstream_amount")));
        row.setInvoicedAmount(decimal(data.get("invoiced_amount")));
        row.setReceivedAmount(decimal(data.get("received_amount")));
        row.setDeductedAmount(decimal(data.get("deducted_amount")));
        row.setOverdueAmount(decimal(data.get("overdue_amount")));
        row.setProjectStatus((String) data.get("project_status"));
        row.setDevStatusText((String) data.get("dev_status_text"));
        row.setNeedDev(bool(data.get("need_dev")));
        row.setProjectCount(intValue(data.get("project_count")));
        BigDecimal planned = decimal(data.get("planned_amount"));
        if (row.getContractAmount() != null) {
            row.setUnplannedAmount(row.getContractAmount().subtract(planned == null ? BigDecimal.ZERO : planned));
        }
        row.setCurrentMilestone((String) data.get("current_milestone"));
        row.setMilestoneOverdueDays(integer(data.get("milestone_overdue_days")));
        row.setOverdueMilestoneCount(intValue(data.get("overdue_milestone_count")));
        row.setMissing(missing(row));
        return row;
    }

    /** 缺的价格 / 未签合同：迁移阶段最容易漏的地方，列表里单独筛 */
    private static String missing(ChannelProjectBoardRespVO.Row row) {
        List<String> items = new ArrayList<>();
        if (row.getCostPrice() == null) {
            items.add("成本价");
        }
        if (row.getAgreedPrice() == null) {
            items.add("约定价");
        }
        if (row.getContractAmount() == null || row.getContractAmount().signum() == 0) {
            items.add("本方合同未签");
        }
        return items.isEmpty() ? null : String.join("、", items);
    }

    private static Integer intValue(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static Integer integer(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(String.valueOf(value));
    }

    private static Boolean bool(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        return "1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value));
    }
}
