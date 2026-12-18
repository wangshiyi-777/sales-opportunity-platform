package com.company.sales.module.channel.service.dev;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * R9-09：研发日志错误分类（{@link DevErrorHint}）纯函数分类正确性。
 *
 * 每一条分支都对应一个真实的线上故障场景，误判会把「服务器资源紧张」说成「没装 git」，
 * 所以既验证命中，也验证不同类别之间不串味。
 */
class DevErrorHintTest {

    @Test
    void 空错误归为未知() {
        assertEquals("未知错误", DevErrorHint.of(null).reason());
        assertEquals("未知错误", DevErrorHint.of("").reason());
        assertEquals("未知错误", DevErrorHint.of("   ").reason());
    }

    @Test
    void codeup_401_令牌失效() {
        DevErrorHint.Hint h = DevErrorHint.of("codeup 401 Unauthorized TOKEN");
        assertEquals("令牌失效或过期", h.reason());
        assertTrue(h.hint().contains("更换令牌"));
    }

    @Test
    void 令牌过期中文() {
        assertEquals("令牌失效或过期", DevErrorHint.of("令牌已过期").reason());
    }

    @Test
    void forbidden_仓库无读权限() {
        assertEquals("令牌对这个仓库没有读权限", DevErrorHint.of("HTTP 403 Forbidden").reason());
    }

    @Test
    void notFound_仓库删除或改名() {
        assertEquals("仓库已删除或改名", DevErrorHint.of("404 Not Found").reason());
    }

    @Test
    void posix_spawn_资源紧张不是没装git() {
        DevErrorHint.Hint h = DevErrorHint.of(
                "Cannot run program \"git\" (in directory \"/tmp/x\"): error=11, "
                        + "posix_spawn failed, error: 11 (Resource temporarily unavailable)");
        assertEquals("服务器进程/资源紧张，git 起不来", h.reason(),
                "线上真实故障是进程数触顶，不能被误报成没装 git");
    }

    @Test
    void 代码副本被清理() {
        assertEquals("代码副本不在了（可能被清理）",
                DevErrorHint.of("代码副本目录不存在（可能已被清理）").reason());
    }

    @Test
    void 服务器找不到git程序() {
        assertEquals("服务器没装 git，无法拉取代码副本",
                DevErrorHint.of("服务器找不到 git 程序").reason());
    }

    @Test
    void command_not_found_没装git() {
        assertEquals("服务器没装 git，无法拉取代码副本", DevErrorHint.of("git: command not found").reason());
    }

    @Test
    void 数据库锁等待() {
        assertEquals("数据库读写失败或等待超时",
                DevErrorHint.of("java.sql.SQLException: Lock wait timeout exceeded").reason());
    }

    @Test
    void 超时或网络不通() {
        assertEquals("Codeup 响应慢或网络不通", DevErrorHint.of("read timed out").reason());
    }

    @Test
    void 余额不足() {
        assertEquals("模型余额不足", DevErrorHint.of("402 Insufficient balance").reason());
    }

    @Test
    void 限流() {
        assertEquals("模型限流", DevErrorHint.of("429 Too Many Requests").reason());
    }

    @Test
    void 密钥失效() {
        assertEquals("模型密钥失效", DevErrorHint.of("Invalid API key").reason());
    }

    @Test
    void 磁盘不足() {
        assertEquals("服务器磁盘空间不足", DevErrorHint.of("No space left on device").reason());
    }

    @Test
    void 仓库过大() {
        assertEquals("仓库过大", DevErrorHint.of("仓库大小超过上限，过大").reason());
    }

    @Test
    void hint_永不为空() {
        // 任何分类都必须给出「怎么办」，前端不能出现空提示
        for (String err : new String[] {null, "", "401 TOKEN", "403", "404", "whatever weird"}) {
            assertFalse(DevErrorHint.of(err).hint().isBlank(), "hint 不能为空：" + err);
        }
    }
}
