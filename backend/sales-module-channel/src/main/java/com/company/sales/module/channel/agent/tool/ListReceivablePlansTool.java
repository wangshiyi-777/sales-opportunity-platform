package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.common.ChannelRowUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * 商机下的应收计划（开票、回款前定位期次）。
 */
@Component
public class ListReceivablePlansTool extends AbstractChannelTool {

    private final JdbcTemplate jdbcTemplate;
    private final ChannelBusinessGuard businessGuard;

    public ListReceivablePlansTool(JdbcTemplate jdbcTemplate, ChannelBusinessGuard businessGuard) {
        super("list_receivable_plans", "应收计划",
                "列出某个商机下本方合同的应收计划：planId、期次、金额、到期日、已开票（含待开票）、已收款。开票前必须先调用以定位 planId。",
                "{\"type\":\"object\",\"properties\":{\"opportunityId\":{\"type\":\"integer\",\"description\":\"商机编号\"}},"
                        + "\"required\":[\"opportunityId\"]}",
                true);
        this.jdbcTemplate = jdbcTemplate;
        this.businessGuard = businessGuard;
    }

    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.ChannelBusinessGuard permissionGuard;

    @Override
    protected Object doExecute(JSONObject input) {
        permissionGuard.requirePermission("channel:finance:contract");
        Long opportunityId = input.getLong("opportunityId");
        if (opportunityId == null) {
            return error("缺少商机编号");
        }
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(opportunityId, false);
        List<Map<String, Object>> rows = ChannelRowUtils.rows(jdbcTemplate.queryForList("SELECT p.id AS plan_id, c.name AS contract_name,"
                        + " c.status AS contract_status, p.installment_no, p.name AS plan_name, p.amount, p.due_date,"
                        + " COALESCE((SELECT SUM(i.amount) FROM channel_invoice i WHERE i.receivable_plan_id=p.id AND i.tenant_id=p.tenant_id"
                        + "   AND i.deleted=0 AND i.status IN ('draft','issued')),0) AS invoiced_or_pending,"
                        + " COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id"
                        + "   AND a.deleted=0 AND a.status='active'),0) AS received"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                        + " WHERE c.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active' ORDER BY c.id, p.installment_no",
                opportunityId, ChannelTenantContext.tenantId()));
        return ok("共 " + rows.size() + " 期应收计划", rows);
    }
}
