package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 仓库目录增量同步 Job：每 30 分钟按最近活动时间增量拉一次仓库列表。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行，不依赖登录用户。
 */
@Slf4j
@Component
public class ChannelDevRepoSyncJob implements JobHandler {

    @Resource
    private ChannelDevRepositoryService devRepositoryService;

    @Override
    @TenantJob
    public String execute(String param) {
        Object result = devRepositoryService.syncIncrementalAsSystem();
        log.info("[execute][仓库增量同步完成：{}]", result);
        return "仓库增量同步完成：" + result;
    }
}
