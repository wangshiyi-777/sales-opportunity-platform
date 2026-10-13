package com.company.sales.module.channel.job.reminder;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 渠道风险提醒扫描 Job：按租户扫描停滞商机、待反馈方案/报价、本方合同未签、
 * 逾期应收、未确认变更等风险，生成或重新激活站内待办。
 *
 * <p>使用 {@link TenantJob}，由框架逐租户执行；内部以系统身份运行，不依赖登录用户。
 * 注意：当 {@code sales.tenant.enable=false}（本地/单租户）时，多租户自动配置整体不生效，
 * {@link TenantJob} 切面不会注册，注解被忽略，Job 以无租户上下文运行并回退到默认租户，
 * 与手动扫描行为一致。
 */
@Slf4j
@Component
public class ChannelReminderJob implements JobHandler {

    @Resource
    private ChannelReminderService channelReminderService;

    @Override
    @TenantJob
    public String execute(String param) {
        int created = channelReminderService.scanAsSystem();
        log.info("[execute][渠道风险扫描完成，创建或重新激活待办 {} 条]", created);
        return "渠道风险扫描完成，创建或重新激活待办 " + created + " 条";
    }
}
