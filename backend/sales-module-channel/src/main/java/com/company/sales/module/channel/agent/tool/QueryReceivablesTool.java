package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 已收未收汇总：应收、已收、未收、逾期、已开票未收款。
 */
@Component
public class QueryReceivablesTool extends AbstractChannelTool {

    private final ChannelDashboardService dashboardService;

    public QueryReceivablesTool(ChannelDashboardService dashboardService) {
        super("query_receivables", "查询已收未收",
                "查询收款汇总：应收合计、已收合计、未收金额、逾期金额、已开票未收款金额。",
                "{\"type\":\"object\",\"properties\":{}}",
                true);
        this.dashboardService = dashboardService;
    }

    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.ChannelBusinessGuard permissionGuard;

    @Override
    protected Object doExecute(JSONObject input) {
        permissionGuard.requirePermission("channel:finance:contract");
        ChannelDashboardRespVO summary = dashboardService.summary();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("应收合计", summary.getReceivableAmount());
        data.put("已收合计", summary.getReceivedAmount());
        data.put("未收金额", nz(summary.getReceivableAmount()).subtract(nz(summary.getReceivedAmount())).max(java.math.BigDecimal.ZERO));
        data.put("逾期金额", summary.getOverdueAmount());
        data.put("已开票金额", summary.getInvoicedAmount());
        data.put("已开票未收款", summary.getInvoicedUnreceivedAmount());
        data.put("商机数", summary.getOpportunityCount());
        data.put("活跃商机数", summary.getActiveOpportunityCount());
        return ok("已汇总收款情况", data);
    }

    private java.math.BigDecimal nz(java.math.BigDecimal v) {
        return v == null ? java.math.BigDecimal.ZERO : v;
    }
}