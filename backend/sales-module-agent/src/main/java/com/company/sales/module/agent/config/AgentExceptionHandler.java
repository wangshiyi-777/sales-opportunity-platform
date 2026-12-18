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
    public CommonResult<?> handleBusinessException(BusinessException exception) {
        log.info("[agent][业务异常] {} {}", exception.getCode(), exception.getMessage());
        Integer code = exception.getCode() == null || exception.getCode() == 0 ? 500 : exception.getCode();
        return CommonResult.error(code, exception.getMessage());
    }

    /** F-16：AI 对话触发频率/并发/日配额闸门，返回 429 + 可读提示，前端据此提示用户 */
    @ExceptionHandler(com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException.class)
    public CommonResult<?> handleBudgetExceeded(
            com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BudgetExceededException exception) {
        log.info("[agent][AI 频控] {}", exception.getMessage());
        return CommonResult.error(com.company.sales.module.agent.service.ai.ChannelPipelineBudget.BUDGET_EXCEEDED_CODE,
                exception.getMessage());
    }
}
