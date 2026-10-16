package com.company.sales.module.channel.job.bidnotice;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 中标公告自动发现 Job（第 47 条）。
 *
 * <p><b>限制说明</b>：服务器默认不允许访问外网，暂不做自动检索。本 Job 为占位骨架，
 * 在 {@code channel-business-job-a6.sql} 中以「停用」状态注册；即使被手动启用，
 * 也只记录「未开启外网检索」后直接返回，不产生任何数据。
 */
@Slf4j
@Component
public class ChannelBidNoticeJob implements JobHandler {

    @Override
    @TenantJob
    public String execute(String param) {
        log.info("[execute][未开启外网检索，中标公告自动发现跳过]");
        return "未开启外网检索";
    }
}
