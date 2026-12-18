package com.company.sales.framework.tracer.core.filter;

import com.company.sales.framework.common.util.monitor.TracerUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * Trace 过滤器，打印 traceId 到 header 中返回
 *
 * @author 渠道商机管理平台
 */
public class TraceFilter extends OncePerRequestFilter {

    /**
     * Header 名 - 链路追踪编号
     */
    private static final String HEADER_NAME_TRACE_ID = "trace-id";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        // 设置响应 traceId
        // 未接入 opentelemetry 时 traceId 为空，不写空头，避免与 web 层 TraceIdFilter 重复出现空的 trace-id
        String traceId = TracerUtils.getTraceId();
        if (traceId != null && !traceId.isBlank()) {
            response.setHeader(HEADER_NAME_TRACE_ID, traceId);
        }
        // 继续过滤
        chain.doFilter(request, response);
    }

}
