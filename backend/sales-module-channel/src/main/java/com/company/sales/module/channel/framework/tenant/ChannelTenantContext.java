package com.company.sales.module.channel.framework.tenant;

import com.company.sales.framework.tenant.core.context.TenantContextHolder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 渠道模块租户编号解析工具。
 *
 * <p>渠道业务表的原生 SQL 需要显式带上 tenant_id 条件，因此不能直接使用
 * {@link TenantContextHolder#getRequiredTenantId()}：当 {@code sales.tenant.enable=false}
 * （本地 / 线上单租户关闭多租户校验）时，框架不会写入租户上下文，直接调用会抛出空指针异常。
 *
 * <p>这里在租户上下文缺失时回退到 0：租户关闭时 MyBatis 租户拦截器不生效，新增数据
 * 的 tenant_id 取数据库默认值 0，回退值与之保持一致，读写口径统一。租户开启时行为不变。
 *
 * <p>F-03（单租户 0/1 错配）：线上历史数据商机 {@code tenant_id=0}，而登录用户上下文可能是 1。
 * 单租户模式下（{@code sales.tenant.enable=false}）关系判定与写守卫必须用同一租户口径
 * （{@code tenant_id IN (上下文, 0)}），否则主管被判可见却 lockOpportunity 查不到。多租户开启时只用上下文租户。
 */
public final class ChannelTenantContext {

    private static final long FALLBACK_TENANT_ID = 0L;

    /** 是否开启多租户（由 {@link ChannelTenantPropertiesBinder} 注入）。缺省 true=只用上下文租户。 */
    private static volatile boolean multiTenant = true;

    private ChannelTenantContext() {
    }

    public static Long tenantId() {
        Long tenantId = TenantContextHolder.getTenantId();
        return tenantId != null ? tenantId : FALLBACK_TENANT_ID;
    }

    /** 供 Spring 绑定与集成测试切换多租户模式（单租户时租户谓词含历史 0 租户）。 */
    public static void setMultiTenant(boolean enabled) {
        multiTenant = enabled;
    }

    /**
     * 某表别名可用的租户 SQL 谓词。
     *
     * <p>多租户开启（enable=true）：{@code alias.tenant_id = 上下文租户}；
     * 单租户关闭（enable=false）：{@code alias.tenant_id IN (上下文租户, 0)}，把历史 0 租户数据也算进来，
     * 与写守卫 {@code requireOpportunity} 口径一致，避免「关系可见但锁不到」的死按钮。
     */
    public static String tenantScope(String alias) {
        long tenant = tenantId();
        if (multiTenant) {
            return alias + ".tenant_id = " + tenant;
        }
        return alias + ".tenant_id IN (" + tenant + ", 0)";
    }

    /** 是否为单租户（多租户关闭）模式。 */
    public static boolean singleTenant() {
        return !multiTenant;
    }

    /** 把 {@code sales.tenant.enable} 注入到静态工具（不引入框架属性类的直接依赖）。 */
    @Component
    static class ChannelTenantPropertiesBinder {
        ChannelTenantPropertiesBinder(@Value("${sales.tenant.enable:true}") boolean enable) {
            ChannelTenantContext.setMultiTenant(enable);
        }
    }
}
