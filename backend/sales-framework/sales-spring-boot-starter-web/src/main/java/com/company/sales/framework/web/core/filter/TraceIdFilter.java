package com.company.sales.framework.web.core.filter;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 轻量 trace-id 过滤器（R8-05）。
 *
 * <p>线上未装配 opentelemetry，导致 500 响应体与响应头都没有任何可用来定位日志的编号。
 * 这里不引入 opentelemetry，只在请求进入时生成（或复用调用方带来的）一个短 trace-id：
 * <ul>
 *   <li>写入日志 MDC，logback 模板可按需输出；</li>
 *   <li>写入响应头 {@code trace-id}，前端与网关可直接拿到；</li>
 *   <li>写入请求属性，{@code GlobalExceptionHandler} 在 500 响应体里回带给用户。</li>
 * </ul>
 */
public class TraceIdFilter extends OncePerRequestFilter {

    /** 响应头与请求属性名（GlobalExceptionHandler 复用同一个常量） */
    public static final String TRACE_ID_HEADER = "trace-id";
    public static final String TRACE_ID_ATTRIBUTE = TraceIdFilter.class.getName() + ".traceId";
    /** 入站 trace-id 白名单：只允许字母数字与 - _，防止 CRLF / 日志注入 */
    private static final java.util.regex.Pattern SAFE_TRACE = java.util.regex.Pattern.compile("^[A-Za-z0-9_-]{1,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 调用方已带（网关 / SDK）则复用，否则生成短 id
        String inbound = request.getHeader(TRACE_ID_HEADER);
        String traceId = StrUtil.isNotBlank(inbound) && SAFE_TRACE.matcher(inbound).matches()
                ? inbound : IdUtil.fastSimpleUUID();
        request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        MDC.put("traceId", traceId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("traceId");
        }
    }
}
