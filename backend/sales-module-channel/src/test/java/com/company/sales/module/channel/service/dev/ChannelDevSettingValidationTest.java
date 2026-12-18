package com.company.sales.module.channel.service.dev;

import com.company.sales.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-16 / P-17：研发设置里「令牌会被发到哪里」与「副本根目录会被 rm -rf 到哪里」两道
 * 安全护栏的纯函数校验。
 *
 * <p>这两处历史上都出过真实风险：域名曾放宽到任意 {@code *.aliyuncs.com}（可把已保存的
 * Codeup 令牌发到攻击者自己的 OSS 桶），副本根目录曾填什么用什么（可在容器内任意路径删文件）。
 * 因此把允许/拒绝的边界逐个钉死。
 */
class ChannelDevSettingValidationTest {

    private static Method method(String name, Class<?>... types) throws Exception {
        Method m = ChannelDevSettingService.class.getDeclaredMethod(name, types);
        m.setAccessible(true);
        return m;
    }

    private static void assertAccepted(String name, Object... args) throws Exception {
        Method m = method(name, String.class);
        assertDoesNotThrow(() -> m.invoke(null, args), name + " 应放行");
    }

    private static String assertRejected(String name, String value) throws Exception {
        Method m = method(name, String.class);
        Throwable error = assertThrows(java.lang.reflect.InvocationTargetException.class,
                () -> m.invoke(null, value), name + " 应拒绝 " + value);
        assertInstanceOf(ServiceException.class, error.getCause(), "必须抛业务异常而不是 NPE/透传");
        return error.getCause().getMessage();
    }

    // ---------- validateDomain：只认 Codeup 官方域名 ----------

    @Test
    void 官方域名放行() throws Exception {
        assertAccepted("validateDomain", (Object) "openapi-rdc.aliyuncs.com");
        assertAccepted("validateDomain", (Object) "letoak.codeup.aliyun.com");
        assertAccepted("validateDomain", (Object) "  Openapi-RDC.aliyuncs.com  ");
        assertAccepted("validateDomain", (Object) null);
        assertAccepted("validateDomain", (Object) "   ");
    }

    @Test
    void 非Codeup域名拒绝() throws Exception {
        String msg = assertRejected("validateDomain", "evil.oss-cn-hangzhou.aliyuncs.com");
        assertTrue(msg.contains("服务接入点域名"), msg);
        assertRejected("validateDomain", "codeup.aliyun.com.evil.com");
        assertRejected("validateDomain", "example.com");
        assertRejected("validateDomain", "https://codeup.aliyun.com");
    }

    // ---------- validateMirrorRoot：副本根目录必须在挂载卷 /opt/channel-sales/ ----------

    @Test
    void 合法副本根目录放行() throws Exception {
        assertAccepted("validateMirrorRoot", (Object) "/opt/channel-sales/repos");
        assertAccepted("validateMirrorRoot", (Object) "/opt/channel-sales/repos/a-b_c.d");
    }

    @Test
    void 空值回落到默认副本目录() throws Exception {
        Method m = method("validateMirrorRoot", String.class);
        assertEquals("/opt/channel-sales/repos", m.invoke(null, (Object) null));
        assertEquals("/opt/channel-sales/repos", m.invoke(null, (Object) "  "));
    }

    @Test
    void 系统目录与越界路径拒绝() throws Exception {
        assertRejected("validateMirrorRoot", "/");
        assertRejected("validateMirrorRoot", "/etc");
        assertRejected("validateMirrorRoot", "/opt");
        assertRejected("validateMirrorRoot", "relative/path");
        assertRejected("validateMirrorRoot", "/opt/channel-sales/../etc");
        assertRejected("validateMirrorRoot", "/opt/channel-sales//repos");
        assertRejected("validateMirrorRoot", "/tmp/repos");
        assertRejected("validateMirrorRoot", "/opt/channel-sales/repo$(rm -rf /)");
    }
}
