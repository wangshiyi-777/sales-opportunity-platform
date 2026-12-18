package com.company.sales.module.channel.agent.tool;

import cn.hutool.json.JSONObject;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.service.pipeline.ChannelPipelineQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 智能体工具的成本护栏（R6-04 / R6-03）：回填进对话历史的内容必须被硬上限约束。
 *
 * <p>智能体每一轮都会重发整段历史，单次回填越大、之后每轮越贵（近似平方增长）。
 * 因此 {@link QueryPipelineTool} 的条数上限与 {@link RepoReadTool} 的行/文件上限
 * 是安全不变量，而不是随便调的参数，这里逐条锁死。
 */
class AgentToolLimitsTest {

    private static Object constant(Class<?> type, String name) throws Exception {
        Field field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static ChannelPipelineQueryService stubService() {
        ChannelPipelineQueryService service = mock(ChannelPipelineQueryService.class);
        ChannelPipelineRespVO resp = new ChannelPipelineRespVO();
        resp.setTitle("已签未开票");
        resp.setCount(0);
        resp.setAmountLabel("未开票金额");
        resp.setTotalAmount(BigDecimal.ZERO);
        when(service.query(any())).thenReturn(resp);
        return service;
    }

    private static int limitOfRequest(ChannelPipelineQueryService service, JSONObject input) throws Exception {
        QueryPipelineTool tool = new QueryPipelineTool(service);
        Method m = QueryPipelineTool.class.getDeclaredMethod("doExecute", JSONObject.class);
        m.setAccessible(true);
        m.invoke(tool, input);
        ArgumentCaptor<ChannelPipelineReqVO> captor = ArgumentCaptor.forClass(ChannelPipelineReqVO.class);
        verify(service).query(captor.capture());
        return captor.getValue().getLimit();
    }

    @Test
    void readTool行数与文件上限保持护栏值() throws Exception {
        assertEquals(4, constant(RepoReadTool.class, "MAX_FILES"), "一次最多读 4 个文件");
        assertEquals(700, constant(RepoReadTool.class, "MAX_LINES"), "一次最多 700 行，防止整文件回填");
    }

    @Test
    void pipeline未传limit默认50() throws Exception {
        JSONObject input = new JSONObject();
        input.set("type", "signed_not_invoiced");
        assertEquals(50, limitOfRequest(stubService(), input), "未传 limit 默认 50");
    }

    @Test
    void pipeline超大limit被压到500() throws Exception {
        JSONObject input = new JSONObject();
        input.set("type", "overdue_receivable");
        input.set("limit", 999999);
        assertEquals(500, limitOfRequest(stubService(), input),
                "limit 必须被硬压到 500，避免一次查询塞爆上下文");
    }

    @Test
    void pipeline零或负limit被抬到1() throws Exception {
        JSONObject zero = new JSONObject();
        zero.set("type", "stale_opportunity");
        zero.set("limit", 0);
        assertEquals(1, limitOfRequest(stubService(), zero), "limit 最小为 1，不能是 0");

        JSONObject negative = new JSONObject();
        negative.set("type", "stale_opportunity");
        negative.set("limit", -5);
        assertEquals(1, limitOfRequest(stubService(), negative), "limit 最小为 1，不能是负数");
    }
}
