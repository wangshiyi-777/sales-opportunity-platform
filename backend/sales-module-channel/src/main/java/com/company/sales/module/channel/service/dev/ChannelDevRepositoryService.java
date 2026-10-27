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
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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

    /** 异步同步用的线程池（4 个足够，同步很少并发） */
    private final java.util.concurrent.ExecutorService syncPool = java.util.concurrent.Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "dev-catalog-sync");
        thread.setDaemon(true);
        return thread;
    });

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
        Long runId = runLogService.start("catalog_sync", "manual", null, null, 0);
        syncPool.submit(() -> {
            com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenantId);
            try {
                syncInternal(false, runId);
            } catch (RuntimeException error) {
                log.warn("[syncCatalogAsync][同步失败：{}]", error.getMessage());
            } finally {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
            }
        });
        return runId;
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
                    seen.add(remote.id());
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
                    Map.of("created", created, "updated", updated, "removed", removed), null, null, 0, 0, startedMs);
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
        // 关键词：仓库名 / 代码组路径 / AI 一句话 / 已挂项目名 模糊匹配
        LambdaQueryWrapperX<DevRepositoryDO> wrapper = new LambdaQueryWrapperX<DevRepositoryDO>()
                .eqIfPresent(DevRepositoryDO::getMatchStatus, request.getMatchStatus())
                .eqIfPresent(DevRepositoryDO::getAnalysisStatus, request.getAnalysisStatus())
                .eqIfPresent(DevRepositoryDO::getRole, request.getRole())
                .eqIfPresent(DevRepositoryDO::getArchived, request.getArchived())
                .eqIfPresent(DevRepositoryDO::getRemoteDeleted, request.getRemoteDeleted())
                .orderByDesc(DevRepositoryDO::getLastActivityAt);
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
                            + " AND p.name LIKE CONCAT('%', {0}, '%'))", request.getKeyword()));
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
            List<String> oneLine = jdbcTemplate.queryForList("SELECT one_line FROM channel_dev_repo_analysis"
                    + " WHERE tenant_id=? AND repository_id=? AND deleted=0 ORDER BY id DESC LIMIT 1",
                    String.class, tenant, row.getId());
            if (!oneLine.isEmpty()) {
                row.setOneLine(oneLine.get(0));
            }
            // 推荐项目：AI 选中的优先，否则规则分最高的
            List<Map<String, Object>> top = jdbcTemplate.queryForList("SELECT m.candidate_type, m.candidate_id,"
                    + " m.ai_confidence, m.rule_score FROM channel_dev_repo_match m WHERE m.tenant_id=?"
                    + " AND m.deleted=0 AND m.repository_id=? AND m.status<>'confirmed'"
                    + " ORDER BY (m.ai_confidence IS NOT NULL) DESC, m.rule_score DESC LIMIT 1", tenant, row.getId());
            if (!top.isEmpty()) {
                Map<String, Object> match = top.get(0);
                Long candidateId = ((Number) match.get("candidate_id")).longValue();
                String name = "project".equals(match.get("candidate_type"))
                        ? jdbcTemplate.queryForList("SELECT name FROM channel_project WHERE tenant_id=? AND id=?"
                                + " AND deleted=0", String.class, tenant, candidateId).stream().findFirst().orElse(null)
                        : jdbcTemplate.queryForList("SELECT name FROM channel_opportunity WHERE tenant_id=? AND id=?"
                                + " AND deleted=0", String.class, tenant, candidateId).stream().findFirst().orElse(null);
                row.setRecommendName(name);
                row.setRecommendByAi(match.get("ai_confidence") != null);
                row.setRecommendConfidence(match.get("ai_confidence") == null ? null
                        : new java.math.BigDecimal(String.valueOf(match.get("ai_confidence"))));
            }
            if (row.getProjectId() != null) {
                List<String> name = jdbcTemplate.queryForList("SELECT name FROM channel_project"
                        + " WHERE tenant_id=? AND id=? AND deleted=0", String.class, tenant, row.getProjectId());
                if (!name.isEmpty()) {
                    row.setProjectName(name.get(0));
                }
            }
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
        result.put("tokensBudget", settingService.get().getDailyTokenBudget());
        return result;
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

    /** 同组仓库（含自己） */
    public List<DevRepositoryDO> groupMembers(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<DevRepositoryDO> members = new java.util.ArrayList<>();
        DevRepositoryDO self = repositoryMapper.selectById(repositoryId);
        if (self != null) {
            members.add(self);
        }
        members.addAll(groupService.members(repositoryId));
        return members;
    }

    /** 项目已挂的仓库（项目「研发」页签） */
    public List<DevRepositoryDO> byProject(Long projectId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .eq(DevRepositoryDO::getProjectId, projectId)
                .orderByDesc(DevRepositoryDO::getLastActivityAt));
    }

}
