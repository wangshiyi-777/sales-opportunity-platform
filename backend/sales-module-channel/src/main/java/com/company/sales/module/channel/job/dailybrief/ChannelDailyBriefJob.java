package com.company.sales.module.channel.job.dailybrief;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dailybrief.ChannelDailyBriefService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 每日一句话简报 Job：每天 8:00 汇总当天到期的应收、承诺与时效提醒，写入 {@code channel_daily_brief}。
 */
@Slf4j
@Component
public class ChannelDailyBriefJob implements JobHandler {

    @Resource
    private ChannelDailyBriefService dailyBriefService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = dailyBriefService.generateToday();
        log.info("[execute][每日简报生成完成，共 {} 个租户]", count);
        return "每日简报生成完成";
    }
}
