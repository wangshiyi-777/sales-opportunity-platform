package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 后台智能体的系统账号。
 *
 * <p>融光要求「发起运行必须有真实登录用户」（{@code userId > 0}），定时任务 / 排队表没有登录态，
 * 所以给每个租户配一个**只读**的系统账号，用它发起运行。
 *
 * <p>配置：
 * <pre>
 * channel:
 *   agent:
 *     system-user-id: 1          # 默认系统账号（单租户够用）
 *     system-user-ids: "1:100,2:200"   # 可选，按租户覆盖
 * </pre>
 *
 * <p>没配（0）时后台任务直接跳过，不硬跑。
 */
@Slf4j
@Component
public class ChannelAgentSystemAccount {

    @Value("${channel.agent.system-user-id:0}")
    private long defaultUserId = 0L;

    /** 形如 {@code "1:100,2:200"}：租户编号 -> 该租户的系统账号 */
    @Value("${channel.agent.system-user-ids:}")
    private String tenantUserIds = "";

    private volatile Map<Long, Long> byTenant;

    /** 当前租户的系统账号；没配返回 0 */
    public long systemUserId() {
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId != null) {
            Long scoped = byTenant().get(tenantId);
            if (scoped != null && scoped > 0) {
                return scoped;
            }
        }
        return defaultUserId;
    }

    /** 没配系统账号就抛错——调用方应先 {@link #isConfigured()} 判断，或由任务直接跳过 */
    public long requireSystemUserId() {
        long userId = systemUserId();
        if (userId <= 0) {
            throw new IllegalStateException(
                    "没有配置后台智能体系统账号（channel.agent.system-user-id），无法发起后台运行");
        }
        return userId;
    }

    public boolean isConfigured() {
        return systemUserId() > 0;
    }

    /** 某个用户编号是不是「当前租户」的系统账号（人看系统运行的租户校验用） */
    public boolean isSystemAccountOfCurrentTenant(Long userId) {
        if (userId == null) {
            return false;
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId != null) {
            Long scoped = byTenant().get(tenantId);
            if (scoped != null && scoped > 0) {
                return scoped.equals(userId);
            }
        }
        return defaultUserId > 0 && defaultUserId == userId;
    }

    private Map<Long, Long> byTenant() {
        Map<Long, Long> cached = byTenant;
        if (cached != null) {
            return cached;
        }
        Map<Long, Long> parsed = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(tenantUserIds)) {
            for (String pair : tenantUserIds.split(",")) {
                String[] parts = pair.trim().split(":");
                if (parts.length != 2) {
                    continue;
                }
                try {
                    parsed.put(Long.parseLong(parts[0].trim()), Long.parseLong(parts[1].trim()));
                } catch (NumberFormatException invalid) {
                    log.warn("[ChannelAgentSystemAccount][忽略非法租户账号配置：{}]", pair);
                }
            }
        }
        byTenant = parsed;
        return parsed;
    }
}
