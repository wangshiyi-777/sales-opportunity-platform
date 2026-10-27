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
    private com.company.sales.module.channel.service.dev.ChannelDevSettingService settingService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevRunLogService runLogService;
    @jakarta.annotation.Resource
    private com.company.sales.module.channel.service.dev.ChannelDevRepositoryService repositoryService;
    @Resource
    private ChannelDevRepositoryService devRepositoryService;

    @Override
    @TenantJob
    public String execute(String param) {
        // 还没在「研发设置」里配 Codeup 时安静跳过，避免每 5/10/30 分钟打一堆异常堆栈
        if (!configured()) {
            log.info("[execute][未配置 Codeup，跳过]");
            return "未配置 Codeup，跳过";
        }
        // 顺带清理 90 天前的运行记录
        try {
            runLogService.cleanExpired();
            // 发给模型的完整输入只留 30 天（记录本身保留）
            repositoryService.cleanExpiredAiInput();
        } catch (RuntimeException error) {
            log.warn("[execute][清理运行记录失败：{}]", error.getMessage());
        }
        Object result = devRepositoryService.syncIncrementalAsSystem();
        log.info("[execute][仓库增量同步完成：{}]", result);
        return "仓库增量同步完成：" + result;
    }

    /** 是否已在「研发设置」里配好 Codeup 组织与令牌 */
    private boolean configured() {
        var setting = settingService.get();
        return setting != null
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getOrganizationId())
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getToken());
    }
}
