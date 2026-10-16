package com.company.sales.module.channel.job.partyprofile;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.partyprofile.ChannelPartyProfileService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 渠道画像计算 Job：每晚为每个渠道计算项目数、合同额、平均压价、当前欠款、承诺兑现率，
 * 写入 {@code channel_party_profile} 按日留存快照（供趋势与渠道健康度使用）。
 */
@Slf4j
@Component
public class ChannelPartyProfileJob implements JobHandler {

    @Resource
    private ChannelPartyProfileService profileService;

    @Override
    @TenantJob
    public String execute(String param) {
        int count = profileService.recompute();
        log.info("[execute][渠道画像计算完成，共 {} 个渠道]", count);
        return "渠道画像计算完成，共 " + count + " 个渠道";
    }
}
