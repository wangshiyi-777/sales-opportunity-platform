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

    @Override
    @TenantJob
    public String execute(String param) {
        Long tenant = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        // 全部仓库（已忽略/已搁置/归档/已删除的除外）；没有长期副本的会在分析时临时拉一版
        List<Long> queue = jdbcTemplate.queryForList("SELECT r.id FROM channel_dev_repository r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.archived=b'0' AND r.remote_deleted=b'0'"
                + " AND r.match_status NOT IN ('ignored','shelved')"
                + " AND NOT EXISTS (SELECT 1 FROM channel_dev_repo_analysis a WHERE a.tenant_id=r.tenant_id"
                + "   AND a.repository_id=r.id AND a.deleted=0 AND a.level='deep' AND a.status IN ('running','completed'))"
                + " ORDER BY r.last_activity_at DESC LIMIT 4", Long.class, tenant);
        if (queue.isEmpty()) {
            return "没有需要深度分析的仓库";
        }
        // 服务重启会丢掉内存里的回填任务，这里每轮兜底跑 4 个，保证最终能跑完
        int done = 0;
        for (Long id : queue) {
            try {
                deepService.analyzeAsSystem(id);
                done++;
            } catch (RuntimeException error) {
                log.warn("[execute][仓库 {} 深度分析失败：{}]", id, error.getMessage());
            }
        }
        return "深度分析完成 " + done + " / " + queue.size() + " 个";
    }
}
