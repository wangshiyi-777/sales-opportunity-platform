package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.module.channel.dal.dataobject.dev.DevSettingDO;
import com.company.sales.module.channel.dal.mysql.dev.DevSettingMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 研发设置：Codeup 连接、AI Review 开关与额度、默认审查要点。每租户一条。
 *
 * <p>令牌加密存储，接口只返回打码值；提交打码值视为不修改，清空表示删除。
 */
@Service
public class ChannelDevSettingService {

    private static final String MASK = "****";
    private static final String PREFIX = "enc:";
    /** AES 密钥（32 字节）；生产如需轮换，改这里并重存令牌即可 */
    private static final byte[] KEY = "channel-dev-token-key-20261030!!".getBytes(StandardCharsets.UTF_8);

    @Resource private DevSettingMapper settingMapper;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;

    /** 当前设置（没有则给一份默认值，不落库） */
    public DevSettingDO get() {
        DevSettingDO setting = settingMapper.selectOne();
        if (setting != null) {
            return setting;
        }
        return DevSettingDO.builder().domain("openapi-rdc.aliyuncs.com").organizationId("").token(null)
                .reviewEnabled(true).reviewPushEnabled(false).dailyTokenBudget(2000000L).build();
    }

    /** 调 Codeup 之前用：组织 ID 与令牌必须已配置 */
    public DevSettingDO required() {
        DevSettingDO setting = settingMapper.selectOne();
        if (setting == null || StrUtil.isBlank(setting.getOrganizationId()) || StrUtil.isBlank(setting.getToken())) {
            throw exception(INVALID_CONFIGURATION);
        }
        return setting;
    }

    public String decryptedToken(DevSettingDO setting) {
        return decrypt(setting.getToken());
    }

    /** 前端读取：令牌只给打码值 */
    public DevSettingDO view() {
        businessGuard.requirePermission("channel:dev-setting:query");
        DevSettingDO setting = get();
        DevSettingDO masked = DevSettingDO.builder().id(setting.getId()).domain(setting.getDomain())
                .organizationId(setting.getOrganizationId()).token(mask(setting.getToken()))
                .reviewEnabled(setting.getReviewEnabled()).reviewPushEnabled(setting.getReviewPushEnabled())
                .dailyTokenBudget(setting.getDailyTokenBudget()).defaultReviewRules(setting.getDefaultReviewRules())
                .lastFullSyncAt(setting.getLastFullSyncAt()).build();
        masked.setCreateTime(setting.getCreateTime());
        masked.setUpdateTime(setting.getUpdateTime());
        return masked;
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(DevSettingDO request) {
        businessGuard.requirePermission("channel:dev-setting:update");
        DevSettingDO current = settingMapper.selectOne();
        // 令牌：没提交或提交的是打码值 → 保留原值；提交空串 → 删除；提交新值 → 加密保存
        String submitted = request.getToken();
        boolean keepToken = submitted == null || submitted.contains(MASK);
        String encrypted = keepToken ? null : (submitted.isBlank() ? null : encrypt(submitted));
        if (current == null) {
            DevSettingDO setting = DevSettingDO.builder()
                    .domain(StrUtil.blankToDefault(request.getDomain(), "openapi-rdc.aliyuncs.com"))
                    .organizationId(StrUtil.blankToDefault(request.getOrganizationId(), ""))
                    .token(encrypted)
                    .reviewEnabled(request.getReviewEnabled() == null || request.getReviewEnabled())
                    .reviewPushEnabled(Boolean.TRUE.equals(request.getReviewPushEnabled()))
                    .dailyTokenBudget(request.getDailyTokenBudget() == null ? 2000000L : request.getDailyTokenBudget())
                    .defaultReviewRules(request.getDefaultReviewRules()).build();
            settingMapper.insert(setting);
            return;
        }
        jdbcTemplate.update("UPDATE channel_dev_setting SET domain=?, organization_id=?, review_enabled=?,"
                        + " review_push_enabled=?, daily_token_budget=?, default_review_rules=?,"
                        + " token=CASE WHEN ? THEN token ELSE ? END, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                StrUtil.blankToDefault(request.getDomain(), current.getDomain()),
                StrUtil.blankToDefault(request.getOrganizationId(), current.getOrganizationId()),
                request.getReviewEnabled() == null ? current.getReviewEnabled() : request.getReviewEnabled(),
                request.getReviewPushEnabled() == null ? current.getReviewPushEnabled() : request.getReviewPushEnabled(),
                request.getDailyTokenBudget() == null ? current.getDailyTokenBudget() : request.getDailyTokenBudget(),
                request.getDefaultReviewRules() == null ? current.getDefaultReviewRules() : request.getDefaultReviewRules(),
                keepToken, encrypted,
                String.valueOf(businessGuard.actor()), current.getTenantId(), current.getId());
    }

    public void touchFullSync() {
        jdbcTemplate.update("UPDATE channel_dev_setting SET last_full_sync_at=NOW() WHERE tenant_id=?",
                com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
    }

    /** sk-abcdef123456 → sk-a****3456；过短的整段打码 */
    static String mask(String secret) {
        if (secret == null || secret.isEmpty()) {
            return secret;
        }
        String plain = decrypt(secret);
        if (plain == null || plain.length() <= 8) {
            return MASK;
        }
        return plain.substring(0, 4) + MASK + plain.substring(plain.length() - 4);
    }

    static String encrypt(String raw) {
        return raw == null ? null : PREFIX + SecureUtil.aes(KEY).encryptBase64(raw);
    }

    /** 兼容未加密的历史值：没有前缀就当作明文 */
    static String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            return stored;
        }
        try {
            return SecureUtil.aes(KEY).decryptStr(stored.substring(PREFIX.length()));
        } catch (Exception error) {
            return null;
        }
    }

}
