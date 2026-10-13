package com.company.sales.module.channel.framework.web;

import com.company.sales.framework.common.pojo.CommonResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.DUPLICATE_BUSINESS_KEY;

/**
 * 渠道模块唯一键冲突处理。
 *
 * 说明：唯一键冲突（code / installment_no / version_no / request_key 等）此前会冒泡为 500 系统异常。
 * 由于 sales-framework 的 web starter 未依赖 spring-tx（{@link DuplicateKeyException} 所在包），
 * 不便在框架 GlobalExceptionHandler 中处理，故在渠道模块内统一翻译为业务错误码。
 * 该处理器仅匹配 DuplicateKeyException，比框架的 Exception 兜底更具体，不影响其它异常处理。
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class ChannelDuplicateKeyExceptionHandler {

    @ExceptionHandler(DuplicateKeyException.class)
    public CommonResult<?> duplicateKeyExceptionHandler(DuplicateKeyException ex) {
        log.warn("[duplicateKeyExceptionHandler][渠道业务唯一键冲突]", ex);
        return CommonResult.error(DUPLICATE_BUSINESS_KEY.getCode(), DUPLICATE_BUSINESS_KEY.getMsg());
    }
}
