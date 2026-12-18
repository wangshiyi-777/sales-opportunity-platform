package com.company.sales.module.agent.config;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.module.agent.common.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Agent 运行层的业务异常（确认已过期、决定不一致、消息为空等）转换为统一的 CommonResult，
 * 让前端看到具体原因，而不是全局处理器的「系统异常」。
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AgentExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public org.springframework.http.ResponseEntity<CommonResult<?>> handleBusinessException(BusinessException exception) {
        log.info("[agent][业务异常] {} {}", exception.getCode(), exception.getMessage());
        Integer code = exception.getCode() == null || exception.getCode() == 0 ? 500 : exception.getCode();
        return json(CommonResult.error(code, exception.getMessage()));
    }

    /**
     * 流式接口的请求头是 Accept: text/event-stream，直接返回 CommonResult 会因「没有可接受的格式」再抛一次，
     * 最后落到 /error 被安全过滤器改写成 401「账号未登录」——前端于是显示「登录已过期」，真实原因
     * （如「未配置默认对话模型」）被吞掉。这里固定以 JSON 写回，前端按 code/msg 提示真实原因。
     */
    private static org.springframework.http.ResponseEntity<CommonResult<?>> json(CommonResult<?> body) {
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .body(body);
    }

    /** F-16：AI 对话触发频率/并发/日配额闸门，返回 429 + 可读提示，前端据此提示用户 */
    @ExceptionHandler(com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException.class)
    public org.springframework.http.ResponseEntity<CommonResult<?>> handleBudgetExceeded(
            com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException exception) {
        log.info("[agent][AI 频控] {}", exception.getMessage());
        return json(CommonResult.error(com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BUDGET_EXCEEDED_CODE,
                exception.getMessage()));
    }
}
