package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 电信欠款：开发成本差额、实际收款差额、已还、还欠，以及合同总额/已收/未收。
 */
@Component
public class QueryDebtTool extends AbstractChannelTool {

    private final ChannelDebtService debtService;

    public QueryDebtTool(ChannelDebtService debtService) {
        super("query_debt", "电信欠款",
                "查询电信欠我们多少：开发成本差额（成本价−约定价）、实际收款差额（约定价−合同价−签约时扣的通道费）分开汇总，"
                        + "减去电信已还得出还欠；负数差额单独列出不抵扣；同时给出所有已签合同总额、已收、未收。"
                        + "通道费（季总经手回款扣的钱）单独汇总在 collectionChannels，不计入欠款。"
                        + "留存利润（电信多给我们、存在我们公司的）在 summary.retainedBalance，不抵扣欠款。"
                        + "用户问“电信欠我们多少”“合同总额多少、收了多少、还有多少没收”“季总一共扣了多少”时调用。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"channelName\":{\"type\":\"string\",\"description\":\"只看某个渠道，如 太仓电信、季总；不传看全部（同时给出按渠道汇总）\"},"
                        + "\"withProjects\":{\"type\":\"boolean\",\"description\":\"是否返回按项目的明细，默认 true\"}}}",
                true);
        this.debtService = debtService;
    }

    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.ChannelBusinessGuard permissionGuard;

    @Override
    protected Object doExecute(JSONObject input) {
        permissionGuard.requirePermission("channel:finance:secret");
        List<DebtSummaryRespVO> byChannel = debtService.byChannel();
        String channelName = input.getStr("channelName");
        DebtSummaryRespVO summary;
        List<DebtProjectRespVO> projects;
        if (channelName != null && !channelName.isBlank()) {
            DebtSummaryRespVO channel = byChannel.stream()
                    .filter(item -> item.getChannelName() != null && item.getChannelName().contains(channelName.trim()))
                    .findFirst().orElse(null);
            if (channel == null) {
                return error("没有找到渠道「" + channelName + "」的项目；现有渠道："
                        + String.join("、", byChannel.stream().map(DebtSummaryRespVO::getChannelName).toList()));
            }
            summary = channel;
            projects = debtService.projects(channel.getChannelPartyId());
        } else {
            summary = debtService.summary();
            projects = debtService.projects();
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("summary", summary);
        data.put("byChannel", byChannel);
        if (!Boolean.FALSE.equals(input.getBool("withProjects"))) {
            data.put("projects", projects.stream()
                    .filter(project -> project.getCostGap() != null && project.getCostGap().signum() != 0
                            || project.getCollectionGap() != null && project.getCollectionGap().signum() != 0
                            || project.getMissing() != null)
                    .limit(30).toList());
        }
        data.put("repayments", debtService.repayments().stream().limit(10).toList());
        data.put("collectionChannels", debtService.collectionChannels());
        return ok("已汇总电信欠款（金额单位：元）", data);
    }
}
