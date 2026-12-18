package com.company.sales.module.channel.service;

import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 失败识别：402 / 401 / 429 / 超时 / 连接失败 / 余额不足报文（熔断方案验收 8） */
class AfvAiGuardTest {

    @Test
    void classifyByHttpStatus() {
        assertEquals(AfvAiGuard.FailKind.NO_BALANCE,
                AfvAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.PAYMENT_REQUIRED, "402", null, null, null)));
        assertEquals(AfvAiGuard.FailKind.AUTH,
                AfvAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "401", null, null, null)));
        assertEquals(AfvAiGuard.FailKind.RATE_LIMIT,
                AfvAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "429", null, null, null)));
        assertEquals(AfvAiGuard.FailKind.SERVER,
                AfvAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "500", null, null, null)));
    }

    @Test
    void classifyByMessage() {
        // DeepSeek 余额不足的真实报文
        assertEquals(AfvAiGuard.FailKind.NO_BALANCE, AfvAiGuard.classify(
                new RuntimeException("Error code: 402 - {\"error\":{\"message\":\"Insufficient Balance\"}}")));
        assertEquals(AfvAiGuard.FailKind.TIMEOUT, AfvAiGuard.classify(new RuntimeException("request timed out")));
        assertEquals(AfvAiGuard.FailKind.NETWORK,
                AfvAiGuard.classify(new RuntimeException("Connection refused: connect")));
    }

    @Test
    void fatalKindsStopImmediately() {
        assertEquals(true, AfvAiGuard.FailKind.NO_BALANCE.fatal());
        assertEquals(true, AfvAiGuard.FailKind.AUTH.fatal());
        assertEquals(true, AfvAiGuard.FailKind.BLOCKED.fatal());
        assertEquals(false, AfvAiGuard.FailKind.RATE_LIMIT.fatal());
        assertEquals(false, AfvAiGuard.FailKind.PARSE.fatal());
    }

    private static AfvAiGuard guardWithMockDb() {
        AfvAiGuard guard = new AfvAiGuard();
        org.springframework.jdbc.core.JdbcTemplate jdbc = org.mockito.Mockito.mock(org.springframework.jdbc.core.JdbcTemplate.class);
        org.mockito.Mockito.when(jdbc.queryForList(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.<Object[]>any())).thenReturn(java.util.List.of());
        org.springframework.test.util.ReflectionTestUtils.setField(guard, "jdbcTemplate", jdbc);
        return guard;
    }

    @SuppressWarnings("unchecked")
    private static void backdate(AfvAiGuard guard, Long modelId, long minutes) {
        java.util.Map<Long, Long> openedAt = (java.util.Map<Long, Long>)
                org.springframework.test.util.ReflectionTestUtils.getField(guard, "breakerOpenedAt");
        openedAt.put(modelId, System.currentTimeMillis() - minutes * 60_000L);
    }

    /** 超时熔断 10 分钟后自动放一个试探请求；试探成功自动恢复（12-12 熔断后 AI 停了 5 天的回归） */
    @Test
    void softFailureBreakerHalfOpensAndRecovers() {
        AfvAiGuard guard = guardWithMockDb();
        for (int i = 0; i < 5; i++) {
            guard.onFailure(5L, AfvAiGuard.FailKind.TIMEOUT, "Model request timeout after PT5M");
        }
        assertTrue(guard.blocked(5L), "连续 5 次超时应熔断");
        backdate(guard, 5L, 11);
        assertFalse(guard.peekBlocked(5L), "满冷却期后队列判断不应再被挡");
        assertTrue(guard.peekBlocked(5L) == false && !guard.blocked(5L), "满冷却期：放行一个试探请求");
        assertTrue(guard.blocked(5L), "试探进行中：其它请求继续挡住");
        guard.onSuccess(5L);
        assertFalse(guard.blocked(5L), "试探成功：熔断自动关闭");
    }

    @Test
    void halfOpenProbeFailureReopens() {
        AfvAiGuard guard = guardWithMockDb();
        for (int i = 0; i < 5; i++) {
            guard.onFailure(6L, AfvAiGuard.FailKind.SERVER, "500");
        }
        backdate(guard, 6L, 11);
        assertFalse(guard.blocked(6L));
        guard.onFailure(6L, AfvAiGuard.FailKind.TIMEOUT, "timeout");
        assertTrue(guard.blocked(6L), "试探失败：重新熔断，冷却期重新计算");
    }

    @Test
    void fatalBreakerNeverAutoRecovers() {
        AfvAiGuard guard = guardWithMockDb();
        guard.onFailure(7L, AfvAiGuard.FailKind.NO_BALANCE, "402");
        backdate(guard, 7L, 60);
        assertTrue(guard.blocked(7L), "余额不足必须人工充值后手动恢复");
        assertTrue(guard.peekBlocked(7L));
    }
}
