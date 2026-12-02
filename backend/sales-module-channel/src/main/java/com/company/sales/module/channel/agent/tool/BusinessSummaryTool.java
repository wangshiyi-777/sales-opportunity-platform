package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import org.springframework.stereotype.Component;

/**
 * 经营汇总（统一金额口径）。
 */
@Component
public class BusinessSummaryTool extends AbstractChannelTool {

    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    private final ChannelAmountService amountService;
    private final ChannelBusinessGuard businessGuard;

    public BusinessSummaryTool(ChannelAmountService amountService, ChannelBusinessGuard businessGuard) {
        super("business_summary", "经营汇总",
                "当前用户可见范围（或只看自己）的经营汇总：渠道合同额、本方合同额、应收、已开票、未开票、已收、未收、开票未收、逾期。",
                "{\"type\":\"object\",\"properties\":{\"mine\":{\"type\":\"boolean\",\"description\":\"是否只看我负责的\"}}}",
                true);
        this.amountService = amountService;
        this.businessGuard = businessGuard;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        businessGuard.requirePermission("channel:assistant:query");
        ChannelAmountSummaryVO summary = amountService.summarize(null,
                Boolean.TRUE.equals(input.getBool("mine")) ? businessGuard.actor() : null);
        return ok("已汇总经营数据（金额单位：元）", priceMasker.mask(summary));
    }
}
