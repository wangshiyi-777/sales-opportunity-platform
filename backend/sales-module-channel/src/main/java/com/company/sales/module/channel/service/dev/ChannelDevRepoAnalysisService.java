package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoAnalysisDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepoAnalysisMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 仓库 AI 深度分析：不克隆仓库，按需取文件树与关键文件，交模型得出「这个仓库做什么、大概属于哪个项目、哪个客户」。
 *
 * <p>防编造：功能必须给出依据文件，文件树里不存在的路径直接丢掉；客户名必须在送去的原文里出现过。
 */
@Slf4j
@Service
public class ChannelDevRepoAnalysisService {

    public static final String PROMPT_VERSION = "repo-analysis-v1";
    private static final int TREE_LIMIT = 5000;
    private static final int KEY_FILE_LIMIT = 20;
    private static final int KEY_FILE_CHARS = 8000;
    private static final int COMMIT_LIMIT = 50;
    private static final int MAX_INPUT_CHARS = 120000;
    /** 首次自动分析用 8 万字符（省额度），手动分析用满 12 万 */
    private static final int AUTO_INPUT_CHARS = 80000;
    /** 三段各自的预算，避免文件树把额度吃光、关键文件一个都塞不进去 */
    private static final int TREE_BUDGET = 30000;
    private static final int KEY_FILE_BUDGET = 60000;
    private static final int COMMIT_BUDGET = 8000;
    private static final int HISTORY_KEEP = 3;

    /** 依赖与构建产物、二进制不进文件树 */
    private static final Pattern SKIP_PATH = Pattern.compile(
            "(^|/)(node_modules|dist|build|target|out|\\.git|\\.idea|vendor|coverage)(/|$)|\\."
                    + "(png|jpe?g|gif|svg|ico|webp|woff2?|ttf|eot|mp4|zip|jar|war|class|so|dll|exe|pdf)$",
            Pattern.CASE_INSENSITIVE);

    /** 按优先级取的关键文件（正则，匹配完整路径） */
    private static final List<Pattern> KEY_FILE_PATTERNS = List.of(
            Pattern.compile("(^|/)(README|readme)\\.(md|txt)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)docs?/[^/]+\\.(md|txt)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(package\\.json|pom\\.xml|build\\.gradle|go\\.mod|requirements\\.txt|composer\\.json)$"),
            Pattern.compile("(^|/)src/(router|routes|menu|menus)[^/]*\\.(js|ts|vue|json)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(application|bootstrap)[^/]*\\.(yml|yaml|properties)$"),
            Pattern.compile("(^|/)(docker-compose[^/]*\\.(yml|yaml)|\\.env(\\.[a-z]+)?)$"),
            // 后端接口清单（只取类名与映射路径，不取实现）、菜单初始化 SQL、页面标题/多语言
            Pattern.compile("(^|/)src/main/java/.*Controller\\.java$"),
            Pattern.compile("(^|/)[^/]*(menu|init|seed)[^/]*\\.sql$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)(i18n|locales?|lang)/[^/]+\\.(json|ts|js|yml)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)src/(views|pages)/[^/]+/index\\.(vue|tsx|jsx)$", Pattern.CASE_INSENSITIVE),
            // uni-app / 小程序页面（页面路径本身就是功能清单）
            Pattern.compile("(^|/)pages/[^/]+/[^/]+\\.(vue|nvue|json)$", Pattern.CASE_INSENSITIVE),
            // 前端路由 / 菜单配置（路径与标题能直接反映功能）
            Pattern.compile("(^|/)src/router/[^/]+\\.(ts|js)$", Pattern.CASE_INSENSITIVE),
            Pattern.compile("(^|/)src/(api|services)/[^/]+\\.(ts|js)$", Pattern.CASE_INSENSITIVE));

    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private DevRepoAnalysisMapper analysisMapper;
    @Resource private CodeupClient codeupClient;
    @Resource private ChannelAgentLlmClient llmClient;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelDevSettingService settingService;
    @Resource private DevAiRunRecorder aiRunRecorder;
    @Resource @org.springframework.context.annotation.Lazy
    private ChannelDevRepoMatchService matchService;
    @Resource private ChannelDevRepoGroupService groupService;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 报告（与提示词里的 JSON 结构一致） */
    public record Report(String oneLine, String projectType, String businessDomain, List<String> customerHints,
                         List<Feature> features, List<String> techStack, List<String> relatedRepos,
                         String maturity, Double confidence, List<String> uncertain) {
    }

    public record Feature(String module, List<String> items, List<String> evidence) {
    }

    /**
     * 手动点「分析 / 重新分析」：只入队并立即返回，后台队列优先处理。
     * 不在这里同步等模型（最长 2 分钟，前端会超时）。
     */
    public void queueManualAnalysis(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        if (settingService.overBudget()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "今日额度已用完，请明天再试");
        }
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        if ("running".equals(repository.getAnalysisStatus())) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "这个仓库正在分析中，请稍候");
        }
        jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='queued', manual_queued=b'1', updater=?"
                + " WHERE tenant_id=? AND id=?", String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), repositoryId);
        // 入队后立即在后台跑一次，不用等下一轮定时任务（最长 5 分钟）；
        // 仍然走队列本身，所以额度、并发、尝试次数三道闸都还在
        Long tenantId = ChannelTenantContext.tenantId();
        manualPool.submit(() -> {
            com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenantId);
            try {
                analyzePendingInternal(2);
            } catch (RuntimeException error) {
                log.warn("[queueManualAnalysis][立即分析失败：{}]", error.getMessage());
            } finally {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
            }
        });
    }

    /** 手动分析入队后立即跑一次用的线程池（单线程即可，避免手动连点把并发打爆） */
    private final java.util.concurrent.ExecutorService manualPool =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "dev-manual-analysis");
                thread.setDaemon(true);
                return thread;
            });

    /** 批量分析：把所有还没分析/分析失败的仓库一次性入队，并立刻跑起来 */
    public int queueAllManual() {
        businessGuard.requirePermission("channel:project-dev:update");
        Long tenant = ChannelTenantContext.tenantId();
        int queued = jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='queued',"
                        + " manual_queued=b'1', updater=? WHERE tenant_id=? AND deleted=0"
                        + " AND archived=b'0' AND remote_deleted=b'0'"
                        + " AND match_status NOT IN ('ignored','shelved')"
                        + " AND analysis_status IN ('none','failed')",
                String.valueOf(businessGuard.actorOrSystem()), tenant);
        runLogService.op("analysis")
                .content("方式", "批量手动分析")
                .content("入队", queued + " 个仓库")
                .success("批量分析已入队 " + queued + " 个仓库");
        // 立刻在后台跑，不用等定时任务
        manualPool.submit(() -> {
            com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenant);
            try {
                // 分批跑，直到队列空或额度/异常打断
                for (int round = 0; round < 200; round++) {
                    int done = analyzePendingInternal(4);
                    if (done == 0) {
                        break;
                    }
                }
            } catch (RuntimeException error) {
                log.warn("[queueAllManual][批量分析中断：{}]", error.getMessage());
            } finally {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
            }
        });
        return queued;
    }

    /** 批量分析的排队情况 */
    public Map<String, Object> analyzeAllProgress() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("queued", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='queued'", Long.class, tenant));
        result.put("running", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='running'", Long.class, tenant));
        result.put("done", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='done'", Long.class, tenant));
        result.put("none", jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND analysis_status='none'", Long.class, tenant));
        return result;
    }

    /** 分析状态（前端每 3 秒轮询） */
    public Map<String, Object> analysisStatus(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT analysis_status, analysis_attempts"
                + " FROM channel_dev_repository WHERE tenant_id=? AND id=?", ChannelTenantContext.tenantId(), repositoryId);
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("status", rows.isEmpty() ? "none" : rows.get(0).get("analysis_status"));
        result.put("attempts", rows.isEmpty() ? 0 : rows.get(0).get("analysis_attempts"));
        DevRepoAnalysisDO latest = analysisMapper.selectLatest(repositoryId);
        result.put("error", latest == null ? null : latest.getError());
        // 分析进度「已读 x / y 个关键文件」，抽屉轮询时跟着更新
        List<Map<String, Object>> progress = jdbcTemplate.queryForList("SELECT progress_done, progress_total"
                + " FROM channel_dev_run_log WHERE tenant_id=? AND deleted=0 AND repository_id=?"
                + " AND type='analysis' AND status='running' AND progress_total > 0 ORDER BY id DESC LIMIT 1",
                ChannelTenantContext.tenantId(), repositoryId);
        result.put("progress", progress.isEmpty() ? null
                : progress.get(0).get("progress_done") + " / " + progress.get(0).get("progress_total"));
        return result;
    }

    /** 同步执行一次分析（供手动「立即分析」/ 测试用） */
    public DevRepoAnalysisDO analyze(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        return analyzeInternal(repositoryId, true);
    }

    /** 定时任务用：不校验接口权限 */
    public DevRepoAnalysisDO analyzeAsSystem(Long repositoryId) {
        return analyzeInternal(repositoryId, false);
    }

    private DevRepoAnalysisDO analyzeInternal(Long repositoryId, boolean manual) {
        return analyzeInternal(repositoryId, manual, null);
    }

    private DevRepoAnalysisDO analyzeInternal(Long repositoryId, boolean manual, Long childRunId) {
        if (settingService.overBudget()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "今日 AI 额度已用完，顺延到明天再分析");
        }
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        String headSha = safe(() -> codeupClient.headSha(repository.getCodeupRepositoryId(), repository.getDefaultBranch()), "");
        // 同一仓库同一版本只留一条（uk_dev_analysis）：重新分析时更新原来那条，不再插新行
        DevRepoAnalysisDO task = analysisMapper.selectOne(
                new com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX<DevRepoAnalysisDO>()
                        .eq(DevRepoAnalysisDO::getRepositoryId, repositoryId)
                        .eq(DevRepoAnalysisDO::getHeadSha, headSha));
        if (task == null) {
            task = DevRepoAnalysisDO.builder().repositoryId(repositoryId).headSha(headSha)
                    .status("running").modelId(0L).promptVersion(PROMPT_VERSION)
                    .inputTokens(0).outputTokens(0).durationMs(0L).build();
            analysisMapper.insert(task);
        } else {
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status='running', error=NULL,"
                            + " finished_time=NULL, updater=? WHERE tenant_id=? AND id=?",
                    String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), task.getId());
        }
        long start = System.currentTimeMillis();
        // 记下这次的模型调用结果（含用量）：解析失败时也要把 token 算进去
        ChannelAgentLlmClient.LlmResult[] llmHolder = new ChannelAgentLlmClient.LlmResult[1];
        Map<String, Object> partialTrace = new LinkedHashMap<>();
        String failureStep = "拉取文件树";
        try {
            List<String> tree = safe(() -> codeupClient.listTree(repository.getCodeupRepositoryId(),
                    repository.getDefaultBranch(), TREE_LIMIT), List.of());
            failureStep = "读关键文件";
            InputResult input = buildInput(repository, tree, manual, childRunId);
            partialTrace = input.trace();
            failureStep = "调用模型";
            com.company.sales.module.agent.service.ai.guard.AfvAiGuard.setContext(
                    new com.company.sales.module.agent.service.ai.guard.AfvAiGuard.CallContext(
                            "repo_analysis", "repository", repositoryId, repository.getName()));
            ChannelAgentLlmClient.JsonCall<Report> call;
            try {
                call = llmClient.callForJson(systemPrompt(), input.text(), Report.class,
                        ChannelAgentLlmClient.BACKGROUND_TIMEOUT_SECONDS);
            } finally {
                com.company.sales.module.agent.service.ai.guard.AfvAiGuard.clearContext();
            }
            llmHolder[0] = call.llm();
            if (call.value() == null) {
                // 必须抛错：否则队列会把仓库标成 done、运行记录写「分析完成」，也不会重试
                throw new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                        "模型返回的内容不是合法 JSON（已重试 1 次）");
            }
            failureStep = "防编造校验";
            VerifyResult verifyResult = verify(call.value(), tree, input.text());
            Report report = verifyResult.report();
            Map<String, Object> trace = new LinkedHashMap<>(input.trace());
            trace.put("verify", verifyResult.trace());
            trace.put("model", Map.of("modelId", call.llm() == null ? 0 : call.llm().modelId(),
                    "name", modelName(call.llm() == null ? null : call.llm().modelId()),
                    "attempts", call.llm() == null || call.llm().attempts() == null ? 1 : call.llm().attempts(),
                    "inputTokens", call.llm() == null || call.llm().inputTokens() == null ? 0 : call.llm().inputTokens(),
                    "outputTokens", call.llm() == null || call.llm().outputTokens() == null ? 0 : call.llm().outputTokens(),
                    "durationMs", System.currentTimeMillis() - start));
            trace.put("after", Map.of("role", StrUtil.blankToDefault(mapRole(report.projectType()), "")));
            persist(task, report, call.llm(), start, trace, input.text());
            // 只有「待分析 / 待匹配」的仓库才进「待匹配」并自动生成推荐；
            // 已匹配的仓库重新分析只更新报告，不动状态、不动所属项目
            if (List.of("unanalyzed", "pending").contains(repository.getMatchStatus())) {
                repositoryMapper.updateById(DevRepositoryDO.builder().id(repositoryId).matchStatus("pending").build());
                try {
                    // 定时任务没有登录用户：用系统身份入口，否则权限校验会失败（被吞掉后等于没推荐）
                    // 记下「分析 → 推荐」的触发关系
                    matchService.suggestAsSystem(repositoryId, childRunId);
                } catch (RuntimeException error) {
                    log.warn("[analyze][仓库({}) 自动推荐失败：{}]", repositoryId, error.getMessage());
                }
            }
            return analysisMapper.selectById(task.getId());
        } catch (RuntimeException error) {
            // 失败也要把过程写下来，才看得到卡在哪一步
            Map<String, Object> trace = new LinkedHashMap<>(partialTrace);
            trace.put("failedAt", failureStep);
            trace.put("error", StrUtil.maxLength(error.getMessage(), 500));
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET trace_json=? WHERE tenant_id=? AND id=?",
                    JsonUtils.toJsonString(trace), ChannelTenantContext.tenantId(), task.getId());
            finish(task, "failed", llmHolder[0], StrUtil.maxLength(error.getMessage(), 990), start);
            throw error;
        }
    }

    /** 后台队列：按最近活跃优先，分析待分析的仓库（受并发与额度约束由调用方控制） */
    public int analyzePending(int limit) {
        businessGuard.requirePermission("channel:project-dev:update");
        return analyzePendingInternal(limit);
    }

    /** 定时任务用：不校验接口权限 */
    public int analyzePendingAsSystem(int limit) {
        return analyzePendingInternal(limit);
    }

    private int analyzePendingInternal(int limit) {
        // 卡在 running 超过 30 分钟的（服务重启、线程中断）恢复成排队
        jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='queued', updater='0'"
                        + " WHERE tenant_id=? AND deleted=0 AND analysis_status='running'"
                        + " AND update_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE)",
                ChannelTenantContext.tenantId());
        // 只处理「排队中」的仓库；手动点的优先，其次按最近活动倒序
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id, manual_queued, analysis_attempts"
                + " FROM channel_dev_repository WHERE tenant_id=? AND deleted=0 AND analysis_status='queued'"
                + " AND archived=b'0' AND remote_deleted=b'0'"
                + " ORDER BY manual_queued DESC, last_activity_at DESC LIMIT ?", ChannelTenantContext.tenantId(), limit);
        if (rows.isEmpty()) {
            // 没活干就不开记录（每 5 分钟一条会刷屏）
            return 0;
        }
        long startedMs = System.currentTimeMillis();
        Long runId = runLogService.startBatch("analysis");
        int done = 0;
        int failedCount = 0;
        int skippedByAttempts = 0;
        for (Map<String, Object> row : rows) {
            if (settingService.overBudget()) {
                // 额度用完：保持排队，第二天继续，不消耗尝试次数
                log.info("[analyzePending][额度用完，剩余 {} 个排队顺延]", rows.size() - done);
                break;
            }
            Long id = ((Number) row.get("id")).longValue();
            boolean manual = Boolean.TRUE.equals(row.get("manual_queued"));
            int attempts = row.get("analysis_attempts") == null ? 0 : ((Number) row.get("analysis_attempts")).intValue();
            // 自动分析最多 2 次；手动不受限
            if (!manual && attempts >= 2) {
                jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='failed' WHERE tenant_id=? AND id=?",
                        ChannelTenantContext.tenantId(), id);
                skippedByAttempts++;
                continue;
            }
            // 领取要带条件：只有「排队中」才领得到，手动与定时同时跑时不会领到同一个仓库
            int claimed = jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='running',"
                            + " analysis_attempts=analysis_attempts+1, manual_queued=b'0'"
                            + " WHERE tenant_id=? AND id=? AND analysis_status='queued'",
                    ChannelTenantContext.tenantId(), id);
            if (claimed == 0) {
                log.info("[analyzePending][仓库({}) 已被其它任务领走，跳过]", id);
                continue;
            }
            try {
                Long childRun = runLogService.start("analysis", manual ? "manual" : "job", id, null, 0, runId);
                long childStart = System.currentTimeMillis();
                try {
                    DevRepoAnalysisDO analysis = analyzeInternal(id, manual, childRun);
                    jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status='done' WHERE tenant_id=? AND id=?",
                            ChannelTenantContext.tenantId(), id);
                    Map<String, Object> traceForLog = safeTrace(analysis.getTraceJson());
                    String repoName = StrUtil.blankToDefault(repositoryMapper.selectById(id) == null ? null
                            : repositoryMapper.selectById(id).getName(), String.valueOf(id));
                    runLogService.finish(childRun, "success", StrUtil.blankToDefault(analysis.getOneLine(), "分析完成"),
                            null, null, analysis.getAiRunId() == null ? null : List.of(analysis.getAiRunId()),
                            analysis.getInputTokens(), analysis.getOutputTokens(), childStart,
                            List.of(ChannelDevRunLogService.target("repository", id, repoName)),
                            List.of(ChannelDevRunLogService.kv("分支", "默认分支"),
                                    ChannelDevRunLogService.kv("读了文件", traceForLog.getOrDefault("keyFiles", "") == null ? "" : String.valueOf(((java.util.List<?>) traceForLog.get("keyFiles")).size()) + " 个"),
                                    ChannelDevRunLogService.kv("送了多少", (traceForLog.get("input") == null ? "" : String.valueOf(((Map<?, ?>) traceForLog.get("input")).get("chars"))) + " 字"),
                                    ChannelDevRunLogService.kv("模型", traceForLog.get("model") == null ? "" : String.valueOf(((Map<?, ?>) traceForLog.get("model")).get("name")))),
                            List.of(ChannelDevRunLogService.change(repoName, "角色",
                                    "—", StrUtil.blankToDefault(analysis.getProjectType(), "—"))));
                    done++;
                } catch (RuntimeException error) {
                    // 子记录也要收尾，否则永远停在「进行中」且看不到失败原因
                    runLogService.finish(childRun, "failed", "分析失败", null, rootMessage(error), null, 0, 0, childStart);
                    throw error;
                }
            } catch (RuntimeException error) {
                boolean failed = !manual && attempts + 1 >= 2;
                jdbcTemplate.update("UPDATE channel_dev_repository SET analysis_status=? WHERE tenant_id=? AND id=?",
                        failed ? "failed" : "queued", ChannelTenantContext.tenantId(), id);
                failedCount++;
                log.warn("[analyzePending][仓库({}) 分析失败：{}]", id, error.getMessage());
            }
        }
        // 额度用完记「顺延」；只因尝试次数用完而跳过的，说明不是额度问题
        if (done + failedCount == 0 && skippedByAttempts > 0) {
            runLogService.finish(runId, "skipped", "跳过 " + skippedByAttempts + " 个（自动分析已达上限）", startedMs);
        } else if (done + failedCount == 0) {
            runLogService.finish(runId, "deferred", "今日额度已用完，剩余 " + rows.size() + " 个顺延到明天", startedMs);
        } else {
            runLogService.finish(runId, failedCount > 0 ? "partial" : "success",
                    "分析完成 " + done + " 个" + (failedCount > 0 ? "，失败 " + failedCount + " 个" : ""), startedMs);
        }
        return done;
    }

    public DevRepoAnalysisDO latest(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return analysisMapper.selectLatest(repositoryId);
    }

    public List<DevRepoAnalysisDO> history(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return analysisMapper.selectByRepository(repositoryId);
    }

    // ------------------------------------------------------------------

    private String systemPrompt() {
        return "你在读一个代码仓库的文件树和若干关键文件，判断这个仓库是什么项目、大概属于哪个客户。只输出 JSON：\n"
                + "{\"oneLine\":\"一句话说明\",\"projectType\":\"管理后台/小程序/H5/大屏/接口服务/数据采集/硬件对接/组件库/模板脚手架/其他\",\n"
                + " \"businessDomain\":\"业务领域\",\"customerHints\":[\"代码里出现的客户或单位名称\"],\n"
                + " \"features\":[{\"module\":\"模块\",\"items\":[\"功能点\"],\"evidence\":[\"依据文件路径\"]}],\n"
                + " \"techStack\":[\"Vue3\"],\"relatedRepos\":[\"看起来是一套的仓库名\"],\"maturity\":\"模板/开发中/已上线维护/停止维护\",\n"
                + " \"confidence\":0.0,\"uncertain\":[\"不确定的地方\"]}\n"
                + "要求：\n"
                + "1. 每条功能必须给依据文件，路径必须来自我给的文件树，否则不要写这一条。\n"
                + "2. customerHints 必须是原文里出现过的名称，不要推测或编造。\n"
                + "3. 认不出就留空，并在 uncertain 里说明。\n";
    }

    /** 输入组装结果：文本 + 过程记录 */
    record InputResult(String text, Map<String, Object> trace) {
    }

    /** 组装输入：基本信息 + 文件树 + 关键文件 + 最近提交；控制在约 80KB；边做边记过程 */
    private InputResult buildInput(DevRepositoryDO repository, List<String> tree, boolean manual,
                                   Long childRunId) {
        Map<String, Object> trace = new LinkedHashMap<>();
        StringBuilder text = new StringBuilder();
        text.append("仓库名：").append(repository.getName()).append("\n");
        text.append("完整路径：").append(StrUtil.blankToDefault(repository.getPathWithNamespace(), "")).append("\n");
        text.append("描述：").append(StrUtil.blankToDefault(repository.getDescription(), "")).append("\n");
        text.append("默认分支：").append(StrUtil.blankToDefault(repository.getDefaultBranch(), "")).append("\n\n");
        TreeText treeText = compressTree(tree, TREE_BUDGET);
        trace.put("tree", Map.of("total", treeText.total(), "filtered", treeText.filtered(),
                "kept", treeText.kept(), "aggregated", treeText.aggregated(), "chars", treeText.text().length()));
        text.append("文件树（已过滤依赖与二进制，最多 ").append(TREE_LIMIT).append(" 条）：\n");
        text.append(treeText.text()).append("\n");
        List<KeyFile> keyFiles = pickKeyFiles(tree);
        List<Map<String, Object>> keyFileTrace = new ArrayList<>();
        int totalRedacted = 0;
        if (!keyFiles.isEmpty()) {
            text.append("\n关键文件内容：\n");
            int used = 0;
            int read = 0;
            for (KeyFile file : keyFiles) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("path", file.path());
                item.put("reason", file.reason());
                if (used >= KEY_FILE_BUDGET) {
                    // 选出来但因篇幅没读：也要记成 skipped_budget
                    item.put("status", "skipped_budget");
                    keyFileTrace.add(item);
                    continue;
                }
                String content = safe(() -> codeupClient.getFile(repository.getCodeupRepositoryId(), file.path(),
                        repository.getDefaultBranch()), null);
                if (StrUtil.isBlank(content)) {
                    item.put("status", "failed");
                    item.put("error", "Codeup 返回空或 404");
                    keyFileTrace.add(item);
                    continue;
                }
                String condensed = StrUtil.maxLength(condense(file.path(), content), KEY_FILE_CHARS);
                int redacted = redactedCount(condensed);
                totalRedacted += redacted;
                item.put("chars", condensed.length());
                item.put("status", "read");
                item.put("redacted", redacted);
                keyFileTrace.add(item);
                text.append("--- ").append(file.path()).append(" ---\n").append(condensed).append("\n\n");
                used += condensed.length();
                read++;
                if (childRunId != null) {
                    runLogService.progress(childRunId, read, keyFiles.size());
                }
            }
        }
        trace.put("keyFiles", keyFileTrace);
        List<String> commits = safe(() -> codeupClient.recentCommits(repository.getCodeupRepositoryId(),
                repository.getDefaultBranch(), COMMIT_LIMIT), List.of());
        if (!commits.isEmpty()) {
            text.append("\n最近提交说明：\n");
            int used = 0;
            int chars = 0;
            for (String message : commits) {
                if (used >= COMMIT_BUDGET) {
                    break;
                }
                text.append("- ").append(message).append("\n");
                used += message.length() + 3;
                chars += message.length();
            }
            trace.put("commits", Map.of("count", commits.size(), "chars", chars));
        }
        String raw = text.toString();
        int limit = manual ? MAX_INPUT_CHARS : AUTO_INPUT_CHARS;
        boolean cut = raw.length() > limit;
        String finalText = sanitize(StrUtil.maxLength(raw, limit));
        if (cut) {
            // 整体截断：排在后面、实际没送出去的关键文件不能显示成「已读」
            int cutAt = limit;
            for (Map<String, Object> item : keyFileTrace) {
                if ("read".equals(item.get("status"))) {
                    String marker = "--- " + item.get("path") + " ---";
                    if (raw.indexOf(marker) >= cutAt) {
                        item.put("status", "skipped_budget");
                        item.remove("chars");
                        item.remove("redacted");
                    }
                }
            }
        }
        trace.put("input", Map.of("chars", finalText.length(), "cut", cut, "redacted", totalRedacted,
                "limit", limit, "mode", manual ? "manual" : "auto"));
        return new InputResult(finalText, trace);
    }

    /** 模型名：从 ai_model 表取 */
    private String modelName(Long modelId) {
        if (modelId == null || modelId <= 0) {
            return "未配置";
        }
        try {
            List<String> names = jdbcTemplate.queryForList("SELECT name FROM ai_model WHERE id=? AND deleted=0",
                    String.class, modelId);
            return names.isEmpty() || StrUtil.isBlank(names.get(0)) ? "模型 " + modelId : names.get(0);
        } catch (RuntimeException error) {
            // 单测库没有 ai_model 表；拿不到名字不影响主流程
            return "模型 " + modelId;
        }
    }

    /** 解析 trace_json（日志用） */
    @SuppressWarnings("unchecked")
    private Map<String, Object> safeTrace(String traceJson) {
        if (StrUtil.isBlank(traceJson)) {
            return Map.of();
        }
        try {
            return JsonUtils.parseObject(traceJson, Map.class);
        } catch (RuntimeException error) {
            return Map.of();
        }
    }

    /** 打码了几处：直接数正则命中次数，不用长度差估 */
    static int redactedCount(String text) {
        int count = 0;
        for (Pattern pattern : SECRETS) {
            java.util.regex.Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                count++;
            }
        }
        return count;
    }

    /** 分析报告的项目类型 → 仓库角色 */
    static String mapRole(String projectType) {
        String value = StrUtil.blankToDefault(projectType, "");
        if (value.contains("小程序")) {
            return "小程序";
        }
        if (value.contains("管理后台")) {
            return "管理后台";
        }
        if (value.contains("接口") || value.contains("服务")) {
            return "接口服务";
        }
        if (value.contains("组件")) {
            return "组件库";
        }
        if (value.contains("脚手架") || value.contains("模板")) {
            return "脚手架";
        }
        if (value.contains("后端")) {
            return "后端";
        }
        if (value.contains("H5") || value.contains("h5") || value.contains("移动") || value.contains("前端")
                || value.contains("大屏")) {
            return "前端";
        }
        return null;
    }

    /** 文件树超预算就按目录聚合，保证关键文件还有额度 */
    /** 文件树压缩结果：文本 + 实际统计（过滤了多少、保留多少、有没有按目录汇总） */
    record TreeText(String text, int total, int filtered, int kept, boolean aggregated) {
    }

    static TreeText compressTree(List<String> tree, int budget) {
        List<String> paths = new ArrayList<>();
        int filtered = 0;
        for (String path : tree) {
            if (SKIP_PATH.matcher(path).find()) {
                filtered++;
            } else {
                paths.add(path);
            }
        }
        String joined = String.join("\n", paths);
        if (joined.length() <= budget) {
            return new TreeText(joined, tree.size(), filtered, paths.size(), false);
        }
        Map<String, Integer> dirs = new LinkedHashMap<>();
        for (String path : paths) {
            String[] parts = path.split("/");
            String dir = parts.length == 1 ? "(根目录)"
                    : parts[0] + (parts.length > 2 ? "/" + parts[1] : "") + "/";
            dirs.merge(dir, 1, Integer::sum);
        }
        StringBuilder compressed = new StringBuilder();
        dirs.forEach((dir, count) -> compressed.append(dir).append("  (").append(count).append(" 个文件)\n"));
        return new TreeText(StrUtil.maxLength(compressed.toString(), budget), tree.size(), filtered,
                paths.size(), true);
    }

    /** Controller 只留类名与映射路径，不把实现送出去 */
    static String condense(String path, String content) {
        if (!path.endsWith("Controller.java")) {
            return content;
        }
        StringBuilder condensed = new StringBuilder();
        for (String line : content.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("@RequestMapping") || trimmed.startsWith("@GetMapping")
                    || trimmed.startsWith("@PostMapping") || trimmed.startsWith("@PutMapping")
                    || trimmed.startsWith("@DeleteMapping") || trimmed.startsWith("public class")
                    || trimmed.startsWith("class ") || trimmed.startsWith("public interface")) {
                condensed.append(trimmed).append("\n");
            }
        }
        return condensed.toString();
    }

    /** 关键文件 + 为什么读它 */
    record KeyFile(String path, String reason) {
    }

    /** 文件模式 → 中文说明（分析过程里要写「为什么读它」） */
    private static String reasonOf(String path) {
        String lower = path.toLowerCase();
        if (lower.contains("readme")) return "项目说明";
        if (lower.startsWith("docs/") || lower.contains("/docs/")) return "文档";
        if (lower.endsWith("package.json") || lower.endsWith("pom.xml") || lower.endsWith("build.gradle")) return "依赖与技术栈";
        if (lower.contains("router") || lower.contains("route")) return "路由";
        if (lower.contains("menu")) return "菜单初始化";
        if (lower.contains("application") && lower.endsWith(".yml")) return "配置";
        if (lower.contains("docker") || lower.contains(".env")) return "部署配置";
        if (lower.contains("controller")) return "接口清单";
        if (lower.contains("init") && lower.endsWith(".sql")) return "菜单初始化";
        if (lower.contains("i18n") || lower.contains("locale")) return "页面文字";
        if (lower.contains("pages.json") || lower.contains("pages/")) return "小程序页面";
        if (lower.endsWith("index.vue") || lower.endsWith("index.tsx")) return "页面";
        if (lower.contains("/api/") || lower.endsWith("api.ts")) return "接口清单";
        return "关键文件";
    }

    private List<KeyFile> pickKeyFiles(List<String> tree) {
        List<KeyFile> picked = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Pattern pattern : KEY_FILE_PATTERNS) {
            for (String path : tree) {
                if (SKIP_PATH.matcher(path).find()) {
                    continue;
                }
                if (pattern.matcher(path).find() && seen.add(path)) {
                    picked.add(new KeyFile(path, reasonOf(path)));
                }
                if (picked.size() >= KEY_FILE_LIMIT) {
                    return picked;
                }
            }
        }
        return picked;
    }

    /** 脱敏：密钥、令牌、密码、AccessKey、私钥块、连接串里的密码 */
    private static final Pattern[] SECRETS = {
            // JSON 写法："password": "xxx"
            Pattern.compile("(?i)\"(api[_-]?key|secret|token|password|passwd|pwd|access[_-]?key|private[_-]?key)\"\\s*:\\s*\"([^\"]{4,})\""),
            Pattern.compile("(?i)(api[_-]?key|secret|token|password|passwd|pwd|access[_-]?key|private[_-]?key)\\s*[:=]\\s*[\"']?([A-Za-z0-9_\\-/+.]{6,})"),
            Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"),
            Pattern.compile("(?i)((?:jdbc|mysql|redis|mongodb)[^\\s\"']*://[^\\s\"']*:)([^\\s\"'@]+)(@)")};

    static String sanitize(String text) {
        String result = text;
        for (Pattern pattern : SECRETS) {
            result = pattern.matcher(result).replaceAll(match -> {
                if (match.groupCount() >= 3 && "@".equals(match.group(3))) {
                    return match.group(1) + "***" + match.group(3);
                }
                if (match.groupCount() >= 2) {
                    // JSON 写法保留引号结构，值打码
                    return match.group(0).contains(":\"") || match.group(0).contains(": \"")
                            ? "\"" + match.group(1) + "\": \"***\"" : match.group(1) + "=***";
                }
                return "***";
            });
        }
        return result;
    }

    /** 校验结果：报告 + 过程（删掉了什么、为什么） */
    record VerifyResult(Report report, Map<String, Object> trace) {
    }

    /** 防编造：功能依据必须能在文件树里找到（AI 常给目录，按前缀算命中）；客户名必须在原文里出现过 */
    private VerifyResult verify(Report report, List<String> tree, String input) {
        List<Map<String, Object>> droppedFeatures = new ArrayList<>();
        List<Map<String, Object>> droppedCustomers = new ArrayList<>();
        List<Feature> features = new ArrayList<>();
        for (Feature feature : report.features() == null ? List.<Feature>of() : report.features()) {
            List<String> evidence = new ArrayList<>();
            for (String path : feature.evidence() == null ? List.<String>of() : feature.evidence()) {
                if (hitTree(tree, path)) {
                    evidence.add(path);
                }
            }
            if (!evidence.isEmpty()) {
                features.add(new Feature(feature.module(), feature.items(), evidence));
            } else {
                droppedFeatures.add(Map.of("module", StrUtil.blankToDefault(feature.module(), "未命名"),
                        "reason", "依据文件不在文件树里"));
            }
        }
        List<String> hints = new ArrayList<>();
        List<Map<String, Object>> customerSources = new ArrayList<>();
        for (String hint : report.customerHints() == null ? List.<String>of() : report.customerHints()) {
            if (StrUtil.isNotBlank(hint) && input.contains(hint.trim())) {
                hints.add(hint.trim());
                customerSources.add(Map.of("name", hint.trim(), "file", findSource(input, hint.trim())));
            } else if (StrUtil.isNotBlank(hint)) {
                droppedCustomers.add(Map.of("name", hint.trim(), "reason", "在送去的内容里没出现过"));
            }
        }
        Map<String, Object> trace = new LinkedHashMap<>();
        trace.put("keptFeatures", features.size());
        trace.put("droppedFeatures", droppedFeatures);
        trace.put("droppedCustomers", droppedCustomers);
        trace.put("customerSources", customerSources);
        Report verified = new Report(report.oneLine(), report.projectType(), report.businessDomain(), hints, features,
                report.techStack(), report.relatedRepos(), report.maturity(), report.confidence(), report.uncertain());
        return new VerifyResult(verified, trace);
    }

    /** 客户名出现在哪个文件：在输入里往前找最近的「--- 文件 ---」标题 */
    private static String findSource(String input, String name) {
        int idx = input.indexOf(name);
        if (idx < 0) {
            return "—";
        }
        String before = input.substring(0, idx);
        int mark = before.lastIndexOf("--- ");
        if (mark < 0) {
            return "文件树";
        }
        int end = before.indexOf(" ---", mark);
        return end > mark ? before.substring(mark + 4, end).trim() : "文件树";
    }

    /** 依据命中文件树：完全相等，或 AI 给的是目录（前缀），或给了文件名（后缀） */
    static boolean hitTree(List<String> tree, String path) {
        if (StrUtil.isBlank(path)) {
            return false;
        }
        String value = path.trim();
        String prefix = value.endsWith("/") ? value : value + "/";
        for (String item : tree) {
            if (item.equals(value) || item.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private void persist(DevRepoAnalysisDO task, Report report, ChannelAgentLlmClient.LlmResult llm, long start,
                         Map<String, Object> trace, String inputContent) {
        Long modelId = llm == null || llm.modelId() == null ? 0L : llm.modelId();
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("status", "completed");
        values.put("report", JsonUtils.toJsonString(report));
        values.put("one_line", StrUtil.maxLength(report.oneLine(), 500));
        values.put("project_type", StrUtil.maxLength(report.projectType(), 64));
        values.put("business_domain", StrUtil.maxLength(report.businessDomain(), 200));
        values.put("customer_hints", JsonUtils.toJsonString(report.customerHints()));
        values.put("tech_stack", JsonUtils.toJsonString(report.techStack()));
        values.put("model_id", modelId);
        values.put("duration_ms", System.currentTimeMillis() - start);
        values.put("input_tokens", llm == null || llm.inputTokens() == null ? 0 : llm.inputTokens());
        values.put("output_tokens", llm == null || llm.outputTokens() == null ? 0 : llm.outputTokens());
        Long aiRunId = aiRunRecorder.record("repo_analysis", null, modelId, PROMPT_VERSION,
                Map.of("repositoryId", task.getRepositoryId(), "headSha", StrUtil.blankToDefault(task.getHeadSha(), "")),
                JsonUtils.toJsonString(report), "succeeded", null,
                llm == null ? 0 : (llm.inputTokens() == null ? 0 : llm.inputTokens()),
                llm == null ? 0 : (llm.outputTokens() == null ? 0 : llm.outputTokens()),
                System.currentTimeMillis() - start, inputContent);
        jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status=?, report=?, one_line=?, project_type=?,"
                        + " business_domain=?, customer_hints=?, tech_stack=?, model_id=?, duration_ms=?, finished_time=NOW(),"
                        + " input_tokens=?, output_tokens=?, ai_run_id=?, trace_json=?, error=NULL, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                values.get("status"), values.get("report"), values.get("one_line"), values.get("project_type"),
                values.get("business_domain"), values.get("customer_hints"), values.get("tech_stack"),
                values.get("model_id"), values.get("duration_ms"), values.get("input_tokens"), values.get("output_tokens"),
                aiRunId, JsonUtils.toJsonString(trace), String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), task.getId());
        // 把「项目类型」落成仓库的角色（前端/后端/小程序/管理后台/接口服务/组件库/脚手架），供列表与分组用
        jdbcTemplate.update("UPDATE channel_dev_repository SET role=? WHERE tenant_id=? AND id=?",
                mapRole(report.projectType()), ChannelTenantContext.tenantId(), task.getRepositoryId());
        trimHistory(task.getRepositoryId());
    }

    private void finish(DevRepoAnalysisDO task, String status, ChannelAgentLlmClient.LlmResult llm, String error, long start) {
        Long modelId = llm == null || llm.modelId() == null ? 0L : llm.modelId();
        int inputTokens = llm == null || llm.inputTokens() == null ? 0 : llm.inputTokens();
        int outputTokens = llm == null || llm.outputTokens() == null ? 0 : llm.outputTokens();
        // 失败也要留 AI 调用记录（方案 2A.3）：方便判断是模型的问题还是解析的问题。
        // 解析失败那次是已经花了 token 的，必须把用量记下来
        if (!"completed".equals(status)) {
            aiRunRecorder.record("repo_analysis", null, modelId, PROMPT_VERSION,
                    Map.of("repositoryId", task.getRepositoryId(), "headSha", StrUtil.blankToDefault(task.getHeadSha(), "")),
                    null, "failed", error, inputTokens, outputTokens, System.currentTimeMillis() - start);
        }
        jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status=?, model_id=?, duration_ms=?, finished_time=NOW(),"
                        + " error=?, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                status, modelId, System.currentTimeMillis() - start, StrUtil.maxLength(error, 990),
                String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), task.getId());
    }

    /** 每个仓库保留最近 3 份历史；旧记录清掉发给模型的完整输入（只留最新一次） */
    private void trimHistory(Long repositoryId) {
        List<DevRepoAnalysisDO> history = analysisMapper.selectByRepository(repositoryId);
        for (int index = HISTORY_KEEP; index < history.size(); index++) {
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET deleted=b'1' WHERE tenant_id=? AND id=?",
                    ChannelTenantContext.tenantId(), history.get(index).getId());
        }
        for (int index = 1; index < history.size(); index++) {
            jdbcTemplate.update("UPDATE channel_ai_run SET input_content=NULL WHERE tenant_id=? AND id=?",
                    ChannelTenantContext.tenantId(), history.get(index).getAiRunId());
        }
    }

    /** 根因信息（失败原因写中文说明 + 根因） */
    private static String rootMessage(RuntimeException error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return StrUtil.maxLength(error.getMessage() + "（根因：" + root.getMessage() + "）", 990);
    }

    private static <T> T safe(java.util.function.Supplier<T> supplier, T fallback) {
        try {
            return supplier.get();
        } catch (RuntimeException error) {
            return fallback;
        }
    }

}
