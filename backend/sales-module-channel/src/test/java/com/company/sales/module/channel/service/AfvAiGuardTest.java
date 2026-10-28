package com.company.sales.module.channel.service;

import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
