package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevSettingService;
import com.company.sales.module.channel.service.dev.ChannelRepoDeepAgentService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 深度分析（融光版）推进 Job：每 2 分钟推进一步。
 *
 * <p>先推进在跑的编排（查终态 → 校验 → 进下一阶段，不阻塞等运行跑完），
 * 再按「研发设置」里的并发数把排队的开起来（全量深度分析靠这个跑）。
 */
@Slf4j
@Component
public class ChannelDevAgentAnalyzeJob implements JobHandler {

    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private ChannelRepoDeepAgentService deepAgentService;

    @Override
    @TenantJob
    public String execute(String param) {
        if (!configured()) {
            return "未配置 Codeup，跳过";
        }
        int started = deepAgentService.processQueue();
        return started == 0 ? "深度分析队列没有待跑的任务" : "深度分析本轮新开跑 " + started + " 个";
    }

    private boolean configured() {
        var setting = settingService.get();
        return setting != null
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getOrganizationId())
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getToken());
    }
}
