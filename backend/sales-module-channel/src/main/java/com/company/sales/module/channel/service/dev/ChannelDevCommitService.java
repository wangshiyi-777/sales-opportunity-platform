package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.dal.dataobject.dev.DevChangeRequestDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevCommitDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevMemberMapDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevSyncLogDO;
import com.company.sales.module.channel.dal.mysql.dev.DevChangeRequestMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevCommitMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevMemberMapMapper;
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
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 已匹配仓库的提交与合并请求同步：轮询为主（只有活动时间变过的仓库才去拉），成员按邮箱映射到系统用户。
 *
 * <p>待匹配和已忽略的仓库只保留列表信息和分析报告，不同步提交。
 */
@Slf4j
@Service
public class ChannelDevCommitService {

    private static final int FETCH_LIMIT = 100;

    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private DevCommitMapper commitMapper;
    @Resource private DevChangeRequestMapper changeRequestMapper;
    @Resource private DevMemberMapMapper memberMapMapper;
    @Resource private DevSyncLogMapper syncLogMapper;
    @Resource private CodeupClient codeupClient;
    @Resource private ChannelAiReviewService aiReviewService;
    @Resource private ChannelDevSettingService settingService;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelDevMirrorService mirrorService;

    public record SyncResult(int repositories, int commits, int changeRequests) {
    }

    /** 同步所有已匹配（含内部项目）仓库 */
    public SyncResult syncMatched() {
        businessGuard.requirePermission("channel:project-dev:update");
        return syncMatchedInternal();
    }

    /** 定时任务用：不校验接口权限 */
    public SyncResult syncMatchedAsSystem() {
        return syncMatchedInternal();
    }

    private SyncResult syncMatchedInternal() {
        long startedMs = System.currentTimeMillis();
        Long runId = runLogService.start("commit_sync", "job", null, null, 0);
        List<DevRepositoryDO> repositories = repositoryMapper.selectList(new LambdaQueryWrapperX<DevRepositoryDO>()
                .in(DevRepositoryDO::getMatchStatus, List.of("matched", "internal"))
                .eq(DevRepositoryDO::getRemoteDeleted, false));
        if (repositories.isEmpty()) {
            runLogService.finish(runId, "skipped", "没有已挂项目的仓库", startedMs);
            return new SyncResult(0, 0, 0);
        }
        int commits = 0;
        int requests = 0;
        int failedCount = 0;
        int changedRepos = 0;
        for (DevRepositoryDO repository : repositories) {
            // 先建子记录（送审要挂触发关系），没变化就删掉，避免刷屏
            Long childRun = runLogService.start("commit_sync", "job", repository.getId(), null, 0, runId);
            try {
                SyncResult one = syncRepository(repository, childRun);
                commits += one.commits();
                requests += one.changeRequests();
                if (one.commits() > 0 || one.changeRequests() > 0) {
                    changedRepos++;
                    runLogService.finish(childRun, "success",
                            String.format("提交 %d，合并请求 %d", one.commits(), one.changeRequests()),
                            null, null, null, 0, 0, System.currentTimeMillis(),
                            List.of(ChannelDevRunLogService.target("repository", repository.getId(), repository.getName())),
                            List.of(ChannelDevRunLogService.kv("本轮新提交", one.commits()),
                                    ChannelDevRunLogService.kv("新合并请求", one.changeRequests())),
                            List.of(ChannelDevRunLogService.change(repository.getName(), "提交",
                                    "—", "新提交 " + one.commits() + " 条")));
                } else {
                    runLogService.drop(childRun);
                }
            } catch (RuntimeException error) {
                failedCount++;
                runLogService.finish(childRun, "failed", "同步失败", null,
                        StrUtil.maxLength(error.getMessage(), 990), null, 0, 0, System.currentTimeMillis(),
                        List.of(ChannelDevRunLogService.target("repository", repository.getId(), repository.getName())),
                        null, null);
                log.warn("[syncMatched][仓库({}) 同步失败：{}]", repository.getId(), error.getMessage());
            }
        }
        // 这一轮全都没变化就不写批次记录（否则每 10 分钟一条「成功」把页面淹掉）
        if (changedRepos == 0 && failedCount == 0) {
            runLogService.drop(runId);
            return new SyncResult(repositories.size(), 0, 0);
        }
        runLogService.finish(runId, failedCount > 0 ? "partial" : "success",
                String.format("同步 %d 个仓库：%d 个有变化（提交 %d，合并请求 %d）%s", repositories.size(), changedRepos,
                        commits, requests, failedCount > 0 ? "，失败 " + failedCount + " 个" : ""), startedMs);
        return new SyncResult(repositories.size(), commits, requests);
    }

    /** 同步一个仓库（轮询用：活动时间没变就不用拉）；单仓库各自提交，不包大事务 */
    public SyncResult syncRepository(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        return syncRepository(repository, null);
    }

    private SyncResult syncRepository(DevRepositoryDO repository, Long childRun) {
        DevSyncLogDO syncLog = DevSyncLogDO.builder().scope("repository").repositoryId(repository.getId())
                .triggerType("poll").status("running").fetched(0).startedTime(LocalDateTime.now()).build();
        syncLogMapper.insert(syncLog);
        // 起点取「库里最新一条提交时间往前推 7 天」：只按上次同步时间会漏掉「后推送的旧提交」
        LocalDateTime since = latestCommitTime(repository);
        if (since == null) {
            since = repository.getLastCommitSyncedAt();
        }
        boolean firstSync = since == null;
        int commits = 0;
        int requests = 0;
        try {
            // 有本地副本就读 git（先拉增量再 git log），没有才退回 Codeup 接口
            List<CodeupClient.Commit> remoteCommits = mirrorService.gitLog(repository,
                    repository.getDefaultBranch(), since, FETCH_LIMIT);
            if (remoteCommits == null) {
                remoteCommits = codeupClient.listCommits(repository.getCodeupRepositoryId(),
                        repository.getDefaultBranch(), since, FETCH_LIMIT);
            }
            for (CodeupClient.Commit remote : remoteCommits) {
                DevCommitDO existing = commitMapper.selectOne(new LambdaQueryWrapperX<DevCommitDO>()
                        .eq(DevCommitDO::getRepositoryId, repository.getId()).eq(DevCommitDO::getSha, remote.sha()));
                if (existing != null) {
                    continue;
                }
                commitMapper.insert(DevCommitDO.builder().repositoryId(repository.getId()).sha(remote.sha())
                        .branch(repository.getDefaultBranch()).authorName(StrUtil.maxLength(remote.authorName(), 200))
                        .authorEmail(StrUtil.maxLength(remote.authorEmail(), 200))
                        .userId(mappedUser(remote.authorEmail())).message(StrUtil.maxLength(remote.message(), 1000))
                        .committedAt(remote.committedAt()).url(StrUtil.maxLength(remote.webUrl(), 500)).build());
                commits++;
            }
            for (CodeupClient.ChangeRequest remote : codeupClient.listChangeRequests(repository.getCodeupRepositoryId(), FETCH_LIMIT)) {
                DevChangeRequestDO existing = changeRequestMapper.selectOne(new LambdaQueryWrapperX<DevChangeRequestDO>()
                        .eq(DevChangeRequestDO::getRepositoryId, repository.getId()).eq(DevChangeRequestDO::getCrId, remote.crId()));
                // 列表里没有 head sha：取源分支最新一次提交。
                // 已合并/已关闭的源分支往往已删除，不必每 10 分钟白调一次、白记一条错误日志
                String headSha = StrUtil.isNotBlank(remote.headSha()) ? remote.headSha()
                        : (isEnded(remote.state()) ? "" : safeHeadSha(repository.getCodeupRepositoryId(), remote.sourceBranch()));
                DevChangeRequestDO value = DevChangeRequestDO.builder().repositoryId(repository.getId()).crId(remote.crId())
                        .title(StrUtil.maxLength(remote.title(), 500))
                        .sourceBranch(StrUtil.maxLength(remote.sourceBranch(), 200))
                        .targetBranch(StrUtil.maxLength(remote.targetBranch(), 200))
                        .state(StrUtil.maxLength(remote.state(), 32))
                        .authorName(StrUtil.maxLength(remote.authorName(), 200))
                        .authorEmail(StrUtil.maxLength(remote.authorEmail(), 200))
                        .headSha(StrUtil.blankToDefault(headSha, null)).url(StrUtil.maxLength(remote.webUrl(), 500))
                        .createdAt(remote.createdAt()).updatedAt(remote.updatedAt()).mergedAt(remote.mergedAt()).build();
                boolean headChanged = existing != null && StrUtil.isNotBlank(headSha)
                        && !StrUtil.equals(existing.getHeadSha(), headSha);
                if (existing == null) {
                    changeRequestMapper.insert(value);
                    requests++;
                } else {
                    value.setId(existing.getId());
                    changeRequestMapper.updateById(value);
                }
                // 合并请求新建或 head 变了：自动建审查任务（同一 head_sha 只会建一次）
                if (shouldReview(remote, existing == null, headChanged, firstSync)) {
                    aiReviewService.createTask(repository.getId(), value.getId(), headSha, null, childRun);
                }
            }
            repositoryMapper.updateById(DevRepositoryDO.builder().id(repository.getId())
                    .lastCommitSyncedAt(LocalDateTime.now()).build());
            finishLog(syncLog.getId(), "success", commits, null);
            return new SyncResult(1, commits, requests);
        } catch (RuntimeException error) {
            finishLog(syncLog.getId(), "failed", commits, StrUtil.maxLength(error.getMessage(), 990));
            throw error;
        }
    }

    /** 库里这个仓库最新一条提交的时间往前推 7 天；没有提交就返回 null */
    private LocalDateTime latestCommitTime(DevRepositoryDO repository) {
        java.sql.Timestamp latest = jdbcTemplate.query(
                "SELECT MAX(committed_at) FROM channel_dev_commit WHERE tenant_id=? AND repository_id=? AND deleted=0",
                rs -> rs.next() ? rs.getTimestamp(1) : null,
                ChannelTenantContext.tenantId(), repository.getId());
        return latest == null ? null : latest.toLocalDateTime().minusDays(7);
    }

    /**
     * 要不要给这个合并请求建审查任务：总开关打开、只审打开状态、首次同步跳过 7 天没更新的。
     * 已合并/已关闭的历史合并请求不再送审，避免刚匹配上就把历史全部审一遍。
     */
    /**
     * 合并请求是否已结束。官方状态值：UNDER_DEV、UNDER_REVIEW、TO_BE_MERGED、CLOSED、MERGED。
     * 精确匹配已结束——TO_BE_MERGED 是「待合并」，含 merged 但还没结束，不能跳过。
     */
    private static boolean isEnded(String state) {
        String value = StrUtil.blankToDefault(state, "").trim().toUpperCase();
        return "MERGED".equals(value) || "CLOSED".equals(value);
    }

    private String safeHeadSha(Long codeupRepositoryId, String branch) {
        try {
            return codeupClient.branchHeadSha(codeupRepositoryId, branch);
        } catch (RuntimeException error) {
            log.warn("[safeHeadSha][取源分支 {} 最新提交失败：{}]", branch, error.getMessage());
            return "";
        }
    }

    private boolean shouldReview(CodeupClient.ChangeRequest remote, boolean isNew, boolean headChanged, boolean firstSync) {
        if (!Boolean.TRUE.equals(settingService.get().getReviewEnabled())) {
            return false;
        }
        if (isEnded(remote.state())) {
            return false;
        }
        if (firstSync && remote.updatedAt() != null
                && remote.updatedAt().isBefore(LocalDateTime.now().minusDays(7))) {
            return false;
        }
        return isNew || headChanged;
    }

    /** 提交人邮箱 → 系统用户：先查手工映射，再按系统用户邮箱自动匹配 */
    public Long mappedUser(String email) {
        if (StrUtil.isBlank(email)) {
            return null;
        }
        DevMemberMapDO mapped = memberMapMapper.selectOne(new LambdaQueryWrapperX<DevMemberMapDO>()
                .eq(DevMemberMapDO::getAuthorEmail, email.trim()));
        if (mapped != null) {
            return mapped.getUserId();
        }
        try {
            List<Long> users = jdbcTemplate.queryForList("SELECT id FROM system_users WHERE tenant_id=? AND deleted=0"
                    + " AND email=? LIMIT 1", Long.class, ChannelTenantContext.tenantId(), email.trim());
            return users.isEmpty() ? null : users.get(0);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 手工指定映射 */
    @Transactional(rollbackFor = Exception.class)
    public void saveMemberMap(String email, Long userId) {
        businessGuard.requirePermission("channel:dev-setting:update");
        DevMemberMapDO existing = memberMapMapper.selectOne(new LambdaQueryWrapperX<DevMemberMapDO>()
                .eq(DevMemberMapDO::getAuthorEmail, email.trim()));
        if (existing == null) {
            memberMapMapper.insert(DevMemberMapDO.builder().authorEmail(StrUtil.maxLength(email.trim(), 200)).userId(userId).build());
        } else {
            memberMapMapper.updateById(DevMemberMapDO.builder().id(existing.getId()).userId(userId).build());
        }
    }

    public List<DevMemberMapDO> memberMaps() {
        businessGuard.requirePermission("channel:dev-setting:query");
        return memberMapMapper.selectList(new LambdaQueryWrapperX<DevMemberMapDO>().orderByAsc(DevMemberMapDO::getAuthorEmail));
    }

    public List<DevCommitDO> commits(Long repositoryId, int limit) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<DevCommitDO> commits = commitMapper.selectList(new LambdaQueryWrapperX<DevCommitDO>()
                .eq(DevCommitDO::getRepositoryId, repositoryId)
                .orderByDesc(DevCommitDO::getCommittedAt).orderByDesc(DevCommitDO::getId));
        return commits.size() > limit ? new ArrayList<>(commits.subList(0, limit)) : commits;
    }

    public List<DevChangeRequestDO> changeRequests(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<DevChangeRequestDO> list = changeRequestMapper.selectList(new LambdaQueryWrapperX<DevChangeRequestDO>()
                .eq(DevChangeRequestDO::getRepositoryId, repositoryId)
                .orderByDesc(DevChangeRequestDO::getUpdatedAt).orderByDesc(DevChangeRequestDO::getId));
        // 每条带最新审查任务的状态和问题统计（列表徽标用）
        for (DevChangeRequestDO item : list) {
            List<Map<String, Object>> task = jdbcTemplate.queryForList("SELECT id, status,"
                    + " (blocker_count + major_count + minor_count) issue_count, blocker_count"
                    + " FROM channel_ai_review_task WHERE tenant_id=? AND deleted=0 AND repository_id=?"
                    + " AND change_request_id=? ORDER BY id DESC LIMIT 1",
                    ChannelTenantContext.tenantId(), repositoryId, item.getId());
            if (!task.isEmpty()) {
                Map<String, Object> row = task.get(0);
                item.setReviewTaskId(((Number) row.get("id")).longValue());
                item.setReviewStatus(String.valueOf(row.get("status")));
                item.setIssueCount(((Number) row.get("issue_count")).intValue());
                item.setBlockerCount(((Number) row.get("blocker_count")).intValue());
            }
        }
        return list;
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

}
