package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelAiReviewService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * AI Review 队列 Job：每 5 分钟跑 2 个待审任务。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行，不依赖登录用户。
 */
@Slf4j
@Component
public class ChannelAiReviewJob implements JobHandler {

    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevSettingService settingService;
    @Resource
    private ChannelAiReviewService aiReviewService;

    @Resource
    private com.company.sales.module.channel.service.ai.ChannelAgentLlmClient llmClient;

    @Override
    @TenantJob
    public String execute(String param) {
        // AI 已熔断时整轮跳过
        // 只看当前在用的模型：历史熔断（比如换掉的旧模型）不该把队列永久卡住
        if (llmClient.currentModelBlocked()) {
            return "AI 已熔断（当前模型），本轮跳过";
        }
        // 还没在「研发设置」里配 Codeup 时安静跳过，避免每 5/10/30 分钟打一堆异常堆栈
        if (!configured()) {
            log.info("[execute][未配置 Codeup，跳过]");
            return "未配置 Codeup，跳过";
        }
        Object result = aiReviewService.reviewPendingAsSystem(2);
        log.info("[execute][AI Review 队列完成：{}]", result);
        return "AI Review 队列完成：" + result;
    }

    /** 是否已在「研发设置」里配好 Codeup 组织与令牌 */
    private boolean configured() {
        var setting = settingService.get();
        return setting != null
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getOrganizationId())
                && org.apache.commons.lang3.StringUtils.isNotBlank(setting.getToken());
    }
}
