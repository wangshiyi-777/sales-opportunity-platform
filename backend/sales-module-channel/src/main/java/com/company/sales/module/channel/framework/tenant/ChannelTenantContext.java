package com.company.sales.module.channel.framework.tenant;

import com.company.sales.framework.tenant.core.context.TenantContextHolder;

/**
 * 渠道模块租户编号解析工具。
 *
 * <p>渠道业务表的原生 SQL 需要显式带上 tenant_id 条件，因此不能直接使用
 * {@link TenantContextHolder#getRequiredTenantId()}：当 {@code sales.tenant.enable=false}
 * （本地开发关闭多租户校验）时，框架不会写入租户上下文，直接调用会抛出空指针异常，
 * 导致渠道模块所有写操作不可用。
 *
 * <p>这里在租户上下文缺失时回退到 0：租户关闭时 MyBatis 租户拦截器不生效，新增数据
 * 的 tenant_id 取数据库默认值 0，回退值与之保持一致，读写口径统一。租户开启时行为不变。
 */
public final class ChannelTenantContext {

    private static final long FALLBACK_TENANT_ID = 0L;

    private ChannelTenantContext() {
    }

    public static Long tenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        return tenantId != null ? tenantId : FALLBACK_TENANT_ID;
    }

}
