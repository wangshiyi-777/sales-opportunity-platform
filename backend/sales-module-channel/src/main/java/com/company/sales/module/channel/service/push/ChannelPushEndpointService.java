package com.company.sales.module.channel.service.push;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.dal.dataobject.push.PushEndpointDO;
import com.company.sales.module.channel.dal.mysql.push.PushEndpointMapper;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 推送端点：仅本人增删改查。
 *
 * <p>webhook_url 与 sign_secret 走 EncryptTypeHandler 加密落库；对外只回显「主机名 + 末尾 4 位」，绝不吐明文。
 */
@Service
public class ChannelPushEndpointService {

    static final Set<String> PLATFORMS = Set.of("wecom", "feishu", "dingtalk");

    @Resource
    private PushEndpointMapper endpointMapper;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelPushSender sender;

    /** 本人全部端点（打码） */
    public List<PushEndpointDO> mine() {
        Long actor = businessGuard.actor();
        List<PushEndpointDO> masked = new ArrayList<>();
        for (PushEndpointDO endpoint : endpointMapper.selectByUserId(actor)) {
            masked.add(maskView(endpoint));
        }
        return masked;
    }

    /** 本人某平台的端点（内部用，含明文） */
    public PushEndpointDO findByUserAndPlatform(Long userId, String platform) {
        return endpointMapper.selectByUserAndPlatform(userId, platform);
    }

    /** 全部启用的端点（摘要推送用，含明文） */
    public List<PushEndpointDO> enabledAll() {
        return endpointMapper.selectEnabled();
    }

    /** 本人新增或更新某平台端点；更新时校验 lockVersion 乐观锁，打码值回传视为不修改 */
    @Transactional(rollbackFor = Exception.class)
    public Long upsert(PushEndpointDO request) {
        Long actor = businessGuard.actor();
        String platform = StrUtil.trimToNull(request.getPlatform());
        if (platform == null || !PLATFORMS.contains(platform)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "推送平台只能是企微、飞书或钉钉");
        }
        PushEndpointDO current = endpointMapper.selectByUserAndPlatform(actor, platform);
        String webhook = StrUtil.trimToNull(request.getWebhookUrl());
        if (webhook != null && webhook.contains("...")) {
            webhook = null;
        }
        // 保存时就按发送同一口径校验（https + 白名单主机），与角色群推送一致；
        // 旧实现只在发送时拦，用户能存下一个永远发不出去的地址（e2e-full P2-2）
        if (webhook != null && !sender.allowedHost(webhook)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "Webhook 必须是 https 且是企业微信 / 飞书 / 钉钉的官方地址");
        }
        String secret = StrUtil.trimToNull(request.getSignSecret());
        if (secret != null && secret.contains("...")) {
            secret = null;
        }
        if (current == null) {
            if (webhook == null) {
                throw new com.company.sales.framework.common.exception.ServiceException(
                        INVALID_CONFIGURATION.getCode(), "请填写 Webhook 地址");
            }
            PushEndpointDO created = PushEndpointDO.builder()
                    .userId(actor).platform(platform)
                    .webhookUrl(webhook).signSecret(secret)
                    .enabled(request.getEnabled() == null || request.getEnabled())
                    .lockVersion(0).build();
            endpointMapper.insert(created);
            return created.getId();
        }
        if (!java.util.Objects.equals(actor, current.getUserId())) {
            throw exception(BUSINESS_ACCESS_DENIED);
        }
        int expected = businessGuard.version(request.getLockVersion(), current.getLockVersion());
        PushEndpointDO update = PushEndpointDO.builder()
                .id(current.getId())
                .enabled(request.getEnabled() == null ? current.getEnabled() : request.getEnabled())
                .lockVersion(expected + 1).build();
        if (webhook != null) {
            update.setWebhookUrl(webhook);
        }
        if (secret != null) {
            update.setSignSecret(secret);
        }
        if (endpointMapper.updateById(update) != 1) {
            throw exception(VERSION_CONFLICT);
        }
        return current.getId();
    }

    /** 本人发一条「无业务数据」的测试消息，验证 Webhook 是否通 */
    public String test(String platform) {
        Long actor = businessGuard.actor();
        String target = StrUtil.trimToNull(platform);
        PushEndpointDO endpoint = target == null
                ? endpointMapper.selectByUserId(actor).stream().findFirst().orElse(null)
                : endpointMapper.selectByUserAndPlatform(actor, target);
        if (endpoint == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    INVALID_CONFIGURATION.getCode(), "还没有配置推送地址");
        }
        ChannelPushSender.SendResult result = sender.send(endpoint,
                "【推送测试】\n这是一条测试消息，不含任何业务数据。收到即表示推送配置可用。");
        return result.ok() ? "已发送" : result.message();
    }

    /** 打码：只留主机名 + 末尾 4 位 */
    static PushEndpointDO maskView(PushEndpointDO source) {
        PushEndpointDO view = PushEndpointDO.builder()
                .id(source.getId()).userId(source.getUserId()).platform(source.getPlatform())
                .enabled(source.getEnabled()).lastStatus(source.getLastStatus())
                .lastTime(source.getLastTime()).lockVersion(source.getLockVersion())
                .webhookUrl(maskWebhook(source.getWebhookUrl()))
                .signSecret(StrUtil.isBlank(source.getSignSecret()) ? null : "...")
                .build();
        view.setCreateTime(source.getCreateTime());
        view.setUpdateTime(source.getUpdateTime());
        return view;
    }

    static String maskWebhook(String url) {
        String value = StrUtil.trimToNull(url);
        if (value == null) {
            return null;
        }
        String host;
        try {
            host = URI.create(value).getHost();
        } catch (IllegalArgumentException invalid) {
            host = null;
        }
        String tail = value.length() <= 4 ? value : value.substring(value.length() - 4);
        String lowerHost = host == null ? "未知地址" : host.toLowerCase(Locale.ROOT);
        return lowerHost + "/..." + tail;
    }
}
