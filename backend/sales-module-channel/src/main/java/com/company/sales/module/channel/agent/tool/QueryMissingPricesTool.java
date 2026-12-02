package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.debt.vo.MissingPriceRespVO;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 缺价格的项目：缺成本价或约定价的项目不计入欠款，会让欠款少算。
 */
@Component
public class QueryMissingPricesTool extends AbstractChannelTool {

    private final ChannelDebtService debtService;

    public QueryMissingPricesTool(ChannelDebtService debtService) {
        super("query_missing_prices", "缺价格的项目",
                "列出已赢单或已签合同、但缺成本价或约定价的项目（这些项目的差额算不了，欠款会少算）。"
                        + "用户问“哪些项目缺价格”“帮我把缺的价格补一下”时调用；补价格时逐个问用户成本价和约定价，"
                        + "每答一个就调用 update_opportunity_prices。quoteCost/quoteAgreed 是确认报价里的参考值。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"channelName\":{\"type\":\"string\",\"description\":\"只看某个渠道，如 太仓电信；不传看全部\"}}}",
                true);
        this.debtService = debtService;
    }

    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.ChannelBusinessGuard permissionGuard;

    @Override
    protected Object doExecute(JSONObject input) {
        permissionGuard.requirePermission("channel:finance:secret");
        List<MissingPriceRespVO> all = debtService.missingPrices(null);
        String channelName = input.getStr("channelName");
        List<MissingPriceRespVO> items = all.stream()
                .filter(item -> !Boolean.TRUE.equals(item.getExempt()))
                .filter(item -> channelName == null || channelName.isBlank()
                        || item.getChannelName() != null && item.getChannelName().contains(channelName.trim()))
                .toList();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("count", items.size());
        data.put("missingCost", items.stream().filter(item -> Boolean.TRUE.equals(item.getMissingCost())).count());
        data.put("missingAgreed", items.stream().filter(item -> Boolean.TRUE.equals(item.getMissingAgreed())).count());
        data.put("items", items.stream().limit(40).toList());
        data.put("exemptCount", all.stream().filter(item -> Boolean.TRUE.equals(item.getExempt())).count());
        return ok(items.isEmpty() ? "没有缺价格的项目" : "共 " + items.size() + " 个项目缺价格（金额单位：元）", data);
    }
}
