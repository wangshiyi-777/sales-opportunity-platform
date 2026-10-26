package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevCommitService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 已匹配仓库的提交与合并请求同步 Job：每 10 分钟一次，合并请求 head 变了会自动建审查任务。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行，不依赖登录用户。
 */
@Slf4j
@Component
public class ChannelDevCommitSyncJob implements JobHandler {

    @Resource
    private ChannelDevCommitService devCommitService;

    @Override
    @TenantJob
    public String execute(String param) {
        Object result = devCommitService.syncMatchedAsSystem();
        log.info("[execute][提交与合并请求同步完成：{}]", result);
        return "提交与合并请求同步完成：" + result;
    }
}
