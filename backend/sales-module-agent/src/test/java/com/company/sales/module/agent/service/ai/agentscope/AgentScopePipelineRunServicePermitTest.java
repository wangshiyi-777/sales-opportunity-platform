package com.company.sales.module.agent.service.ai.agentscope;

import com.company.sales.module.agent.entity.ai.AgentRun;
import com.company.sales.module.agent.service.ai.ChannelPipelineBudget;
import com.company.sales.module.agent.service.ai.run.AgentRunQueryService;
import com.company.sales.module.agent.service.ai.run.AgentRunReplayService;
import com.company.sales.module.agent.service.ai.run.model.StartedAgentRun;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 第 6 批：验证 {@link AgentScopePipelineRunService#startAndStream} 的并发占位释放语义——
 * run 创建失败/创建前取消 → 释放占位一次；拿到 runId → 绑定占位、本服务不释放（交给服务端终态出口）。
 */
class AgentScopePipelineRunServicePermitTest {

    private static ChannelPipelineBudget.RunPermit permit() {
        return new ChannelPipelineBudget.RunPermit(1L, 100L, "pending-x");
    }

    private AgentScopePipelineRunService service(ChannelPipelineBudget budget,
                                                AgentRunQueryService runQueries,
                                                AgentRunReplayService replay) {
        return new AgentScopePipelineRunService(
                mock(com.company.sales.module.agent.service.ai.agentscope.AgentModelSelector.class),
                mock(com.company.sales.module.agent.service.ai.AiAgentService.class),
                mock(com.company.sales.module.agent.service.ai.AgentConversationService.class),
                mock(com.company.sales.module.agent.service.ai.AgentMessageService.class),
                mock(com.company.sales.module.agent.service.ai.agentscope.kernel.AgentKernelSpecFactory.class),
                mock(com.company.sales.module.agent.service.ai.run.kernel.AgentKernelSnapshotBuilder.class),
                mock(com.company.sales.module.agent.service.ai.agentscope.message.AgentScopeMessageMapper.class),
                mock(com.company.sales.module.agent.service.ai.run.AgentRunCoordinator.class),
                mock(com.company.sales.module.agent.service.ai.run.AgentExecutionRuntimeContextRequests.class),
                mock(com.company.sales.module.agent.service.ai.run.AgentExecutionFactory.class),
                mock(com.company.sales.module.agent.service.ai.run.RunExecutionSupervisor.class),
                runQueries,
                replay,
                mock(com.company.sales.module.agent.service.ai.run.AgentRuntimeInstanceIdentity.class),
                new com.company.sales.module.agent.config.AgentScopeV2Properties(),
                mock(com.company.sales.module.agent.service.ai.agentscope.runtime.AgentRuntimeSchedulers.class),
                new com.fasterxml.jackson.databind.ObjectMapper(),
                mock(com.company.sales.module.agent.service.ai.agentscope.skill.AgentScopeSkillRegistry.class),
                mock(com.company.sales.module.agent.service.ai.agentscope.skill.AgentUserSkillService.class),
                budget);
    }

    private AgentScopePipelineRunService.RunPermitBinder binder(
            AgentScopePipelineRunService svc, ChannelPipelineBudget.RunPermit permit) {
        return svc.new RunPermitBinder(permit, 100L);
    }

    @Test
    void startErrorReleasesPermitOnce() {
        ChannelPipelineBudget budget = mock(ChannelPipelineBudget.class);
        AgentRunQueryService runQueries = mock(AgentRunQueryService.class);
        AgentRunReplayService replay = mock(AgentRunReplayService.class);
        AgentScopePipelineRunService svc = service(budget, runQueries, replay);
        ChannelPipelineBudget.RunPermit permit = permit();

        Mono<StartedAgentRun> failedStart = Mono.error(new IllegalStateException("boom"));

        svc.startAndStream(100L, binder(svc, permit), failedStart)
                .onErrorResume(e -> Flux.empty())
                .collectList()
                .block(Duration.ofSeconds(5));

        verify(budget, times(1)).releaseRun(permit);
        verify(budget, never()).bindRunId(any(), anyString(), any(), anyLong());
    }

    @Test
    void successfulStartBindsRunIdAndDoesNotReleaseFromService() {
        ChannelPipelineBudget budget = mock(ChannelPipelineBudget.class);
        AgentRunQueryService runQueries = mock(AgentRunQueryService.class);
        AgentRunReplayService replay = mock(AgentRunReplayService.class);
        AgentScopePipelineRunService svc = service(budget, runQueries, replay);
        ChannelPipelineBudget.RunPermit permit = permit();

        StartedAgentRun started = mock(StartedAgentRun.class);
        when(started.runId()).thenReturn("run-Z");
        AgentRun run = new AgentRun();
        run.setRunId("run-Z");
        when(runQueries.requireAuthorizedRun("run-Z", 100L)).thenReturn(Mono.just(run));
        when(replay.replayThenLive("run-Z", 0)).thenReturn(Flux.empty());

        AgentScopePipelineRunService.RunPermitBinder binder = binder(svc, permit);
        // 绑定发生在 launch（coordinator.start 之后）：这里直接验证 binder.bind → bindRunId 一次
        binder.bind("run-Z");

        svc.startAndStream(100L, binder, Mono.just(started))
                .collectList()
                .block(Duration.ofSeconds(5));

        verify(budget, times(1)).bindRunId(eq(permit), eq("run-Z"), eq(1L), eq(100L));
        // 已绑定：startAndStream 正常完成不释放（交给终态出口按 runId 释放）
        verify(budget, never()).releaseRun(permit);
        verify(budget, never()).releaseRun(anyString());
    }

    @Test
    void cancelBeforeRunIdReleasesPermitOnce() {
        ChannelPipelineBudget budget = mock(ChannelPipelineBudget.class);
        AgentRunQueryService runQueries = mock(AgentRunQueryService.class);
        AgentRunReplayService replay = mock(AgentRunReplayService.class);
        AgentScopePipelineRunService svc = service(budget, runQueries, replay);
        ChannelPipelineBudget.RunPermit permit = permit();

        // start 一直未返回 runId，模拟「客户端在 run 创建前断开」
        Disposable d = svc.startAndStream(100L, binder(svc, permit), Mono.never()).subscribe();
        d.dispose();

        verify(budget, times(1)).releaseRun(permit);
        verify(budget, never()).bindRunId(any(), anyString(), any(), anyLong());
    }
}
