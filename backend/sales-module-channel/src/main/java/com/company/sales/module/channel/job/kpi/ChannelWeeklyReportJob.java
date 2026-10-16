package com.company.sales.module.channel.job.kpi;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.kpi.ChannelKpiSnapshotService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 老板周报 Job：每周一 8:30 生成四个问题的答案与环比，写入 {@code channel_kpi_snapshot}。
 */
@Slf4j
@Component
public class ChannelWeeklyReportJob implements JobHandler {

    @Resource
    private ChannelKpiSnapshotService kpiService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = kpiService.recompute();
        log.info("[execute][老板周报生成完成，共 {} 个租户]", count);
        return "老板周报生成完成";
    }
}
