package com.company.sales.module.channel.job.dev;

import com.company.sales.framework.quartz.core.handler.JobHandler;
import com.company.sales.framework.tenant.core.job.TenantJob;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevMirrorService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 本地代码副本 Job：只给「已挂项目 / 内部项目」的仓库克隆副本，每轮最多 2 个（限时 10 分钟），
 * 顺带按配额清理、删除不该留的副本、每周整理一次。
 *
 * <p>使用 {@link TenantJob} 由框架逐租户执行；以系统身份运行。
 */
@Slf4j
@Component
public class ChannelDevMirrorJob implements JobHandler {

    /** 每轮最多克隆 2 个（方案 2.2：最多同时克隆 2 个） */
    private static final int CLONE_PER_ROUND = 2;
    /** 副本落盘后立刻做一次配额清理（超过上限先删冷的） */
    private static final int EVICT_BATCH = 20;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelDevMirrorService mirrorService;

    @Override
    @TenantJob
    public String execute(String param) {
        Long tenant = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        // 磁盘剩余不足：停止一切克隆与拉取，写一条失败日志
        if (mirrorService.diskLow()) {
            log.warn("[execute][磁盘剩余不足 5GB，暂停克隆]");
            return "磁盘剩余不足 5GB，已暂停克隆";
        }
        // 1) 该删的当天删：已忽略 / 已搁置 / 已归档 / Codeup 已删除
        int evicted = evictUnwanted();
        // 2) 排队克隆：已挂项目 / 内部项目，以及**正在做深度分析**的仓库（分析要用副本跑侦察与检索）
        List<DevRepositoryDO> queue = jdbcTemplate.query("SELECT * FROM channel_dev_repository"
                        + " WHERE tenant_id=? AND deleted=0"
                        + " AND (match_status IN ('matched','internal')"
                        + "      OR EXISTS (SELECT 1 FROM channel_dev_agent_analysis a"
                        + "                 WHERE a.repository_id=channel_dev_repository.id"
                        + "                 AND a.tenant_id=channel_dev_repository.tenant_id AND a.deleted=0"
                        + "                 AND a.status='running'))"
                        + " AND mirror_status IN ('none','failed','evicted')"
                        + " AND archived=b'0' AND remote_deleted=b'0'"
                        + " ORDER BY last_activity_at DESC LIMIT ?",
                new BeanPropertyRowMapper<>(DevRepositoryDO.class), tenant, CLONE_PER_ROUND);
        int cloned = 0;
        for (DevRepositoryDO repository : queue) {
            if (mirrorService.diskLow()) {
                break;
            }
            if (mirrorService.clone(repository)) {
                cloned++;
            }
        }
        // 3) 配额兜底
        mirrorService.enforceQuota();
        return String.format("克隆 %d 个，删除 %d 个", cloned, evicted);
    }

    /** 已忽略 / 已搁置 / 归档 / 已删除 / 解除挂载的仓库，当天删掉副本（正在做深度分析的不删） */
    private int evictUnwanted() {
        Long tenant = com.company.sales.framework.tenant.core.context.TenantContextHolder.getTenantId();
        List<DevRepositoryDO> list = jdbcTemplate.query("SELECT * FROM channel_dev_repository"
                        + " WHERE tenant_id=? AND deleted=0 AND mirror_status IN ('ready','failed')"
                        + " AND (match_status IN ('ignored','shelved') OR project_id IS NULL"
                        + "      OR archived=b'1' OR remote_deleted=b'1')"
                        + " AND NOT EXISTS (SELECT 1 FROM channel_dev_agent_analysis a"
                        + "                 WHERE a.repository_id=channel_dev_repository.id"
                        + "                 AND a.tenant_id=channel_dev_repository.tenant_id AND a.deleted=0"
                        + "                 AND a.status='running') LIMIT ?",
                new BeanPropertyRowMapper<>(DevRepositoryDO.class), tenant, EVICT_BATCH);
        for (DevRepositoryDO repository : list) {
            mirrorService.evict(repository, "不再需要本地副本（已忽略/搁置/解除挂载/归档/已删除）");
        }
        return list.size();
    }
}
