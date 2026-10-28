package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.codec.Base64;
import cn.hutool.crypto.Mode;
import cn.hutool.crypto.Padding;
import cn.hutool.crypto.symmetric.AES;
import com.company.sales.module.channel.controller.admin.dev.vo.DevSettingTestReqVO;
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
    private static final String PREFIX = "enc1:";
    /** 只允许把令牌发到阿里云域名 */
    private static final java.util.regex.Pattern DOMAIN = java.util.regex.Pattern.compile(
            "^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)*\\.aliyuncs\\.com$");

    /** 密钥来自部署环境变量（32 字节），不写死在代码里；没配就不允许保存/读取令牌 */
    @org.springframework.beans.factory.annotation.Value("${channel.dev.token-key:}")
    private String tokenKey;

    @Resource private DevSettingMapper settingMapper;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private CodeupClient codeupClient;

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
        validateDomain(request.getDomain());
        DevSettingDO current = settingMapper.selectOne();
        ChannelDevRunLogService.DevLog log = runLogService.op("update_setting");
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
            log.content("域名", setting.getDomain())
                    .content("组织", setting.getOrganizationId())
                    .content("令牌", "已更换")
                    .success("保存研发设置");
            return;
        }
        // 副本上限硬顶 18GB，调不上去
        long quotaMb = request.getMirrorQuotaMb() == null ? current.getMirrorQuotaMb() == null
                ? 15 * 1024L : current.getMirrorQuotaMb() : Math.min(request.getMirrorQuotaMb(), 18 * 1024L);
        // 注意：不要写成三元表达式，Integer 与 int 混用会自动拆箱，null 会 NPE
        Integer deepConcurrency = current.getDeepConcurrency() == null ? 2 : current.getDeepConcurrency();
        if (request.getDeepConcurrency() != null) {
            deepConcurrency = Math.max(1, Math.min(request.getDeepConcurrency(), 8));
        }
        Long deepTokenLimit = current.getDeepTokenLimit() == null ? 300_000L : current.getDeepTokenLimit();
        if (request.getDeepTokenLimit() != null) {
            deepTokenLimit = Math.max(10_000L, request.getDeepTokenLimit());
        }
        jdbcTemplate.update("UPDATE channel_dev_setting SET domain=?, organization_id=?, review_enabled=?,"
                        + " review_push_enabled=?, daily_token_budget=?, default_review_rules=?,"
                        + " mirror_root=?, mirror_quota_mb=?, deep_concurrency=?, deep_token_limit=?,"
                        + " token=CASE WHEN ? THEN token ELSE ? END, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                StrUtil.blankToDefault(request.getDomain(), current.getDomain()),
                StrUtil.blankToDefault(request.getOrganizationId(), current.getOrganizationId()),
                request.getReviewEnabled() == null ? current.getReviewEnabled() : request.getReviewEnabled(),
                request.getReviewPushEnabled() == null ? current.getReviewPushEnabled() : request.getReviewPushEnabled(),
                request.getDailyTokenBudget() == null ? current.getDailyTokenBudget() : request.getDailyTokenBudget(),
                request.getDefaultReviewRules() == null ? current.getDefaultReviewRules() : request.getDefaultReviewRules(),
                StrUtil.blankToDefault(request.getMirrorRoot(), current.getMirrorRoot()), quotaMb,
                deepConcurrency, deepTokenLimit,
                keepToken, encrypted,
                String.valueOf(businessGuard.actorOrSystem()), current.getTenantId(), current.getId());
        // 研发日志：改了哪几项（令牌只写「已更换」）
        log.content("令牌", keepToken ? "未修改" : "已更换");
        if (!StrUtil.equals(request.getDomain(), current.getDomain())) {
            log.change("研发设置", "域名", current.getDomain(), request.getDomain());
        }
        if (request.getDailyTokenBudget() != null
                && !request.getDailyTokenBudget().equals(current.getDailyTokenBudget())) {
            log.change("研发设置", "每日 token 上限", current.getDailyTokenBudget(), request.getDailyTokenBudget());
        }
        if (request.getReviewEnabled() != null && !request.getReviewEnabled().equals(current.getReviewEnabled())) {
            log.change("研发设置", "审查总开关", current.getReviewEnabled(), request.getReviewEnabled());
        }
        if (request.getReviewPushEnabled() != null
                && !request.getReviewPushEnabled().equals(current.getReviewPushEnabled())) {
            log.change("研发设置", "默认分支直接推送也审", current.getReviewPushEnabled(), request.getReviewPushEnabled());
        }
        log.success("保存研发设置");
    }

    /**
     * 测试连接：优先用页面上刚填的值（不必先保存）；令牌是打码值就用已保存的。
     * 域名同样只允许 *.aliyuncs.com。
     */
    public int testConnection(DevSettingTestReqVO request) {
        try {
            int total = testConnectionInternal(request);
            runLogService.op("test_connection")
                    .content("域名", request == null ? null : request.getDomain())
                    .content("组织", request == null ? null : request.getOrganizationId())
                    .success("连接成功，能看到 " + total + " 个仓库");
            return total;
        } catch (RuntimeException error) {
            runLogService.op("test_connection")
                    .content("域名", request == null ? null : request.getDomain())
                    .fail(error.getMessage());
            throw error;
        }
    }

    private int testConnectionInternal(DevSettingTestReqVO request) {
        DevSettingDO saved = settingMapper.selectOne();
        String domain = request == null ? null : request.getDomain();
        String organizationId = request == null ? null : request.getOrganizationId();
        String token = request == null ? null : request.getToken();
        if (token != null && token.contains(MASK)) {
            token = null; // 打码值 → 用已保存的
        }
        if (StrUtil.isBlank(organizationId)) {
            organizationId = saved == null ? null : saved.getOrganizationId();
        }
        if (StrUtil.isBlank(token)) {
            token = saved == null ? null : decrypt(saved.getToken());
        }
        if (StrUtil.isBlank(domain)) {
            domain = saved == null ? null : saved.getDomain();
        }
        validateDomain(domain);
        if (StrUtil.isBlank(organizationId) || StrUtil.isBlank(token)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "请先填写组织 ID 和个人访问令牌");
        }
        return codeupClient.testConnection(domain, organizationId, token);
    }

    /** 只允许 *.aliyuncs.com：令牌不会被发到任意地址 */
    private static void validateDomain(String domain) {
        if (StrUtil.isBlank(domain)) {
            return;
        }
        if (!DOMAIN.matcher(domain.trim().toLowerCase()).matches()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "服务接入点域名只允许 *.aliyuncs.com");
        }
    }

    /**
     * 当日研发侧 AI 用量：以 channel_ai_run 为准（分析、推荐判定、审查、失败那次的用量都记在这里），
     * 避免漏算判定或失败那次的 token。
     */
    public long usedTokensToday() {
        Long used = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(input_tokens+output_tokens),0)"
                        + " FROM channel_ai_run WHERE tenant_id=? AND create_time>=CURDATE()"
                        // 只算研发这三类调用：以后业务侧 AI 助手也记用量，不能挤占研发额度
                        + " AND agent_code IN ('repo_analysis','repo_match_judge','code_review')", Long.class,
                com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
        return used == null ? 0L : used;
    }

    /** 当日用量是否已超额度 */
    /** 深度分析并发数（默认 2，最大 8） */
    public int deepConcurrency() {
        Integer value = get().getDeepConcurrency();
        return value == null || value <= 0 ? 2 : Math.min(value, 8);
    }

    /** 单仓库深度分析 token 上限（默认 30 万） */
    public long deepTokenLimit() {
        Long value = get().getDeepTokenLimit();
        return value == null || value <= 0 ? 300_000L : value;
    }

    public boolean overBudget() {
        Long budget = get().getDailyTokenBudget();
        return budget != null && budget > 0 && usedTokensToday() >= budget;
    }

    public void touchFullSync() {
        jdbcTemplate.update("UPDATE channel_dev_setting SET last_full_sync_at=NOW() WHERE tenant_id=?",
                com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId());
    }

    /** sk-abcdef123456 → sk-a****3456；过短的整段打码 */
    String mask(String secret) {
        if (secret == null || secret.isEmpty()) {
            return secret;
        }
        String plain = decrypt(secret);
        if (plain == null || plain.length() <= 8) {
            return MASK;
        }
        return plain.substring(0, 4) + MASK + plain.substring(plain.length() - 4);
    }

    /** AES-CBC，随机 IV 随密文一起存（enc1:base64(iv):base64(密文)） */
    String encrypt(String raw) {
        if (raw == null) {
            return null;
        }
        byte[] iv = RandomUtil.randomBytes(16);
        AES aes = new AES(Mode.CBC, Padding.PKCS5Padding, key(), iv);
        return PREFIX + Base64.encode(iv) + ":" + aes.encryptBase64(raw);
    }

    /** 兼容未加密的历史值：没有前缀就当作明文 */
    String decrypt(String stored) {
        if (stored == null) {
            return null;
        }
        if (!stored.startsWith(PREFIX)) {
            return stored;
        }
        try {
            String[] parts = stored.substring(PREFIX.length()).split(":", 2);
            if (parts.length != 2) {
                return null;
            }
            AES aes = new AES(Mode.CBC, Padding.PKCS5Padding, key(), Base64.decode(parts[0]));
            return aes.decryptStr(parts[1]);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private byte[] key() {
        byte[] key = StrUtil.isBlank(tokenKey) ? null : tokenKey.getBytes(StandardCharsets.UTF_8);
        if (key == null || key.length != 32) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION.getCode(),
                    "未配置 CHANNEL_DEV_TOKEN_KEY（32 字节），不能保存或读取令牌");
        }
        return key;
    }

}
