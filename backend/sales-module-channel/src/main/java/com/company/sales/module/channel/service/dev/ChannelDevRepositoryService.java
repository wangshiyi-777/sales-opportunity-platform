package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepositoryPageReqVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevSyncLogDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevSyncLogMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 代码仓库目录：全量/增量同步 Codeup 组织下的所有仓库（元数据），匹配状态由后续流程维护。
 *
 * <p>仓库是独立目录，不挂在项目下才存在；一个项目可挂多个仓库，一个仓库最多挂一个项目。
 */
@Slf4j
@Service
public class ChannelDevRepositoryService {

    /** 每页条数；官方建议页码不要超过 150 页 */
    private static final int PER_PAGE = 100;
    private static final int MAX_PAGES = 150;

    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private DevSyncLogMapper syncLogMapper;
    @Resource private CodeupClient codeupClient;
    @Resource private ChannelDevSettingService settingService;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 一次同步的结果 */
    public record SyncResult(int fetched, int created, int updated, int removed, boolean incremental) {
    }

    /** 全量同步（首次或手工点「同步全部仓库」） */
    public SyncResult syncCatalog() {
        businessGuard.requirePermission("channel:project-dev:update");
        return syncInternal(false);
    }

    /** 增量同步：按最近活动时间倒序翻页，翻到活动时间早于上次同步就停 */
    public SyncResult syncIncremental() {
        businessGuard.requirePermission("channel:project-dev:update");
        return syncInternal(true);
    }

    /** 定时任务用：不校验接口权限 */
    public SyncResult syncIncrementalAsSystem() {
        return syncInternal(true);
    }

    private SyncResult syncInternal(boolean incremental) {
        DevSyncLogDO syncLog = DevSyncLogDO.builder().scope("catalog").triggerType(incremental ? "poll" : "manual")
                .status("running").fetched(0).startedTime(LocalDateTime.now()).build();
        syncLogMapper.insert(syncLog);
        LocalDateTime since = incremental ? settingService.get().getLastFullSyncAt() : null;
        int fetched = 0;
        int created = 0;
        int updated = 0;
        Set<Long> seen = new HashSet<>();
        try {
            boolean stop = false;
            for (int page = 1; page <= MAX_PAGES && !stop; page++) {
                CodeupClient.RepositoryPage result = codeupClient.listRepositories(page, PER_PAGE);
                if (result.repositories().isEmpty()) {
                    break;
                }
                for (CodeupClient.Repository remote : result.repositories()) {
                    // 增量：整页都比上次同步旧就停（列表按最近活动时间倒序）
                    if (since != null && remote.lastActivityAt() != null && remote.lastActivityAt().isBefore(since)) {
                        stop = true;
                        break;
                    }
                    seen.add(remote.id());
                    fetched++;
                    if (upsert(remote)) {
                        created++;
                    } else {
                        updated++;
                    }
                }
                if (result.totalPages() > 0 && page >= result.totalPages()) {
                    break;
                }
            }
            // 全量同步：这次没出现的仓库标记为 Codeup 上已删除，本地保留
            int removed = incremental ? 0 : markRemoved(seen);
            settingService.touchFullSync();
            finishLog(syncLog.getId(), "success", fetched, null);
            log.info("[syncCatalog][同步仓库：拉取 {}，新增 {}，更新 {}，标记已删除 {}]", fetched, created, updated, removed);
            return new SyncResult(fetched, created, updated, removed, incremental);
        } catch (RuntimeException error) {
            finishLog(syncLog.getId(), "failed", fetched, StrUtil.maxLength(error.getMessage(), 990));
            throw error;
        }
    }

    /** @return true 表示新建 */
    private boolean upsert(CodeupClient.Repository remote) {
        DevRepositoryDO existing = repositoryMapper.selectByCodeupId(remote.id());
        if (existing == null) {
            repositoryMapper.insert(DevRepositoryDO.builder()
                    .codeupRepositoryId(remote.id()).name(StrUtil.maxLength(remote.name(), 200))
                    .pathWithNamespace(StrUtil.maxLength(remote.pathWithNamespace(), 500))
                    .description(StrUtil.maxLength(remote.description(), 1000))
                    .webUrl(StrUtil.maxLength(remote.webUrl(), 500))
                    .defaultBranch(StrUtil.maxLength(remote.defaultBranch(), 128))
                    .visibility(StrUtil.maxLength(remote.visibility(), 32)).archived(remote.archived())
                    .lastActivityAt(remote.lastActivityAt()).remoteDeleted(false)
                    .matchStatus("unanalyzed")
                    // 只有新插入的仓库才自动分析；已归档的先不入队
                    .analysisStatus(Boolean.TRUE.equals(remote.archived()) ? "none" : "queued")
                    .analysisAttempts(0).manualQueued(false).build());
            return true;
        }
        DevRepositoryDO update = new DevRepositoryDO();
        update.setId(existing.getId());
        update.setName(StrUtil.maxLength(remote.name(), 200));
        update.setPathWithNamespace(StrUtil.maxLength(remote.pathWithNamespace(), 500));
        update.setDescription(StrUtil.maxLength(remote.description(), 1000));
        update.setWebUrl(StrUtil.maxLength(remote.webUrl(), 500));
        update.setDefaultBranch(StrUtil.maxLength(remote.defaultBranch(), 128));
        update.setVisibility(StrUtil.maxLength(remote.visibility(), 32));
        update.setArchived(remote.archived());
        update.setLastActivityAt(remote.lastActivityAt());
        update.setRemoteDeleted(false);
        repositoryMapper.updateById(update);
        return false;
    }

    private int markRemoved(Set<Long> seen) {
        int removed = 0;
        for (DevRepositoryDO local : repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getRemoteDeleted, false))) {
            if (!seen.contains(local.getCodeupRepositoryId())) {
                // Codeup 上已删除：标记并取消排队（不再自动分析）
                repositoryMapper.updateById(DevRepositoryDO.builder().id(local.getId()).remoteDeleted(true)
                        .analysisStatus("none").build());
                removed++;
            }
        }
        return removed;
    }

    private void finishLog(Long id, String status, int fetched, String error) {
        DevSyncLogDO update = new DevSyncLogDO();
        update.setId(id);
        update.setStatus(status);
        update.setFetched(fetched);
        update.setError(error);
        update.setEndedTime(LocalDateTime.now());
        syncLogMapper.updateById(update);
    }

    public PageResult<DevRepositoryDO> page(DevRepositoryPageReqVO request) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectPage(request, new LambdaQueryWrapperX<DevRepositoryDO>()
                .likeIfPresent(DevRepositoryDO::getName, request.getKeyword())
                .eqIfPresent(DevRepositoryDO::getMatchStatus, request.getMatchStatus())
                .eqIfPresent(DevRepositoryDO::getArchived, request.getArchived())
                .eqIfPresent(DevRepositoryDO::getRemoteDeleted, request.getRemoteDeleted())
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

    /** 各匹配状态的数量（页面顶部） */
    public Map<String, Long> counts() {
        businessGuard.requirePermission("channel:project-dev:query");
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT match_status, COUNT(*) total FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 GROUP BY match_status", ChannelTenantContext.tenantId())) {
            counts.put(String.valueOf(row.get("match_status")), ((Number) row.get("total")).longValue());
        }
        counts.putIfAbsent("total", repositoryMapper.selectCount(new LambdaQueryWrapperX<DevRepositoryDO>())
                .longValue());
        return counts;
    }

    /** 增量同步任务用：已匹配仓库的最近活动时间是否变了（变了才去拉提交） */
    public List<DevRepositoryDO> activeAfter(LocalDateTime time) {
        return repositoryMapper.selectActiveAfter(time);
    }

    public DevRepositoryDO get(Long id) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectById(id);
    }

    /** 商机下的项目已挂的仓库（商机详情「研发」页签） */
    public List<DevRepositoryDO> byOpportunity(Long opportunityId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getOpportunityId, opportunityId)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

    /** 项目已挂的仓库（项目「研发」页签） */
    public List<DevRepositoryDO> byProject(Long projectId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getProjectId, projectId)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

}
