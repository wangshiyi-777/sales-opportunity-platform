package com.company.sales.module.channel.service.dev;

import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R6-13：研发令牌加密改造的回归测试（AES-GCM + KDF + 兼容旧 enc1 + 打码只露后 4 位）。
 */
class ChannelDevSettingCryptoTest {

    private static ChannelDevSettingService service(String key) {
        ChannelDevSettingService service = new ChannelDevSettingService();
        ReflectionTestUtils.setField(service, "tokenKey", key);
        return service;
    }

    private static final String KEY = "0123456789abcdef0123456789abcdef"; // 32 字节

    @Test
    void encryptIsGcmAndRoundTrips() {
        ChannelDevSettingService svc = service(KEY);
        String cipher = svc.encrypt("sk-abcdef123456");
        assertNotNull(cipher);
        assertTrue(cipher.startsWith("enc2:"), "新写入必须用 enc2 GCM 前缀");
        // 密文包含 salt:iv:密文 三段
        assertEquals(3, cipher.substring("enc2:".length()).split(":", 3).length);
        assertEquals("sk-abcdef123456", svc.decrypt(cipher));
        // 每次加密盐/IV 随机，密文不同
        assertNotEquals(cipher, svc.encrypt("sk-abcdef123456"));
    }

    @Test
    void gcmDetectsTamperedCipher() {
        ChannelDevSettingService svc = service(KEY);
        String cipher = svc.encrypt("sk-abcdef123456");
        // 篡改最后一段密文应解密失败返回 null（GCM 认证）
        String[] parts = cipher.split(":");
        String last = parts[parts.length - 1];
        char first = last.charAt(0) == 'A' ? 'B' : 'A';
        parts[parts.length - 1] = first + last.substring(1);
        assertEquals(null, svc.decrypt(String.join(":", parts)));
    }

    @Test
    void maskOnlyLeaksLastFour() {
        ChannelDevSettingService svc = service(KEY);
        String cipher = svc.encrypt("sk-abcdef123456");
        String masked = svc.mask(cipher);
        // 只露后 4 位，前面是掩码；不得出现明文的中间片段
        assertEquals("****3456", masked);
        assertFalse(masked.contains("abcdef"), "打码值不得泄露除后 4 位外的明文");
        // 过短的令牌整段打码
        assertEquals("****", svc.mask(svc.encrypt("ab")));
    }

    @Test
    void legacyPlaintextIsReadable() {
        ChannelDevSettingService svc = service(KEY);
        // 无前缀历史明文：仍可读（并在保存时才会被加密迁移）
        assertEquals("legacy-token-value", svc.decrypt("legacy-token-value"));
    }

    @Test
    void legacyEnc1CbcIsDecryptable() {
        // 构造一个旧版 enc1: AES-CBC（无 MAC），用与旧实现一致的原始密钥 + PKCS5 + 随机 IV
        ChannelDevSettingService svc = service(KEY);
        byte[] iv = cn.hutool.core.util.RandomUtil.randomBytes(16);
        cn.hutool.crypto.symmetric.AES aes = new cn.hutool.crypto.symmetric.AES(
                cn.hutool.crypto.Mode.CBC, cn.hutool.crypto.Padding.PKCS5Padding,
                KEY.getBytes(java.nio.charset.StandardCharsets.UTF_8), iv);
        String enc1 = "enc1:" + cn.hutool.core.codec.Base64.encode(iv) + ":" + aes.encryptBase64("legacy-cbc-token");
        assertEquals("legacy-cbc-token", svc.decrypt(enc1), "必须能兼容解密旧版 enc1 CBC 值");
        // 打码同样只露后 4 位
        assertEquals("****oken", svc.mask(enc1));
    }

    /**
     * R6-13：换钥后必须解不出来。
     *
     * <p>派生密钥缓存若只按 salt 记（不带部署密钥指纹），同一 JVM 里先用 A 钥解过某密文、
     * 再用 B 钥解同一密文会命中 A 的派生密钥，把本该失败的密文「解」成垃圾甚至明文。
     * 本用例在同一个 JVM 内先 A 后 B，锁死缓存键必须带密钥指纹。
     */
    @Test
    void decryptFailsAfterKeyRotationInSameJvm() {
        String cipher = service(KEY).encrypt("sk-rotation-probe");
        // 先让 A 钥算一遍（把 salt → 派生密钥写进缓存）
        assertEquals("sk-rotation-probe", service(KEY).decrypt(cipher));
        String otherKey = "fedcba9876543210fedcba9876543210";
        assertNull(service(otherKey).decrypt(cipher), "换钥后同一密文必须解不出来，不能命中旧钥派生的缓存");
    }

    /** 未配部署密钥：打码要能降级成整段掩码，不能把设置页打挂。 */
    @Test
    void maskDegradesWhenKeyMissing() {
        ChannelDevSettingService withKey = service(KEY);
        String cipher = withKey.encrypt("sk-abcdef123456");
        // 空 / 非 32 字节：deriveKey 抛配置异常，mask 必须吞掉并返回纯掩码
        assertEquals("****", service("").mask(cipher));
        assertEquals("****", service("short-key").mask(cipher));
    }

    /** 超长令牌在加密阶段就拦下：varchar(1000) 静默截断会存成永远解不开的废串。 */
    @Test
    void encryptRejectsTokenTooLongForColumn() {
        ChannelDevSettingService svc = service(KEY);
        // 200 字符仍在列宽内，可正常回环
        String ok = svc.encrypt("a".repeat(200));
        assertNotNull(ok);
        assertTrue(ok.length() <= 1000, () -> "200 字符令牌的密文不该超过列宽：" + ok.length());
        assertEquals("a".repeat(200), svc.decrypt(ok));
        // 800 字符必然超长：必须显式报配置错误，而不是写库后被截断
        ServiceException error = assertThrows(ServiceException.class, () -> svc.encrypt("a".repeat(800)));
        assertEquals(INVALID_CONFIGURATION.getCode(), error.getCode());
    }

    /** 已存密文解不出来（部署密钥变了 / 密文损坏）：decryptedToken 必须报错让用户重填，不能返回 null 去调 Codeup。 */
    @Test
    void decryptedTokenRejectsUndecryptableStoredCipher() {
        ChannelDevSettingService svc = service(KEY);
        String cipher = svc.encrypt("sk-abcdef123456");
        String[] parts = cipher.split(":");
        char first = parts[parts.length - 1].charAt(0) == 'A' ? 'B' : 'A';
        parts[parts.length - 1] = first + parts[parts.length - 1].substring(1);
        DevSettingDO tampered = DevSettingDO.builder().token(String.join(":", parts)).build();
        ServiceException error = assertThrows(ServiceException.class, () -> svc.decryptedToken(tampered));
        assertEquals(INVALID_CONFIGURATION.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("重新填写"), () -> "错误提示要指向重填而非密钥细节：" + error.getMessage());
    }

    /** 未保存过令牌：保持返回 null（不是错误），历史明文仍原样读出。 */
    @Test
    void decryptedTokenAllowsBlankAndLegacyPlaintext() {
        ChannelDevSettingService svc = service(KEY);
        assertNull(svc.decryptedToken(null));
        assertNull(svc.decryptedToken(DevSettingDO.builder().build()));
        assertNull(svc.decryptedToken(DevSettingDO.builder().token("  ").build()));
        assertEquals("legacy-token-value",
                svc.decryptedToken(DevSettingDO.builder().token("legacy-token-value").build()));
    }
}
