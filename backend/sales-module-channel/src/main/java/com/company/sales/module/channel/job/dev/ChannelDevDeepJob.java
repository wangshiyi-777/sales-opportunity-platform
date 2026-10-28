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
        // P1-5：卡在 running 超过 2 小时的（服务重启中断）重置成 failed，否则永远不再跑
        jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status='failed', error='服务重启中断'"
                + " WHERE tenant_id=? AND deleted=0 AND level='deep' AND status='running'"
                + " AND update_time < DATE_SUB(NOW(), INTERVAL 2 HOUR)", tenant);
        // 清残留的临时副本
        mirrorService.clearAllTemp();
        // 按用户要求：深度分析不自动跑，由「全量深度分析 / 单仓库深度分析」按钮控制。
        // 这里只做维护：重置卡死的记录、清理残留临时副本。
        if (true) {
            return "深度分析改为手动触发，Job 只做维护";
        }
        List<Long> queue = jdbcTemplate.queryForList("SELECT r.id FROM channel_dev_repository r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.archived=b'0' AND r.remote_deleted=b'0'"
                + " AND r.match_status NOT IN ('ignored','shelved')"
                + " AND NOT EXISTS (SELECT 1 FROM channel_dev_repo_analysis a WHERE a.tenant_id=r.tenant_id"
                + "   AND a.repository_id=r.id AND a.deleted=0 AND a.level='deep' AND a.status IN ('running','completed'))"
                // P1-6：自动重试最多 2 次，之后只能手动点
                + " AND (SELECT COUNT(*) FROM channel_dev_repo_analysis f WHERE f.tenant_id=r.tenant_id"
                + "   AND f.repository_id=r.id AND f.deleted=0 AND f.level='deep' AND f.status='failed') < 2"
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
