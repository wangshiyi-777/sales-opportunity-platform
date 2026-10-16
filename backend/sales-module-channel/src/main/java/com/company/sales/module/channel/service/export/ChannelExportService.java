package com.company.sales.module.channel.service.export;

import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.export.vo.DebtExportRowVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 导出服务：把系统内的欠款/项目清单按原表口径导出为 Excel，减少对 Excel 的依赖。
 */
@Service
public class ChannelExportService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    /**
     * 欠款/项目清单：项目、客户、渠道、成本价、约定价、合同价、开发成本差额、实际收款差额、已收、留存利润。
     * 客户取商机的最终客户（channel_opportunity_party role=end_customer）。
     */
    public List<DebtExportRowVO> debtRows(Long channelPartyId) {
        businessGuard.requirePermission("channel:export:debt");
        List<DebtProjectRespVO> projects = debtService.projectsAsSystem();
        Map<Long, String> customers = customerNames(projects.stream().map(DebtProjectRespVO::getOpportunityId).toList());
        List<DebtExportRowVO> rows = new ArrayList<>();
        for (DebtProjectRespVO project : projects) {
            if (channelPartyId != null) {
                Long key = project.getChannelPartyId() == null ? 0L : project.getChannelPartyId();
                if (!channelPartyId.equals(key)) {
                    continue;
                }
            }
            DebtExportRowVO row = new DebtExportRowVO();
            row.setOpportunityName(project.getOpportunityName());
            row.setCustomerName(customers.get(project.getOpportunityId()));
            row.setChannelName(project.getChannelName());
            row.setCostPrice(project.getCostPrice());
            row.setAgreedPrice(project.getAgreedPrice());
            row.setContractAmount(project.getContractAmount());
            row.setCostGap(project.getCostGap());
            row.setCollectionGap(project.getCollectionGap());
            row.setReceivedAmount(project.getReceivedAmount());
            row.setRetainedProfit(project.getRetainedProfit());
            rows.add(row);
        }
        return rows;
    }

    private Map<Long, String> customerNames(List<Long> opportunityIds) {
        Map<Long, String> result = new HashMap<>();
        if (opportunityIds == null || opportunityIds.isEmpty()) {
            return result;
        }
        StringBuilder placeholders = new StringBuilder();
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        for (Long id : opportunityIds) {
            placeholders.append(placeholders.length() == 0 ? "?" : ",?");
            args.add(id);
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT opa.opportunity_id, p.name AS customer_name"
                + " FROM channel_opportunity_party opa JOIN channel_party p ON p.id=opa.party_id AND p.tenant_id=opa.tenant_id"
                + " WHERE opa.tenant_id=? AND opa.deleted=0 AND opa.role='end_customer' AND opa.opportunity_id IN (" + placeholders + ")"
                + " ORDER BY opa.id", args.toArray())) {
            Long id = ((Number) row.get("opportunity_id")).longValue();
            result.putIfAbsent(id, (String) row.get("customer_name"));
        }
        return result;
    }
}
