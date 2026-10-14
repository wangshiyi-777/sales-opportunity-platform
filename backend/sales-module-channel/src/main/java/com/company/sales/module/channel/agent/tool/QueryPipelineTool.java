package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService;
import org.springframework.stereotype.Component;

/**
 * 业务链路查询：未签合同 / 已签未开票 / 已开票未收款 / 逾期回款 / 停滞商机。
 */
@Component
public class QueryPipelineTool extends AbstractChannelTool {

    private final ChannelPipelineQueryService pipelineQueryService;

    public QueryPipelineTool(ChannelPipelineQueryService pipelineQueryService) {
        super("query_pipeline", "业务链路查询",
                "按业务链路查询商机集合。type 取值：unsigned_contract（尚未签本方合同）、"
                        + "signed_not_invoiced（已签合同未开票）、invoiced_not_received（已开票未收款）、"
                        + "overdue_receivable（逾期未回款）、stale_opportunity（长期未跟进）、"
                        + "pending_sign（待签合同）、unplanned_receivable（未排应收）。",
                "{\"type\":\"object\",\"properties\":{"
                        + "\"type\":{\"type\":\"string\",\"description\":\"链路类型\",\"enum\":[\"unsigned_contract\",\"signed_not_invoiced\",\"invoiced_not_received\",\"overdue_receivable\",\"stale_opportunity\",\"pending_sign\",\"unplanned_receivable\"]},"
                        + "\"mine\":{\"type\":\"boolean\",\"description\":\"是否只看我负责的\"},"
                        + "\"days\":{\"type\":\"integer\",\"description\":\"停滞天数阈值（仅 stale_opportunity 用）\"},"
                        + "\"limit\":{\"type\":\"integer\",\"description\":\"返回条数上限，默认 20\"}"
                        + "},\"required\":[\"type\"]}",
                true);
        this.pipelineQueryService = pipelineQueryService;
    }

    @Override
    protected Object doExecute(JSONObject input) {
        ChannelPipelineReqVO req = new ChannelPipelineReqVO();
        req.setType(input.getStr("type"));
        req.setMine(input.getBool("mine"));
        req.setDays(input.getInt("days"));
        Integer limit = input.getInt("limit");
        req.setLimit(limit == null ? 20 : limit);
        ChannelPipelineRespVO resp = pipelineQueryService.query(req);
        return ok("已查询「" + resp.getTitle() + "」，命中 " + resp.getRows().size() + " 条", resp);
    }
}