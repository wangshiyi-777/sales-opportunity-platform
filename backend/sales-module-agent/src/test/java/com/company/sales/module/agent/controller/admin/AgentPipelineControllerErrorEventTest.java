package com.company.sales.module.agent.controller.admin;

import com.company.sales.module.agent.controller.ai.vo.AiChatReqVO;
import com.company.sales.module.agent.controller.ai.vo.AiChatStreamRespVO;
import com.company.sales.module.agent.service.ai.ChannelPipelineBudget;
import com.company.sales.module.agent.service.ai.agentscope.AgentScopePipelineRunService;
import com.company.sales.module.agent.service.ai.run.AgentRunQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Mono;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * F-16 控制器层断言：频控超限时必须产出 outputType=ERROR 的 SSE 事件，且带可读的 error 文案，
 * 前端（web ChannelAgentPanel 的 switch(outputType) case 'ERROR' 与 /m/ index.html 的对应分支）据此提示。
 *
 * <p>不依赖 Spring 容器：只验证事件映射本身（toSseErrorEvent 为包可见）。
 */
class AgentPipelineControllerErrorEventTest {

    @Test
    void budgetExceededBecomesErrorSseEventWithReadableMessage() {
        AgentPipelineController controller = new AgentPipelineController(
                null, null, null, null, null, null, null, null);
        ServerSentEvent<AiChatStreamRespVO> sse =
                controller.toSseErrorEvent("发起太频繁了，AI 对话每分钟最多 6 次，请稍后再试");
        AiChatStreamRespVO data = sse.data();
        assertNotNull(data, "SSE 事件必须携带数据");
        assertEquals("ERROR", data.getOutputType(), "outputType 必须是 ERROR，前端 switch 才会提示");
        assertEquals(Boolean.TRUE, data.getFinished(), "错误事件应标记为已结束");
        assertTrue(data.getError() != null && data.getError().contains("发起太频繁了"), data.getError());
        assertEquals("pipeline-event", sse.event());
        // 无 runId/sequence，不触发持久身份校验（id 为空）
        assertNull(sse.id());
    }

    /**
     * 第 6 批：并发闸门超限时，run() 必须直接产出 outputType=ERROR 事件，且绝不能调用 pipelineRuns.stream。
     * 用 mock 的 tryAcquire 抛超限异常 + StepVerifier 校验单条 ERROR 事件。
     */
    @Test
    void runEmitsErrorEventAndNeverStartsPipelineWhenBudgetExceeded() {
        // 设置一个登录用户到 SecurityContext（controller.run 里 requireUserId() 从这里取）
        com.company.sales.framework.security.core.LoginUser loginUser =
                new com.company.sales.framework.security.core.LoginUser();
        loginUser.setId(1L);
        loginUser.setTenantId(1L);
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                        loginUser, null, java.util.List.of()));
        try {
            runUnderLogin();
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }

    private void runUnderLogin() {
        ChannelPipelineBudget budget = Mockito.mock(ChannelPipelineBudget.class);
        when(budget.tryAcquire(any(), anyLong()))
                .thenThrow(new ChannelPipelineBudget.BudgetExceededException("你已有 2 个 AI 对话在进行，等一个跑完再发起"));
        com.company.sales.module.agent.service.ai.run.AgentRunQueryService runQueries =
                Mockito.mock(com.company.sales.module.agent.service.ai.run.AgentRunQueryService.class);
        when(runQueries.authorizeConversationForStart(any(), anyLong())).thenReturn(Mono.empty());
        AgentScopePipelineRunService pipelineRuns = Mockito.mock(AgentScopePipelineRunService.class);

        AgentPipelineController controller = new AgentPipelineController(
                pipelineRuns, runQueries, null, null, null, null, null, budget);

        AiChatReqVO request = new AiChatReqVO();
        request.setMessage("帮我把这个商机的阶段改到已联系");
        request.setConversationId("conv-1");

        java.util.List<ServerSentEvent<AiChatStreamRespVO>> events =
                controller.run(request, null).collectList().block(Duration.ofSeconds(5));
        assertNotNull(events);
        assertEquals(1, events.size(), "超限时应只产出一条 ERROR 事件");
        AiChatStreamRespVO data = events.get(0).data();
        assertEquals("ERROR", data.getOutputType(), "超限必须产出 ERROR 事件");
        assertEquals(Boolean.TRUE, data.getFinished());
        assertNotNull(data.getError(), "错误事件必须带可读文案");
        assertTrue(data.getError().contains("在进行"), data.getError());

        verify(pipelineRuns, never()).stream(any(), anyLong());
        verify(pipelineRuns, never()).stream(any(), anyLong(), any());
        verify(pipelineRuns, never()).streamContinuation(any(), anyLong());
        verify(pipelineRuns, never()).streamContinuation(any(), anyLong(), any());
    }
}
