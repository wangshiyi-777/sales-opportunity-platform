package com.company.sales.module.channel.util;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;

import java.net.URI;
import java.util.Locale;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 用户可填的外部链接校验（四期安全修复）。
 *
 * <p>背景：投标公告等表允许用户填写 URL，前端直接用 `:href="row.url"` 渲染。
 * 如果存进 `javascript:alert(document.cookie)`，别人一点就会在当前域执行脚本；
 * 而令牌存在 localStorage，脚本能直接读走。公开链接还可能被机器人扫到，风险更高。
 *
 * <p>这里只放行 http / https，且不允许多余的协议前缀（`javascript:`、`data:`、`vbscript:` 都会被拒）。
 * 第二个尖号等控制字符也一并拒绝，避免 `http://a " onmouseover=...` 这类拼接绕过。
 */
public final class ChannelUrls {

    private ChannelUrls() {
    }

    /**
     * 校验并返回规范化后的链接；空值原样返回 null（链接是可选字段）。
     *
     * @param url  用户填写的链接
     * @param what 出问题时提示里的字段名，如「公告链接」
     * @return 规范化后的链接
     */
    public static String requireSafe(String url, String what) {
        String value = StrUtil.trimToNull(url);
        if (value == null) {
            return null;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        // 控制字符与空白之前的字符都要干净：避免 "http://x\njavascript:..." 之类
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7f || c == '<' || c == '>' || c == '"' || c == '\'' || c == '`') {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), what + "含有不允许的字符");
            }
        }
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), what + "必须以 http:// 或 https:// 开头");
        }
        try {
            URI uri = URI.create(value);
            String host = uri.getHost();
            if (StrUtil.isBlank(host)) {
                throw new ServiceException(INVALID_CONFIGURATION.getCode(), what + "不是有效地址");
            }
        } catch (IllegalArgumentException invalid) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), what + "不是有效地址");
        }
        return value;
    }

    /**
     * 渲染前判断：这个链接能不能安全地放进 href（历史数据里可能已经存了脏值）。
     */
    public static boolean isSafe(String url) {
        String value = StrUtil.trimToNull(url);
        if (value == null) {
            return false;
        }
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }
}
