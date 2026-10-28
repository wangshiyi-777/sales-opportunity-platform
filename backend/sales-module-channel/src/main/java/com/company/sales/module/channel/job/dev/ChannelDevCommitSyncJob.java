package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevCommitService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 已匹配仓库的提交与合并请求同步 Job：每 10 分钟一次，合并请求 head 变了会自动建审查任务。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行，不依赖登录用户。
 */
@Slf4j
@Component
public class ChannelDevCommitSyncJob implements JobHandler {

    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevSettingService settingService;
    @Resource
    private ChannelDevCommitService devCommitService;

    @jakarta.annotation.Resource
    private JdbcTemplate jdbcTemplate;

    @Override
    @TenantJob
    public String execute(String param) {
        // AI 已熔断（余额不足/密钥失效）时整轮跳过，别白等超时
        if (!jdbcTemplate.queryForList("SELECT id FROM channel_ai_breaker WHERE tenant_id=? AND state='open'",
                com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId()).isEmpty()) {
            return "AI 已熔断，本轮跳过";
        }
        // 还没在「研发设置」里配 Codeup 时安静跳过，避免每 5/10/30 分钟打一堆异常堆栈
        if (!configured()) {
            log.info("[execute][未配置 Codeup，跳过]");
            return "未配置 Codeup，跳过";
        }
        Object result = devCommitService.syncMatchedAsSystem();
        log.info("[execute][提交与合并请求同步完成：{}]", result);
        return "提交与合并请求同步完成：" + result;
    }

    /** 是否已在「研发设置」里配好 Codeup 组织与令牌 */
    private boolean configured() {
        var setting = settingService.get();
        return setting != null
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getOrganizationId())
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getToken());
    }
}
