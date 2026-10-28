package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.service.dev.ChannelDevDeepService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 深度分析 Job：已挂项目 / 内部项目的仓库，副本就绪且还没深度分析的，自动跑一个（同一时间只跑 1 个）。
 */
@Slf4j
@Component
public class ChannelDevDeepJob implements JobHandler {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelDevDeepService deepService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevMirrorService mirrorService;

    @Override
    @TenantJob
    public String execute(String param) {
        Long tenant = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        // 重置卡死的深度分析记录 + 清残留临时副本
        jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status='failed', error='服务重启中断'"
                + " WHERE tenant_id=? AND deleted=0 AND level='deep' AND status='running'"
                + " AND update_time < DATE_SUB(NOW(), INTERVAL 2 HOUR)", tenant);
        mirrorService.clearAllTemp();
        // 从排队表领取任务执行（深度分析本身不自动入队，由人工点按钮控制）
        int done = deepService.processQueue();
        if (done == 0) {
            return "队列没有待跑的任务";
        }
        return "本轮深度分析完成 " + done + " 个";
    }
}
