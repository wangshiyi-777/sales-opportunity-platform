package com.company.sales.module.agent.service.ai.proxy;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.agent.common.BusinessException;
import com.company.sales.module.agent.entity.ai.ApiConfig;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.OkHttpTransport;
import io.agentscope.core.model.transport.ProxyConfig;
import io.agentscope.core.model.transport.ProxyType;
import okhttp3.OkHttpClient;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.time.Duration;
import java.util.Locale;

/**
 * AI 提供商出站代理工具。
 * <p>
 * 代理配置挂在 {@link ApiConfig} 上，便于按不同供应商使用不同线路。
 * 移植阶段仅保留 OkHttp 与 AgentScope 传输链路所需的代理能力，
 * 已移除 Spring AI / Reactor Netty / Google HTTP 相关分支。
 */
public final class AiProxySupport {

    public static final String TYPE_NONE = "none";
    public static final String TYPE_HTTP = "http";
    public static final String TYPE_SOCKS5 = "socks5";

    private AiProxySupport() {
    }

    public static String normalizeProxyType(String proxyType) {
        if (StrUtil.isBlank(proxyType)) {
            return TYPE_NONE;
        }
        String normalized = proxyType.trim().toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        return switch (normalized) {
            case "http", "https" -> TYPE_HTTP;
            case "socks", "socks5" -> TYPE_SOCKS5;
            case "none", "off", "disabled" -> TYPE_NONE;
            default -> normalized;
        };
    }

    public static boolean isSupportedProxyType(String proxyType) {
        String normalized = normalizeProxyType(proxyType);
        return TYPE_HTTP.equals(normalized) || TYPE_SOCKS5.equals(normalized);
    }

    public static boolean isEnabled(ApiConfig apiConfig) {
        return resolveNullable(apiConfig) != null;
    }

    public static Proxy javaProxyOrNull(ApiConfig apiConfig) {
        ProxySettings settings = resolveNullable(apiConfig);
        return settings == null ? null : settings.toJavaProxy();
    }

    public static OkHttpClient.Builder applyToOkHttp(OkHttpClient.Builder builder, ApiConfig apiConfig) {
        ProxySettings settings = resolveNullable(apiConfig);
        if (settings != null) {
            builder.proxy(settings.toJavaProxy());
            if (settings.hasHttpCredentials()) {
                builder.proxyAuthenticator((route, response) -> {
                    if (response.request().header("Proxy-Authorization") != null) {
                        return null;
                    }
                    return response.request().newBuilder()
                            .header("Proxy-Authorization", settings.basicProxyAuthorization())
                            .build();
                });
            }
        }
        return builder;
    }

    public static OkHttpClient okHttpClient(OkHttpClient baseClient, ApiConfig apiConfig) {
        if (!isEnabled(apiConfig)) {
            return baseClient;
        }
        return applyToOkHttp(baseClient.newBuilder(), apiConfig).build();
    }

    public static ProxyConfig agentScopeProxyConfig(ApiConfig apiConfig) {
        ProxySettings settings = resolveNullable(apiConfig);
        if (settings == null) {
            return null;
        }
        ProxyConfig.Builder proxyBuilder = ProxyConfig.builder()
                .type(settings.toAgentScopeProxyType())
                .host(settings.host())
                .port(settings.port());
        if (settings.hasCredentials()) {
            proxyBuilder.username(settings.username());
            proxyBuilder.password(settings.passwordOrEmpty());
        }
        return proxyBuilder.build();
    }

    public static io.agentscope.core.model.transport.HttpTransport agentScopeHttpTransport(ApiConfig apiConfig) {
        ProxyConfig proxyConfig = agentScopeProxyConfig(apiConfig);
        HttpTransportConfig.Builder transportBuilder = HttpTransportConfig.builder()
                .connectTimeout(Duration.ofMinutes(1))
                .readTimeout(Duration.ofMinutes(25))
                .writeTimeout(Duration.ofSeconds(60));
        if (proxyConfig != null) {
            transportBuilder.proxy(proxyConfig);
        }
        HttpTransportConfig transportConfig = transportBuilder.build();
        return OkHttpTransport.builder().config(transportConfig).build();
    }

    private static ProxySettings resolveNullable(ApiConfig apiConfig) {
        if (apiConfig == null) {
            return null;
        }
        String type = normalizeProxyType(apiConfig.getProxyType());
        if (TYPE_NONE.equals(type)) {
            return null;
        }
        if (!isSupportedProxyType(type)) {
            throw new BusinessException("不支持的代理类型: " + apiConfig.getProxyType());
        }
        if (StrUtil.isBlank(apiConfig.getProxyHost())) {
            throw new BusinessException("启用代理时代理主机不能为空");
        }
        Integer port = apiConfig.getProxyPort();
        if (port == null || port <= 0 || port > 65535) {
            throw new BusinessException("启用代理时代理端口必须在 1-65535 之间");
        }
        return new ProxySettings(type, apiConfig.getProxyHost().trim(), port,
                StrUtil.trim(apiConfig.getProxyUsername()), apiConfig.getProxyPassword());
    }

    private record ProxySettings(String type, String host, int port, String username, String password) {

        private boolean hasCredentials() {
            return StrUtil.isNotBlank(username);
        }

        private boolean hasHttpCredentials() {
            return TYPE_HTTP.equals(type) && hasCredentials();
        }

        private String passwordOrEmpty() {
            return password == null ? "" : password;
        }

        private String basicProxyAuthorization() {
            String credentials = username + ":" + passwordOrEmpty();
            return "Basic " + java.util.Base64.getEncoder()
                    .encodeToString(credentials.getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        }

        private Proxy toJavaProxy() {
            Proxy.Type javaType = TYPE_HTTP.equals(type) ? Proxy.Type.HTTP : Proxy.Type.SOCKS;
            return new Proxy(javaType, new InetSocketAddress(host, port));
        }

        private ProxyType toAgentScopeProxyType() {
            return TYPE_HTTP.equals(type) ? ProxyType.HTTP : ProxyType.SOCKS5;
        }
    }
}
