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
import java.util.ArrayList;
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
    @Resource private ChannelDevRepoGroupService groupService;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private ChannelDevBrowseService browseService;

    /** 异步同步用的线程池（Spring 托管、有界队列、优雅停机，R6-15）。 */
    @org.springframework.beans.factory.annotation.Qualifier("channelDevSyncExecutor")
    @Resource
    private org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor syncPool;

    /** 防并发重入（P1-8）：按租户记录「正在跑的目录同步运行记录编号」，多租户下互不干扰。 */
    private final java.util.concurrent.ConcurrentHashMap<Long, Long> syncInFlight =
            new java.util.concurrent.ConcurrentHashMap<>();

    /** 进程启动时刻：启动清理只处理早于此刻的残留 running 记录（P1-7）。 */
    private final java.time.LocalDateTime processStartTime = java.time.LocalDateTime.now();

    /** 一次同步的结果 */
    public record SyncResult(int fetched, int created, int updated, int removed, boolean incremental) {
    }

    /** 全量同步（首次或手工点「同步全部仓库」） */
    public SyncResult syncCatalog() {
        businessGuard.requirePermission("channel:project-dev:update");
        return syncInternal(false);
    }

    /**
     * 异步全量同步：立即返回运行记录编号，页面轮询 /run-log/get 看进度；关掉页面也会继续跑。
     */
    public Long syncCatalogAsync() {
        businessGuard.requirePermission("channel:project-dev:update");
        Long tenantId = ChannelTenantContext.tenantId();
        // 防重入：已在同步则直接复用当前运行记录，避免连点触发多份全量同步。
        // 先占位（CAS）再落运行记录：占位成功者才 start，避免重复 start 出多条记录却只有一条真正跑。
        Long existing = syncInFlight.get(tenantId);
        if (existing != null) {
            return existingOrStarting(existing);
        }
        // 用一个临时哨兵（0L）占位，成功后替换为真实 runId
        Long sentinel = 0L;
        Long raced = syncInFlight.putIfAbsent(tenantId, sentinel);
        if (raced != null) {
            return existingOrStarting(raced);
        }
        Long runId;
        try {
            runId = runLogService.start("catalog_sync", "manual", null, null, 0);
            syncInFlight.put(tenantId, runId);
        } catch (RuntimeException startError) {
            syncInFlight.remove(tenantId, sentinel);
            throw startError;
        }
        try {
            syncPool.execute(() -> {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenantId);
                try {
                    syncInternal(false, runId);
                } catch (RuntimeException error) {
                    log.warn("[syncCatalogAsync][同步失败：{}]", error.getMessage());
                } finally {
                    syncInFlight.remove(tenantId, runId);
                    com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException rejected) {
            // 线程池拒绝（队列满/停机）：清掉占位、把刚建的运行记录标失败，并回友好提示
            syncInFlight.remove(tenantId, runId);
            try {
                runLogService.finish(runId, "failed", "队列已满，同步未启动", null, "任务队列已满，请稍后再试",
                        null, null, null, System.currentTimeMillis());
            } catch (RuntimeException ignore) {
                // 标记失败失败也不阻塞返回
            }
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "同步队列已满，请稍后再试");
        }
        return runId;
    }

    /** 已占用时：真实 runId 直接复用；哨兵 0L 表示「同步正在启动中」，回友好提示（P2-2）。 */
    private Long existingOrStarting(Long inFlight) {
        if (inFlight != null && inFlight > 0) {
            return inFlight;
        }
        throw new com.company.sales.framework.common.exception.ServiceException(
                com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                "同步正在启动中，请稍候");
    }

    /**
     * 启动自愈：把上次进程异常退出时残留的 {@code status='running'} 运行记录标记为失败（R6-15）。
     *
     * <p>只改数据库状态、不触碰业务数据；仅在本实例启动时跑一次。带时间窗
     * （只处理 {@code started_time} 早于本进程启动时刻的记录），避免误伤其它并发实例刚起的任务；
     * 租户维度走单/多租户统一谓词（{@link ChannelTenantContext#tenantScope}），只清本可见租户范围。
     * 注：线上为单实例部署；若将来多实例，此清理仍需按 started_time 窗口逐实例核对后再启用。
     */
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void markStaleRunningOnStartup() {
        try {
            java.time.LocalDateTime processStart = processStartTime;
            String staleError = "任务在服务重启前未正常结束，已自动标记为失败";
            int affected = jdbcTemplate.update("UPDATE channel_dev_run_log l SET status='failed',"
                            + " error=COALESCE(NULLIF(l.error,''), ?), update_time=NOW()"
                            + " WHERE l.status='running' AND l.deleted=0"
                            + " AND l.started_time IS NOT NULL AND l.started_time < ?"
                            + " AND " + ChannelTenantContext.tenantScope("l"),
                    staleError, processStart);
            if (affected > 0) {
                log.warn("[markStaleRunningOnStartup][启动清理] 发现 {} 条重启前卡在 running 的运行记录，已标记失败", affected);
            }
        } catch (RuntimeException error) {
            log.warn("[markStaleRunningOnStartup][清理失败：{}]", error.getMessage());
        }
    }

    /** 增量同步：按最近活动时间倒序翻页，翻到活动时间早于上次同步就停 */
    public SyncResult syncIncremental() {
        businessGuard.requirePermission("channel:project-dev:update");
        return syncInternal(true);
    }

    /**
     * 批量回填默认分支：异步执行，立即返回运行记录编号，页面轮询 /run-log/get 看进度。
     *
     * <p>Codeup 的仓库列表接口不返回默认分支，只能逐个查分支列表（{@link ChannelDevBrowseService#fillDefaultBranch}）。
     */
    public Long backfillDefaultBranchAsync() {
        businessGuard.requirePermission("channel:project-dev:update");
        Long tenantId = ChannelTenantContext.tenantId();
        Long runId = runLogService.start("default_branch_backfill", "manual", null, null, 0);
        try {
        syncPool.submit(() -> {
            com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenantId);
            long startedMs = System.currentTimeMillis();
            try {
                Map<String, Object> result = backfillDefaultBranch(runId);
                int total = ((Number) result.get("total")).intValue();
                int filled = ((Number) result.get("filled")).intValue();
                @SuppressWarnings("unchecked")
                List<Long> failed = (List<Long>) result.get("failed");
                runLogService.finish(runId, failed.isEmpty() ? "success" : "partial",
                        "回填默认分支 " + filled + " / " + total + "（失败 " + failed.size() + "）",
                        result, null, null, null, null, startedMs);
            } catch (RuntimeException error) {
                log.warn("[backfillDefaultBranchAsync][回填失败：{}]", error.getMessage());
                runLogService.finish(runId, "failed", "回填默认分支失败", null, error.getMessage(),
                        null, null, null, startedMs);
            } finally {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
            }
        });
        } catch (java.util.concurrent.RejectedExecutionException rejected) {
            runLogService.finish(runId, "failed", "队列已满，请稍后再试", null, rejected.getMessage(),
                    null, null, null, System.currentTimeMillis());
            throw new com.company.sales.framework.common.exception.ServiceException(429, "队列已满，请稍后再试");
        }
        return runId;
    }

    /**
     * 回填所有默认分支为空的仓库。
     *
     * <p>老仓库可能已删除或无权访问，取分支列表会报 404：这类记进失败名单，不影响其它仓库。
     * 逐个之间留 200ms 间隔，避免把 Codeup 接口打满。
     */
    public Map<String, Object> backfillDefaultBranch(Long runId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id FROM channel_dev_repository WHERE tenant_id=? AND deleted = b'0'"
                        + " AND (default_branch IS NULL OR default_branch = '') ORDER BY id",
                ChannelTenantContext.tenantId());
        int filled = 0;
        List<Long> failed = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            Long id = ((Number) row.get("id")).longValue();
            DevRepositoryDO repository = repositoryMapper.selectById(id);
            if (repository == null) {
                continue;
            }
            browseService.fillDefaultBranch(repository);
            DevRepositoryDO after = repositoryMapper.selectById(id);
            if (after != null && StrUtil.isNotBlank(after.getDefaultBranch())) {
                filled++;
            } else {
                failed.add(id);
            }
            if (runId != null) {
                runLogService.progress(runId, filled + failed.size(), rows.size());
            }
            try {
                Thread.sleep(200);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", rows.size());
        result.put("filled", filled);
        result.put("failed", failed);
        return result;
    }

    /** 定时任务用：不校验接口权限 */
    public SyncResult syncIncrementalAsSystem() {
        return syncInternal(true);
    }

    private SyncResult syncInternal(boolean incremental) {
        return syncInternal(incremental, null);
    }

    private SyncResult syncInternal(boolean incremental, Long existingRunId) {
        long startedMs = System.currentTimeMillis();
        Long runId = existingRunId != null ? existingRunId
                : runLogService.start("catalog_sync", incremental ? "job" : "manual", null, null, 0);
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
                    if (remote.id() == null || !seen.add(remote.id())) {
                        continue;
                    }
                    fetched++;
                    if (upsert(remote)) {
                        created++;
                    } else {
                        updated++;
                    }
                }
                runLogService.progress(runId, page, result.totalPages());
                if (result.totalPages() > 0 && page >= result.totalPages()) {
                    break;
                }
            }
            // 全量同步：这次没出现的仓库标记为 Codeup 上已删除，本地保留
            int removed = incremental ? 0 : markRemoved(seen);
            // 同步完重算同组关系（一套前端+后端）
            groupService.rebuildAll();
            settingService.touchFullSync();
            finishLog(syncLog.getId(), "success", fetched, null);
            // 成功也要收尾运行记录，否则永远停在「进行中」
            runLogService.finish(runId, "success",
                    String.format("拉取 %d 个，新增 %d，更新 %d，标记已删除 %d", fetched, created, updated, removed),
                    Map.of("created", created, "updated", updated, "removed", removed), null, null, 0, 0, startedMs,
                    List.of(ChannelDevRunLogService.target("repository", null, "Codeup 全部仓库")),
                    List.of(ChannelDevRunLogService.kv("方式", incremental ? "增量" : "全量"),
                            ChannelDevRunLogService.kv("拉取", fetched + " 个"),
                            ChannelDevRunLogService.kv("新增", created + " 个"),
                            ChannelDevRunLogService.kv("更新", updated + " 个"),
                            ChannelDevRunLogService.kv("标记已删除", removed + " 个")),
                    List.of(ChannelDevRunLogService.change("仓库目录", "新增", "—", created + " 个"),
                            ChannelDevRunLogService.change("仓库目录", "标记已删除", "—", removed + " 个")));
            log.info("[syncCatalog][同步仓库：拉取 {}，新增 {}，更新 {}，标记已删除 {}]", fetched, created, updated, removed);
            return new SyncResult(fetched, created, updated, removed, incremental);
        } catch (RuntimeException error) {
            finishLog(syncLog.getId(), "failed", fetched, StrUtil.maxLength(error.getMessage(), 990));
            runLogService.finish(runId, "failed", "同步失败", null, rootMessage(error), null, 0, 0, startedMs);
            throw error;
        }
    }

    /** @return true 表示新建 */
    private boolean upsert(CodeupClient.Repository remote) {
        DevRepositoryDO existing = repositoryMapper.selectByCodeupId(remote.id());
        if (existing == null) {
            // 若存在软删记录（deleted = b'1'），直接复活并刷新，避免撞唯一索引 uk_dev_repository(tenant_id, codeup_repository_id)
            Map<String, Object> softDeleted = findSoftDeletedRow(remote.id());
            if (softDeleted != null) {
                reviveSoftDeleted(((Number) softDeleted.get("id")).longValue(),
                        ((Number) softDeleted.get("tenant_id")).longValue(), remote);
                return false;
            }
            try {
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
                // 列表接口不返回 defaultBranch：新仓库用分支列表回填一次
                if (remote.id() != null) {
                    browseService.fillDefaultBranch(repositoryMapper.selectByCodeupId(remote.id()));
                }
                return true;
            } catch (org.springframework.dao.DuplicateKeyException dup) {
                // 并发同步或软删/默认租户(0)竞态兜底：重新定位已有记录改为复活/更新，不再让整批同步崩溃
                DevRepositoryDO concurrent = repositoryMapper.selectByCodeupId(remote.id());
                if (concurrent != null) {
                    existing = concurrent;
                } else {
                    Map<String, Object> raceRow = findAnyRowByCodeupId(remote.id());
                    if (raceRow != null) {
                        reviveSoftDeleted(((Number) raceRow.get("id")).longValue(),
                                ((Number) raceRow.get("tenant_id")).longValue(), remote);
                        return false;
                    }
                    throw dup;
                }
            }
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

    private Map<String, Object> findSoftDeletedRow(Long codeupRepositoryId) {
        if (codeupRepositoryId == null) {
            return null;
        }
        Long tenantId = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, tenant_id FROM channel_dev_repository WHERE tenant_id = ? AND codeup_repository_id = ? AND deleted = b'1' LIMIT 1",
                tenantId, codeupRepositoryId);
        if (rows.isEmpty() && !Long.valueOf(0L).equals(tenantId)) {
            // 关闭多租户（sales.tenant.enable=false）时，MyBatis-Plus INSERT 不写 tenant_id，库内落库值为默认 0，
            // 而 HTTP 请求头仍可能携带 tenant-id: 1；回退查 tenant_id = 0 的软删行，避免撞 uk_dev_repository('0-xxx')
            rows = jdbcTemplate.queryForList(
                    "SELECT id, tenant_id FROM channel_dev_repository WHERE tenant_id = 0 AND codeup_repository_id = ? AND deleted = b'1' LIMIT 1",
                    codeupRepositoryId);
        }
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> findAnyRowByCodeupId(Long codeupRepositoryId) {
        if (codeupRepositoryId == null) {
            return null;
        }
        Long tenantId = ChannelTenantContext.tenantId();
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, tenant_id FROM channel_dev_repository WHERE tenant_id = ? AND codeup_repository_id = ? LIMIT 1",
                tenantId, codeupRepositoryId);
        if (rows.isEmpty() && !Long.valueOf(0L).equals(tenantId)) {
            rows = jdbcTemplate.queryForList(
                    "SELECT id, tenant_id FROM channel_dev_repository WHERE tenant_id = 0 AND codeup_repository_id = ? LIMIT 1",
                    codeupRepositoryId);
        }
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void reviveSoftDeleted(Long id, Long rowTenantId, CodeupClient.Repository remote) {
        jdbcTemplate.update(
                "UPDATE channel_dev_repository SET deleted = b'0', remote_deleted = b'0', name = ?, path_with_namespace = ?,"
                        + " description = ?, web_url = ?, default_branch = COALESCE(NULLIF(?, ''), default_branch),"
                        + " visibility = ?, archived = ?, last_activity_at = ?, update_time = NOW()"
                        + " WHERE id = ? AND tenant_id = ?",
                StrUtil.maxLength(remote.name(), 200),
                StrUtil.maxLength(remote.pathWithNamespace(), 500),
                StrUtil.maxLength(remote.description(), 1000),
                StrUtil.maxLength(remote.webUrl(), 500),
                StrUtil.maxLength(remote.defaultBranch(), 128),
                StrUtil.maxLength(remote.visibility(), 32),
                Boolean.TRUE.equals(remote.archived()),
                remote.lastActivityAt(),
                id,
                rowTenantId);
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
        // 关键词：仓库名 / 代码组路径 / AI 一句话 / 已挂项目名 模糊匹配
        LambdaQueryWrapperX<DevRepositoryDO> wrapper = new LambdaQueryWrapperX<DevRepositoryDO>()
                .eqIfPresent(DevRepositoryDO::getMatchStatus, request.getMatchStatus())
                .inIfPresent(DevRepositoryDO::getMatchStatus, request.getMatchStatusList())
                .eqIfPresent(DevRepositoryDO::getAnalysisStatus, request.getAnalysisStatus())
                .eqIfPresent(DevRepositoryDO::getRole, request.getRole())
                .eqIfPresent(DevRepositoryDO::getArchived, request.getArchived())
                .eqIfPresent(DevRepositoryDO::getRemoteDeleted, request.getRemoteDeleted());
        applySort(wrapper, request.getSort());
        if (StrUtil.isNotBlank(request.getCodeGroup())) {
            wrapper.likeRight(DevRepositoryDO::getPathWithNamespace, request.getCodeGroup());
        }
        // 推荐把握度：有把握 / 没把握 / 无推荐
        if ("confident".equals(request.getSuggestion())) {
            wrapper.apply("EXISTS (SELECT 1 FROM channel_dev_repo_match m WHERE m.repository_id = channel_dev_repository.id"
                    + " AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                    + " AND m.status <> 'confirmed'"
                    + " AND ((m.ai_confidence IS NOT NULL AND m.ai_confidence >= 0.8) OR m.rule_score >= 60))");
        } else if ("weak".equals(request.getSuggestion())) {
            wrapper.apply("EXISTS (SELECT 1 FROM channel_dev_repo_match m WHERE m.repository_id = channel_dev_repository.id"
                    + " AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                    + " AND m.status <> 'confirmed'"
                    + " AND NOT ((m.ai_confidence IS NOT NULL AND m.ai_confidence >= 0.8) OR m.rule_score >= 60))");
        } else if ("none".equals(request.getSuggestion())) {
            wrapper.apply("NOT EXISTS (SELECT 1 FROM channel_dev_repo_match m WHERE m.repository_id = channel_dev_repository.id"
                    + " AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                    + " AND m.status <> 'confirmed')");
        }
        if (StrUtil.isNotBlank(request.getGroupKey())) {
            wrapper.apply("EXISTS (SELECT 1 FROM channel_dev_repo_group g WHERE g.repository_id = channel_dev_repository.id"
                    + " AND g.tenant_id = channel_dev_repository.tenant_id AND g.deleted = b'0' AND g.group_key = {0})",
                    request.getGroupKey());
        }
        if (StrUtil.isNotBlank(request.getKeyword())) {
            wrapper.and(w -> w
                    .like(DevRepositoryDO::getName, request.getKeyword())
                    .or().like(DevRepositoryDO::getPathWithNamespace, request.getKeyword())
                    .or().apply("EXISTS (SELECT 1 FROM channel_dev_repo_analysis a WHERE a.repository_id = channel_dev_repository.id"
                            + " AND a.tenant_id = channel_dev_repository.tenant_id AND a.deleted = b'0'"
                            + " AND a.one_line LIKE CONCAT('%', {0}, '%'))", request.getKeyword())
                    .or().apply("EXISTS (SELECT 1 FROM channel_project p WHERE p.id = channel_dev_repository.project_id"
                            + " AND p.tenant_id = channel_dev_repository.tenant_id AND p.deleted = b'0'"
                            + " AND p.name LIKE CONCAT('%', {0}, '%'))", request.getKeyword())
                    // 也搜客户名：仓库的推荐候选客户 / 已挂项目的客户
                    .or().apply("EXISTS (SELECT 1 FROM channel_dev_repo_match m"
                            + " JOIN channel_opportunity o ON o.id = m.candidate_id AND o.tenant_id = m.tenant_id"
                            + "   AND o.deleted = b'0' AND m.candidate_type = 'opportunity'"
                            + " JOIN channel_opportunity_party l ON l.opportunity_id = o.id AND l.tenant_id = o.tenant_id"
                            + "   AND l.deleted = b'0' AND l.role = 'end_customer'"
                            + " JOIN channel_party pa ON pa.id = l.party_id AND pa.deleted = b'0'"
                            + " WHERE m.repository_id = channel_dev_repository.id"
                            + "   AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                            + "   AND pa.name LIKE CONCAT('%', {0}, '%'))", request.getKeyword())
                    .or().apply("EXISTS (SELECT 1 FROM channel_dev_repo_match m"
                            + " JOIN channel_project p2 ON p2.id = m.candidate_id AND p2.tenant_id = m.tenant_id"
                            + "   AND p2.deleted = b'0' AND m.candidate_type = 'project'"
                            + " JOIN channel_opportunity o2 ON o2.id = p2.opportunity_id AND o2.tenant_id = p2.tenant_id"
                            + "   AND o2.deleted = b'0'"
                            + " JOIN channel_opportunity_party l2 ON l2.opportunity_id = o2.id AND l2.tenant_id = o2.tenant_id"
                            + "   AND l2.deleted = b'0' AND l2.role = 'end_customer'"
                            + " JOIN channel_party pa2 ON pa2.id = l2.party_id AND pa2.deleted = b'0'"
                            + " WHERE m.repository_id = channel_dev_repository.id"
                            + "   AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                            + "   AND pa2.name LIKE CONCAT('%', {0}, '%'))", request.getKeyword()));
        }
        if (Boolean.TRUE.equals(request.getGroupCollapse())) {
            // 按组折叠：一组算一行，分页在后端按组切，避免一组被分页切开。
            // 先用一次查询拿到「编号 -> 组标识」算出当页组头，只给当页这 20 行补信息（原来是把 300 个仓库全补一遍，上千次查询）
            List<DevRepositoryDO> all = repositoryMapper.selectList(wrapper);
            Map<Long, String> groupOf = groupKeyMap();
            List<DevRepositoryDO> heads = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (DevRepositoryDO row : all) {
                String key = StrUtil.blankToDefault(groupOf.get(row.getId()), "r" + row.getId());
                if (seen.add(key)) {
                    heads.add(row);
                }
            }
            int from = Math.min((request.getPageNo() - 1) * request.getPageSize(), heads.size());
            int to = Math.min(from + request.getPageSize(), heads.size());
            List<DevRepositoryDO> pageList = new ArrayList<>(heads.subList(from, to));
            enrich(pageList);
            return new PageResult<>(pageList, (long) heads.size());
        }
        PageResult<DevRepositoryDO> page = repositoryMapper.selectPage(request, wrapper);
        enrich(page.getList());
        return page;
    }

    /**
     * 列表排序。每个分支都以 id 收尾——翻页和「上一个 / 下一个」都靠它保持稳定。
     *
     * <p>默认按最近活动；给用户几个能「找出想批量选的那批」的角度：
     * 仓库名（对名字）、推荐把握度（先确认有把握的）、
     * 分析状态（失败 / 未分析的排前面，一眼看到没描述的）。
     */
    private void applySort(LambdaQueryWrapperX<DevRepositoryDO> wrapper, String sort) {
        String key = sort == null ? "" : sort;
        switch (key) {
            case "name" -> wrapper.orderByAsc(DevRepositoryDO::getName).orderByDesc(DevRepositoryDO::getId);
            case "newest" -> wrapper.orderByDesc(DevRepositoryDO::getId);
            case "confidence" -> wrapper.last("ORDER BY (SELECT MAX(GREATEST(IFNULL(m.ai_confidence, 0),"
                    + " IFNULL(m.rule_score, 0) / 100)) FROM channel_dev_repo_match m"
                    + " WHERE m.repository_id = channel_dev_repository.id"
                    + " AND m.tenant_id = channel_dev_repository.tenant_id AND m.deleted = b'0'"
                    + " AND m.status <> 'confirmed') DESC, channel_dev_repository.id DESC");
            case "analysis" -> wrapper.last("ORDER BY CASE analysis_status WHEN 'failed' THEN 0"
                    + " WHEN 'none' THEN 1 WHEN 'queued' THEN 2 WHEN 'running' THEN 3 ELSE 4 END,"
                    + " last_activity_at DESC, id DESC");
            default -> wrapper.orderByDesc(DevRepositoryDO::getLastActivityAt).orderByDesc(DevRepositoryDO::getId);
        }
    }

    /** 编号 -> 组标识（一次查询） */
    private Map<Long, String> groupKeyMap() {
        Map<Long, String> groupOf = new java.util.HashMap<>();
        for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT repository_id, group_key"
                + " FROM channel_dev_repo_group WHERE tenant_id=? AND deleted=0", ChannelTenantContext.tenantId())) {
            groupOf.put(((Number) item.get("repository_id")).longValue(), String.valueOf(item.get("group_key")));
        }
        return groupOf;
    }

    /** 列表补充：AI 一句话、已挂项目名 */
    private void enrich(List<DevRepositoryDO> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Long tenant = ChannelTenantContext.tenantId();
        // 同组信息一次算完
        Map<String, Integer> groupSizes = new java.util.HashMap<>();
        for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT group_key, COUNT(*) c FROM channel_dev_repo_group"
                + " WHERE tenant_id=? AND deleted=0 GROUP BY group_key", tenant)) {
            groupSizes.put(String.valueOf(item.get("group_key")), ((Number) item.get("c")).intValue());
        }
        Map<Long, String> groupOf = groupKeyMap();
        for (DevRepositoryDO row : rows) {
            String key = groupOf.get(row.getId());
            row.setGroupKey(key);
            row.setGroupSize(key == null ? null : groupSizes.getOrDefault(key, 1));
            // 按时间取最近一次：这张表的 id 顺序和时间反了（历史重建时 AUTO_INCREMENT 被重置），
            // 按 id DESC 会拿到老失败记录，重跑多少次列表都不更新
            List<String> oneLine = jdbcTemplate.queryForList("SELECT one_line FROM channel_dev_repo_analysis"
                    + " WHERE tenant_id=? AND repository_id=? AND deleted=0"
                    + " ORDER BY COALESCE(finished_time, create_time) DESC, id DESC LIMIT 1",
                    String.class, tenant, row.getId());
            if (!oneLine.isEmpty()) {
                row.setOneLine(oneLine.get(0));
            }
            // 推荐项目：AI 选中的优先，否则规则分最高的
            List<Map<String, Object>> top = jdbcTemplate.queryForList("SELECT m.candidate_type, m.candidate_id,"
                    + " m.ai_confidence, m.rule_score, m.rule_detail FROM channel_dev_repo_match m WHERE m.tenant_id=?"
                    + " AND m.deleted=0 AND m.repository_id=? AND m.status<>'confirmed'"
                    + " ORDER BY (m.ai_confidence IS NOT NULL) DESC, m.rule_score DESC LIMIT 1", tenant, row.getId());
            if (!top.isEmpty()) {
                Map<String, Object> match = top.get(0);
                Long candidateId = ((Number) match.get("candidate_id")).longValue();
                String candidateType = String.valueOf(match.get("candidate_type"));
                String name = "project".equals(candidateType)
                        ? jdbcTemplate.queryForList("SELECT name FROM channel_project WHERE tenant_id=? AND id=?"
                                + " AND deleted=0", String.class, tenant, candidateId).stream().findFirst().orElse(null)
                        : jdbcTemplate.queryForList("SELECT name FROM channel_opportunity WHERE tenant_id=? AND id=?"
                                + " AND deleted=0", String.class, tenant, candidateId).stream().findFirst().orElse(null);
                row.setRecommendName(name);
                row.setRecommendType(candidateType);
                row.setRecommendId(candidateId);
                row.setRecommendByAi(match.get("ai_confidence") != null);
                row.setRecommendConfidence(match.get("ai_confidence") == null ? null
                        : new java.math.BigDecimal(String.valueOf(match.get("ai_confidence"))));
                Map<String, Object> detail = parseDetail(match.get("rule_detail"));
                row.setRecommendCustomer(detail == null ? null : (String) detail.get("customer"));
                Object hits = detail == null ? null : detail.get("hits");
                row.setRecommendHits(hits == null ? null
                        : StrUtil.join(" · ", (java.util.List<?>) hits));
                Object breakdown = detail == null ? null : detail.get("breakdown");
                if (breakdown instanceof java.util.List<?> list) {
                    row.setRecommendBreakdownTop(list.stream().limit(2)
                            .map((item) -> (Map<String, Object>) item).toList());
                }
                // 能不能批量确认
                Object confidence = match.get("ai_confidence");
                Object ruleScore = match.get("rule_score");
                row.setAutoConfirmable(confidence != null
                        ? new java.math.BigDecimal(String.valueOf(confidence)).compareTo(new java.math.BigDecimal("0.8")) >= 0
                        : ruleScore != null && new java.math.BigDecimal(String.valueOf(ruleScore))
                                .compareTo(new java.math.BigDecimal("60")) >= 0);
            }
            if (row.getProjectId() != null) {
                List<String> name = jdbcTemplate.queryForList("SELECT name FROM channel_project"
                        + " WHERE tenant_id=? AND id=? AND deleted=0", String.class, tenant, row.getProjectId());
                if (!name.isEmpty()) {
                    row.setProjectName(name.get(0));
                }
            }
        }
        // 组内角色 / 组内已挂成员（组行用）
        Map<String, List<String>> groupRoles = new java.util.HashMap<>();
        Map<String, List<String>> groupAttached = new java.util.HashMap<>();
        if (!groupSizes.isEmpty()) {
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT g.group_key, r.role, r.name,"
                    + " p.name project_name FROM channel_dev_repo_group g"
                    + " JOIN channel_dev_repository r ON r.id = g.repository_id AND r.tenant_id = g.tenant_id"
                    + "   AND r.deleted=b'0'"
                    + " LEFT JOIN channel_project p ON p.id = r.project_id AND p.deleted=b'0'"
                    + " WHERE g.tenant_id=? AND g.deleted=0", tenant)) {
                String key = String.valueOf(item.get("group_key"));
                if (item.get("role") != null) {
                    groupRoles.computeIfAbsent(key, k -> new ArrayList<>()).add(String.valueOf(item.get("role")));
                }
                if (item.get("project_name") != null) {
                    groupAttached.computeIfAbsent(key, k -> new ArrayList<>())
                            .add(item.get("name") + " → " + item.get("project_name"));
                }
            }
        }
        // 分析进度（进行中的子运行记录）
        Map<Long, String> progress = new java.util.HashMap<>();
        List<Long> runningIds = rows.stream().filter((row) -> "running".equals(row.getAnalysisStatus()))
                .map(DevRepositoryDO::getId).toList();
        if (!runningIds.isEmpty()) {
            String in = runningIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            for (Map<String, Object> item : jdbcTemplate.queryForList("SELECT repository_id, progress_done,"
                    + " progress_total FROM channel_dev_run_log WHERE tenant_id=? AND deleted=0"
                    + " AND status='running' AND progress_total > 0 AND repository_id IN (" + in + ")"
                    + " ORDER BY id DESC", tenant)) {
                progress.putIfAbsent(((Number) item.get("repository_id")).longValue(),
                        item.get("progress_done") + " / " + item.get("progress_total"));
            }
        }
        for (DevRepositoryDO row : rows) {
            row.setGroupRoles(groupRoles.get(row.getGroupKey()));
            row.setGroupAttached(groupAttached.get(row.getGroupKey()));
            row.setAnalysisProgress(progress.get(row.getId()));
        }
        // 最后提交人：当页一次查完，别每行一条
        List<Long> ids = rows.stream().map(DevRepositoryDO::getId).filter(java.util.Objects::nonNull).toList();
        if (!ids.isEmpty()) {
            String in = ids.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
            Map<Long, String> committer = new java.util.HashMap<>();
            for (Map<String, Object> item : jdbcTemplate.queryForList(
                    "SELECT c.repository_id, c.author_name FROM channel_dev_commit c"
                            + " JOIN (SELECT repository_id, MAX(committed_at) mx FROM channel_dev_commit"
                            + "   WHERE tenant_id=? AND deleted=0 AND repository_id IN (" + in + ")"
                            + "   GROUP BY repository_id) t"
                            + "  ON t.repository_id=c.repository_id AND t.mx=c.committed_at"
                            + " WHERE c.tenant_id=? AND c.deleted=0", tenant, tenant)) {
                committer.putIfAbsent(((Number) item.get("repository_id")).longValue(),
                        item.get("author_name") == null ? null : String.valueOf(item.get("author_name")));
            }
            for (DevRepositoryDO row : rows) {
                row.setLastCommitter(committer.get(row.getId()));
            }
        }
    }

    /** 解析 rule_detail（拿依据标签和候选客户） */
    @SuppressWarnings("unchecked")
    private Map<String, Object> parseDetail(Object detail) {
        if (detail == null || StrUtil.isBlank(String.valueOf(detail))) {
            return null;
        }
        try {
            return com.company.sales.framework.common.util.json.JsonUtils.parseObject(String.valueOf(detail), Map.class);
        } catch (RuntimeException error) {
            return null;
        }
    }

    private static String rootMessage(RuntimeException error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return StrUtil.maxLength(error.getMessage() + "（根因：" + root.getMessage() + "）", 990);
    }

    /** 各匹配状态的数量（页面顶部） */
    public Map<String, Long> counts() {
        businessGuard.requirePermission("channel:project-dev:query");
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT match_status, COUNT(*) total FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 GROUP BY match_status", tenant)) {
            counts.put(String.valueOf(row.get("match_status")), ((Number) row.get("total")).longValue());
        }
        counts.putIfAbsent("total", repositoryMapper.selectCount(new LambdaQueryWrapperX<DevRepositoryDO>())
                .longValue());
        // 页签上的数字：前端按这几个人造 key 取，取不到就显示 0
        // （以前只返回 match_status，于是「内部项目 / 分析失败 / 搁置·忽略」三个页签永远是 0）
        counts.put("shelvedIgnored", counts.getOrDefault("shelved", 0L) + counts.getOrDefault("ignored", 0L));
        counts.put("analysisFailed", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='failed'", Long.class, tenant));
        return counts;
    }

    /** 增量同步任务用：已匹配仓库的最近活动时间是否变了（变了才去拉提交） */
    public List<DevRepositoryDO> activeAfter(LocalDateTime time) {
        return repositoryMapper.selectActiveAfter(time);
    }

    /** 状态栏：同步/分析/审查/额度 */
    public Map<String, Object> statusBar() {
        businessGuard.requirePermission("channel:project-dev:query");
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        // summary 可能为空：不要 toMap（遇到 null 值会 NPE）；一条记录都没有时也不能报错
        List<Map<String, Object>> lastSync = jdbcTemplate.queryForList(
                "SELECT status, summary, started_time FROM channel_dev_run_log"
                        + " WHERE tenant_id=? AND deleted=0 AND type='catalog_sync' ORDER BY id DESC LIMIT 1", tenant);
        result.put("lastSync", lastSync.isEmpty() ? null : lastSync.get(0));
        result.put("queued", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='queued'", Long.class, tenant));
        result.put("analyzing", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='running'", Long.class, tenant));
        result.put("analyzedToday", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repo_analysis"
                + " WHERE tenant_id=? AND status='completed' AND finished_time>=CURDATE()", Long.class, tenant));
        result.put("analysisFailed", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='failed'", Long.class, tenant));
        result.put("reviewPending", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_task"
                + " WHERE tenant_id=? AND deleted=0 AND status='pending'", Long.class, tenant));
        result.put("reviewedToday", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_task"
                + " WHERE tenant_id=? AND deleted=0 AND status='completed' AND finished_time>=CURDATE()",
                Long.class, tenant));
        result.put("tokensUsed", settingService.usedTokensToday());
        // 近 7 天日均用量，方便定上限
        Long weekTotal = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(input_tokens+output_tokens),0) FROM channel_ai_run"
                + " WHERE tenant_id=? AND create_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)"
                + " AND agent_code IN ('repo_analysis','repo_match_judge','code_review')", Long.class, tenant);
        result.put("tokensWeekAvg", weekTotal == null ? 0 : weekTotal / 7);
        // 今日各类型汇总（运行记录页顶部）
        Map<String, Map<String, Object>> todaySummary = new java.util.LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT type, COUNT(*) total,"
                + " SUM(CASE WHEN status='success' THEN 1 ELSE 0 END) success,"
                + " SUM(CASE WHEN status='failed' THEN 1 ELSE 0 END) failed"
                + " FROM channel_dev_run_log WHERE tenant_id=? AND deleted=0 AND parent_id IS NULL"
                + " AND started_time >= CURDATE() GROUP BY type", tenant)) {
            todaySummary.put(String.valueOf(row.get("type")), row);
        }
        result.put("todaySummary", todaySummary);
        result.put("tokensBudget", settingService.get().getDailyTokenBudget());
        // 正在跑的同步（概况条读这个显示「3/12」）
        List<Map<String, Object>> running = jdbcTemplate.queryForList(
                "SELECT id, progress_done, progress_total FROM channel_dev_run_log"
                        + " WHERE tenant_id=? AND deleted=0 AND type='catalog_sync' AND status='running'"
                        + " ORDER BY id DESC LIMIT 1", tenant);
        if (running.isEmpty()) {
            result.put("runningSync", null);
        } else {
            Map<String, Object> item = running.get(0);
            result.put("runningSync", Map.of("runId", item.get("id"),
                    "done", item.get("progress_done") == null ? 0 : item.get("progress_done"),
                    "total", item.get("progress_total") == null ? 0 : item.get("progress_total")));
        }
        // 分析队列预计完成时间：队列每 5 分钟处理 2 个（见 channelDevAnalyzeJob），
        // 不是「平均耗时 × 排队数」——那样会乐观两三倍
        Long queued = (Long) result.get("queued");
        long etaMs = queued == null || queued <= 0 ? 0 : (queued + 1) / 2 * 5 * 60 * 1000L;
        result.put("queueEta", etaMs <= 0 ? null
                : java.time.LocalDateTime.now().plusSeconds(etaMs / 1000).toString().replace('T', ' ').substring(0, 16));
        // 各页签数量
        result.put("unanalyzed", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND match_status='unanalyzed'", Long.class, tenant));
        result.put("shelvedIgnored", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND match_status IN ('shelved','ignored')", Long.class, tenant));
        result.put("internalCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND match_status='internal'", Long.class, tenant));
        // 待确认里「AI 有把握」的数量：和实际批量确认（pickBatchTarget）同一套规则
        // 还没深度分析的仓库数（全量深度分析前弹确认用）
        result.put("deepPending", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.archived=b'0' AND r.remote_deleted=b'0'"
                + " AND r.match_status NOT IN ('ignored','shelved')"
                + " AND NOT EXISTS (SELECT 1 FROM channel_dev_repo_analysis a WHERE a.tenant_id=r.tenant_id"
                + "   AND a.repository_id=r.id AND a.deleted=0 AND a.level='deep'"
                + "   AND a.status IN ('running','completed'))", Long.class, tenant));
        result.put("confidentCount", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.match_status='pending'"
                + " AND EXISTS (SELECT 1 FROM channel_dev_repo_match m WHERE m.repository_id=r.id"
                + "   AND m.tenant_id=r.tenant_id AND m.deleted=b'0' AND m.status<>'confirmed'"
                + "   AND ((r.ai_judged=b'1' AND m.ai_confidence >= 0.8)"
                + "     OR (COALESCE(r.ai_judged,b'0')=b'0' AND m.rule_score >= 60)))", Long.class, tenant));
        return result;
    }

    /** 概览右栏：活跃度 + 分析是否过时 */
    public Map<String, Object> activity(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("weekCommits", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_commit"
                + " WHERE tenant_id=? AND deleted=0 AND repository_id=?"
                + " AND committed_at >= DATE_SUB(NOW(), INTERVAL 7 DAY)", Long.class, tenant, repositoryId));
        List<Map<String, Object>> last = jdbcTemplate.queryForList("SELECT author_name, committed_at FROM channel_dev_commit"
                + " WHERE tenant_id=? AND deleted=0 AND repository_id=? ORDER BY committed_at DESC LIMIT 1",
                tenant, repositoryId);
        result.put("lastCommitter", last.isEmpty() ? null : last.get(0).get("author_name"));
        result.put("lastCommitAt", last.isEmpty() ? null : last.get(0).get("committed_at"));
        result.put("openChangeRequests", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_change_request"
                + " WHERE tenant_id=? AND deleted=0 AND repository_id=? AND UPPER(state) NOT IN ('MERGED','CLOSED')",
                Long.class, tenant, repositoryId));
        result.put("openIssues", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue"
                + " WHERE tenant_id=? AND deleted=0 AND repository_id=? AND status='open'", Long.class, tenant, repositoryId));
        result.put("blockerIssues", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue"
                + " WHERE tenant_id=? AND deleted=0 AND repository_id=? AND status='open' AND severity='blocker'",
                Long.class, tenant, repositoryId));
        // 分析之后又有多少提交（结果可能过时）
        List<Map<String, Object>> analysis = jdbcTemplate.queryForList("SELECT head_sha, finished_time"
                + " FROM channel_dev_repo_analysis WHERE tenant_id=? AND deleted=0 AND repository_id=?"
                + " AND status='completed' ORDER BY COALESCE(finished_time, create_time) DESC, id DESC LIMIT 1",
                tenant, repositoryId);
        if (analysis.isEmpty()) {
            result.put("headSha", null);
            result.put("commitsSince", 0L);
        } else {
            String headSha = analysis.get(0).get("head_sha") == null ? null : String.valueOf(analysis.get(0).get("head_sha"));
            result.put("headSha", headSha);
            Object finished = analysis.get(0).get("finished_time");
            result.put("commitsSince", finished == null ? 0L
                    : jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_commit"
                            + " WHERE tenant_id=? AND deleted=0 AND repository_id=? AND committed_at > ?",
                            Long.class, tenant, repositoryId, finished));
        }
        return result;
    }

    /** 发给模型的完整输入（已打码）；需要源码查看权限 */
    public Map<String, Object> aiInput(Long aiRunId) {
        businessGuard.requirePermission("channel:dev-code:view");
        // 只允许研发的三类调用；并按仓库可见范围校验
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT agent_code, model_id, input_content,"
                + " input_references FROM channel_ai_run WHERE tenant_id=? AND id=? AND agent_code IN"
                + " ('repo_analysis','repo_match_judge','code_review')",
                ChannelTenantContext.tenantId(), aiRunId);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        if (rows.isEmpty()) {
            return result;
        }
        // 拿不到仓库编号、或仓库不存在（对当前用户不可见）一律拒绝，否则按编号就能读别人仓库的内容
        Long repositoryId = repositoryIdOf(rows.get(0).get("input_references"));
        DevRepositoryDO repository = repositoryId == null ? null : repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "无权查看这个仓库发给模型的内容");
        }
        // 仓库挂了商机就按商机可见范围校验
        if (repository.getOpportunityId() != null) {
            businessGuard.requireOpportunity(repository.getOpportunityId(), false);
        }
        result.put("agentCode", rows.get(0).get("agent_code"));
        result.put("modelId", rows.get(0).get("model_id"));
        Object content = rows.get(0).get("input_content");
        // 显示与复制的都是打码后的内容
        result.put("content", content == null ? null
                : ChannelDevRepoAnalysisService.sanitize(String.valueOf(content)));
        return result;
    }

    /** 清理 30 天前「发给模型的完整输入」（保留记录本身）；挂在每天的清理任务上 */
    public int cleanExpiredAiInput() {
        return jdbcTemplate.update("UPDATE channel_ai_run SET input_content=NULL WHERE tenant_id=?"
                + " AND input_content IS NOT NULL AND create_time < DATE_SUB(NOW(), INTERVAL 30 DAY)",
                ChannelTenantContext.tenantId());
    }

    /** 最近一次推荐的流程数字（推荐流程条用） */
    public Map<String, Object> suggestTrace(Long repositoryId) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT detail_json FROM channel_dev_run_log"
                + " WHERE tenant_id=? AND deleted=0 AND type='suggest' AND repository_id=?"
                + " ORDER BY id DESC LIMIT 1", ChannelTenantContext.tenantId(), repositoryId);
        if (rows.isEmpty() || rows.get(0).get("detail_json") == null) {
            return null;
        }
        try {
            return com.company.sales.framework.common.util.json.JsonUtils.parseObject(
                    String.valueOf(rows.get(0).get("detail_json")), Map.class);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 从 input_references JSON 里取仓库编号 */
    private Long repositoryIdOf(Object references) {
        if (references == null) {
            return null;
        }
        try {
            Map<String, Object> map = com.company.sales.framework.common.util.json.JsonUtils.parseObject(
                    String.valueOf(references), Map.class);
            Object value = map == null ? null : map.get("repositoryId");
            return value == null ? null : Long.valueOf(String.valueOf(value));
        } catch (RuntimeException error) {
            return null;
        }
    }

    public DevRepositoryDO get(Long id) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectById(id);
    }

    /**
     * 后台任务用：没有登录用户，不能走 {@link #get} 的权限校验（会抛「无权访问」，
     * 深度分析队列每轮都失败、拿不到本地副本，侦察与代码检索整段失效）。只给系统内部调用，不对接口开放。
     */
    public DevRepositoryDO getForSystem(Long id) {
        return repositoryMapper.selectById(id);
    }

    /** 商机下的项目已挂的仓库（商机详情「研发」页签） */
    public List<DevRepositoryDO> byOpportunity(Long opportunityId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getOpportunityId, opportunityId)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

    /** 商机研发页签：仓库分组 + 汇总 + 跨仓库最近提交 + 待处理问题 */
    public Map<String, Object> opportunityDev(Long opportunityId) {
        businessGuard.requirePermission("channel:project-dev:query");
        // 知道商机编号也不能看别人的：按商机可见范围校验
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();
        List<DevRepositoryDO> repositories = byOpportunity(opportunityId);
        enrich(repositories);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("repositories", repositories);
        // 汇总
        Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("repositoryCount", repositories.size());
        summary.put("weekCommits", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_commit c"
                + " JOIN channel_dev_repository r ON r.id = c.repository_id AND r.tenant_id = c.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND r.opportunity_id=?"
                + " AND c.committed_at >= DATE_SUB(NOW(), INTERVAL 7 DAY)", Long.class, tenant, opportunityId));
        summary.put("openChangeRequests", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_change_request cr"
                + " JOIN channel_dev_repository r ON r.id = cr.repository_id AND r.tenant_id = cr.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE cr.tenant_id=? AND cr.deleted=0 AND r.opportunity_id=?"
                + " AND UPPER(cr.state) NOT IN ('MERGED','CLOSED')", Long.class, tenant, opportunityId));
        summary.put("openIssues", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue i"
                + " JOIN channel_dev_repository r ON r.id = i.repository_id AND r.tenant_id = i.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='open' AND r.opportunity_id=?",
                Long.class, tenant, opportunityId));
        summary.put("blockerIssues", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_ai_review_issue i"
                + " JOIN channel_dev_repository r ON r.id = i.repository_id AND r.tenant_id = i.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='open' AND i.severity='blocker'"
                + " AND r.opportunity_id=?", Long.class, tenant, opportunityId));
        result.put("summary", summary);
        // 跨仓库最近提交（带仓库名）
        result.put("recentCommits", jdbcTemplate.queryForList("SELECT c.sha, c.message, c.author_name, c.committed_at,"
                + " r.name repository_name FROM channel_dev_commit c"
                + " JOIN channel_dev_repository r ON r.id = c.repository_id AND r.tenant_id = c.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND r.opportunity_id=?"
                + " ORDER BY c.committed_at DESC LIMIT 10", tenant, opportunityId));
        // 待处理问题前 5（带仓库名）
        result.put("issues", jdbcTemplate.queryForList("SELECT i.id, i.title, i.severity, i.file_path, i.line_start,"
                + " i.status, i.task_id, r.name repository_name FROM channel_ai_review_issue i"
                + " JOIN channel_dev_repository r ON r.id = i.repository_id AND r.tenant_id = i.tenant_id"
                + "   AND r.deleted = b'0'"
                + " WHERE i.tenant_id=? AND i.deleted=0 AND i.status='open' AND r.opportunity_id=?"
                + " ORDER BY FIELD(i.severity,'blocker','major','minor','info'), i.id DESC LIMIT 5",
                tenant, opportunityId));
        return result;
    }

    /** 同组仓库（含自己） */
    public List<DevRepositoryDO> groupMembers(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<DevRepositoryDO> members = new java.util.ArrayList<>();
        DevRepositoryDO self = repositoryMapper.selectById(repositoryId);
        if (self != null) {
            members.add(self);
        }
        members.addAll(groupService.members(repositoryId));
        // 不补的话前端一律显示「未挂」
        enrich(members);
        return members;
    }

    /** 已有的内部项目（「设为内部项目」先让人从里面选） */
    public List<Map<String, Object>> internalProjects() {
        businessGuard.requirePermission("channel:project-dev:query");
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id, name FROM channel_project"
                + " WHERE tenant_id=? AND deleted=0 AND internal=b'1' ORDER BY id DESC LIMIT 200",
                ChannelTenantContext.tenantId())) {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("id", row.get("id"));
            item.put("name", row.get("name"));
            result.add(item);
        }
        return result;
    }

    /** 挂仓库弹窗顶部：推荐里候选是这个商机或其项目的仓库（按把握度排序） */
    public List<Map<String, Object>> suggestedFor(Long opportunityId) {
        businessGuard.requirePermission("channel:project-dev:query");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT m.repository_id, m.candidate_type, m.candidate_id, m.ai_confidence, m.rule_score,"
                        + " r.name repository_name, r.role, r.match_status"
                        + " FROM channel_dev_repo_match m"
                        + " JOIN channel_dev_repository r ON r.id = m.repository_id AND r.tenant_id = m.tenant_id"
                        + "   AND r.deleted = b'0'"
                        + " WHERE m.tenant_id=? AND m.deleted=0 AND m.status <> 'confirmed'"
                        + "   AND r.match_status IN ('pending','unanalyzed')"
                        + "   AND ((m.candidate_type = 'opportunity' AND m.candidate_id = ?)"
                        + "     OR (m.candidate_type = 'project' AND m.candidate_id IN"
                        + "        (SELECT p.id FROM channel_project p WHERE p.tenant_id=? AND p.deleted=b'0'"
                        + "          AND p.opportunity_id = ?)))"
                        + " ORDER BY (m.ai_confidence IS NOT NULL) DESC, m.ai_confidence DESC, m.rule_score DESC"
                        + " LIMIT 50", tenant, opportunityId, tenant, opportunityId)) {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            item.put("repositoryId", row.get("repository_id"));
            item.put("repositoryName", row.get("repository_name"));
            item.put("role", row.get("role"));
            item.put("candidateType", row.get("candidate_type"));
            item.put("candidateId", row.get("candidate_id"));
            item.put("confidence", row.get("ai_confidence"));
            item.put("ruleScore", row.get("rule_score"));
            result.add(item);
        }
        return result;
    }

    /** 项目已挂的仓库（项目「研发」页签） */
    public List<DevRepositoryDO> byProject(Long projectId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getProjectId, projectId)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

}
