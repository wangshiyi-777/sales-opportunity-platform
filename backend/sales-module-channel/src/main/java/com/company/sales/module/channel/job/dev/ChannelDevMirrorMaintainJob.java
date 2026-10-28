package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 本地代码副本每周整理 Job：把多次拉增量留下的零散对象重新打包（git maintenance run --task=gc），
 * 并清掉残留的临时副本。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行。
 */
@Slf4j
@Component
public class ChannelDevMirrorMaintainJob implements JobHandler {

    @Resource
    private ChannelDevMirrorService mirrorService;

    @Override
    @TenantJob
    public String execute(String param) {
        Long tenant = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        int maintained = mirrorService.maintenance();
        int cleared = mirrorService.clearAllTemp();
        log.info("[execute][租户 {} 副本整理 {} 个，清理临时副本 {} 个]", tenant, maintained, cleared);
        return String.format("副本整理 %d 个，清理临时副本 %d 个", maintained, cleared);
    }
}
