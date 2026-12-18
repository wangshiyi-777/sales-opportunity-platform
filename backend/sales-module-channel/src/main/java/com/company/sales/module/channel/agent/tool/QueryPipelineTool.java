package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService;
import org.springframework.stereotype.Component;

/**
 * 业务链路查询：未签合同 / 已签未开票 / 已开票未收款 / 逾期回款 / 停滞商机等。
 */
@Component
public class QueryPipelineTool extends AbstractChannelTool {

    private final ChannelPipelineQueryService pipelineQueryService;

    public QueryPipelineTool(ChannelPipelineQueryService pipelineQueryService) {
        super("query_pipeline", "业务链路查询",
                "按固定业务口径查询卡在某一步的项目。type：unsigned_contract=报价/谈判/赢单但还没签本方合同；pending_sign=本方合同待签；"
                        + "signed_not_invoiced=签了合同还没开完票；invoiced_not_received=开了票还没收到款；overdue_receivable=应收逾期未收；"
                        + "unplanned_receivable=签了合同没排满应收计划；stale_opportunity=很久没跟进；"
                        + "won_not_signed=电信已签/已赢单但还没跟我们签本方合同（用户问“电信签了还没跟我们签”时用它）；"
                        + "signed_not_received=已签本方合同但还没收完款（用户问“签了还没收款”时用它）。结果会以表格卡片展示给用户，"
                        + "你只需概括数量、合计金额和最需要关注的几项。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"type\":{\"type\":\"string\",\"description\":\"链路类型\",\"enum\":[\"unsigned_contract\",\"pending_sign\",\"signed_not_invoiced\",\"invoiced_not_received\",\"overdue_receivable\",\"unplanned_receivable\",\"stale_opportunity\",\"won_not_signed\",\"signed_not_received\"]},"
                        + "\"mine\":{\"type\":\"boolean\",\"description\":\"是否只看我负责的，用户说“我的”时为 true\"},"
                        + "\"keyword\":{\"type\":\"string\",\"description\":\"商机名称关键字\"},"
                        + "\"days\":{\"type\":\"integer\",\"description\":\"停滞天数阈值（仅 stale_opportunity），默认 14\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数上限，默认 50\"}"
                        + "},\"required\":[\"type\"]}",
                true);
        this.pipelineQueryService = pipelineQueryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        ChannelPipelineReqVO req = new ChannelPipelineReqVO();
        req.setType(input.getStr("type"));
        req.setMine(input.getBool("mine"));
        req.setKeyword(input.getStr("keyword"));
        req.setDays(input.getInt("days"));
        Integer limit = input.getInt("limit");
        // R6-04：上限收到 500，避免一条对话查询把全量行塞进上下文
        req.setLimit(limit == null ? 50 : Math.max(1, Math.min(limit, 500)));
        ChannelPipelineRespVO resp = pipelineQueryService.query(req);
        return ok("已查询「" + resp.getTitle() + "」，共 " + resp.getCount() + " 项，" + resp.getAmountLabel() + "合计 "
                + resp.getTotalAmount() + " 元", resp);
    }
}
