package com.company.sales.module.channel.service;

import com.company.sales.module.channel.service.ai.ChannelAiGuard;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.HttpClientErrorException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 失败识别：402 / 401 / 429 / 超时 / 连接失败 / 余额不足报文（熔断方案验收 8） */
class ChannelAiGuardTest {

    @Test
    void classifyByHttpStatus() {
        assertEquals(ChannelAiGuard.FailKind.NO_BALANCE,
                ChannelAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.PAYMENT_REQUIRED, "402", null, null, null)));
        assertEquals(ChannelAiGuard.FailKind.AUTH,
                ChannelAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.UNAUTHORIZED, "401", null, null, null)));
        assertEquals(ChannelAiGuard.FailKind.RATE_LIMIT,
                ChannelAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.TOO_MANY_REQUESTS, "429", null, null, null)));
        assertEquals(ChannelAiGuard.FailKind.SERVER,
                ChannelAiGuard.classify(HttpClientErrorException.create(
                        org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "500", null, null, null)));
    }

    @Test
    void classifyByMessage() {
        // DeepSeek 余额不足的真实报文
        assertEquals(ChannelAiGuard.FailKind.NO_BALANCE, ChannelAiGuard.classify(
                new RuntimeException("Error code: 402 - {\"error\":{\"message\":\"Insufficient Balance\"}}")));
        assertEquals(ChannelAiGuard.FailKind.TIMEOUT, ChannelAiGuard.classify(new RuntimeException("request timed out")));
        assertEquals(ChannelAiGuard.FailKind.NETWORK,
                ChannelAiGuard.classify(new RuntimeException("Connection refused: connect")));
    }

    @Test
    void fatalKindsStopImmediately() {
        assertEquals(true, ChannelAiGuard.FailKind.NO_BALANCE.fatal());
        assertEquals(true, ChannelAiGuard.FailKind.AUTH.fatal());
        assertEquals(true, ChannelAiGuard.FailKind.BLOCKED.fatal());
        assertEquals(false, ChannelAiGuard.FailKind.RATE_LIMIT.fatal());
        assertEquals(false, ChannelAiGuard.FailKind.PARSE.fatal());
    }
}
