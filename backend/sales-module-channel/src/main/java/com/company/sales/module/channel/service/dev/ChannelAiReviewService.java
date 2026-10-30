package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewIssueDO;
import com.company.sales.module.channel.dal.dataobject.dev.AiReviewTaskDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevChangeRequestDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.mysql.dev.AiReviewIssueMapper;
import com.company.sales.module.channel.dal.mysql.dev.AiReviewTaskMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevChangeRequestMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE;

/**
 * AI Review：合并请求创建或 head_sha 变化时审一次，结论只在平台里看（不回写 Codeup）。
 *
 * <p>差异先过滤生成文件、脱敏、限大小；模型结论里文件不在差异里的直接丢掉，行号不在改动范围的降级。
 */
@Slf4j
@Service
public class ChannelAiReviewService {

    public static final String PROMPT_VERSION = "code-review-v1";
    private static final int MAX_DIFF_LINES = 2000;
    private static final int MAX_BATCHES = 5;
    private static final long TIMEOUT_SECONDS = ChannelAgentLlmClient.BACKGROUND_TIMEOUT_SECONDS;
    private static final int MAX_ATTEMPTS = 3;
    /** 同一份文件最多送给模型多少字符 */
    private static final int FILE_PATCH_CHARS = 20000;

    /** 生成文件、锁文件、二进制不送 */
    private static final Pattern SKIP_PATH = Pattern.compile(
            "(^|/)(node_modules|dist|build|target|out|vendor|coverage)(/|$)"
                    + "|(package-lock\\.json|yarn\\.lock|pnpm-lock\\.yaml|go\\.sum|poetry\\.lock)$"
                    + "|(^|/)(min|bundle)\\.(js|css)$|\\.min\\.(js|css)$"
                    + "|\\.[a-z0-9]+\\.map$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern HUNK = Pattern.compile("^@@ -\\d+(?:,\\d+)? \\+(\\d+)(?:,(\\d+))? @@");

    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private DevChangeRequestMapper changeRequestMapper;
    @Resource private AiReviewTaskMapper aiReviewTaskMapper;
    @Resource private AiReviewIssueMapper aiReviewIssueMapper;
    @Resource private CodeupClient codeupClient;
    @Resource private ChannelAgentLlmClient llmClient;
    @Resource private ChannelDevSettingService settingService;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private DevAiRunRecorder aiRunRecorder;
    @Resource private ChannelDevRunLogService runLogService;
    /** 由提交同步触发的送审：记录触发来源（线程内传递） */
    private final ThreadLocal<Long> lastTriggerRunId = new ThreadLocal<>();
    @Resource private JdbcTemplate jdbcTemplate;

    public record Issue(String file, Integer lineStart, Integer lineEnd, String severity, String category,
                        String title, String detail, String suggestion) {
    }

    public record Report(String summary, List<Issue> issues) {
    }

    /** 合并请求创建或有新提交时建任务；同一 head_sha 只审一次（唯一约束保证） */
    @Transactional(rollbackFor = Exception.class)
    public Long createTask(Long repositoryId, Long changeRequestId, String headSha, String baseSha) {
        return createTask(repositoryId, changeRequestId, headSha, baseSha, null);
    }

    /** 由提交同步触发的送审：带上触发记录编号 */
    public Long createTask(Long repositoryId, Long changeRequestId, String headSha, String baseSha,
                           Long triggerRunId) {
        if (triggerRunId != null) {
            lastTriggerRunId.set(triggerRunId);
        }
        try {
            return createTaskInternal(repositoryId, changeRequestId, headSha, baseSha);
        } finally {
            lastTriggerRunId.remove();
        }
    }

    private Long createTaskInternal(Long repositoryId, Long changeRequestId, String headSha, String baseSha) {
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        if (!List.of("matched", "internal").contains(repository.getMatchStatus())) {
            return null;
        }
        Long crId = changeRequestId == null ? 0L : changeRequestId;
        AiReviewTaskDO existing = aiReviewTaskMapper.selectOne(repositoryId, crId, StrUtil.blankToDefault(headSha, ""));
        if (existing != null) {
            return existing.getId();
        }
        AiReviewTaskDO task = AiReviewTaskDO.builder().repositoryId(repositoryId).changeRequestId(crId)
                .headSha(StrUtil.blankToDefault(headSha, "")).baseSha(baseSha).status("pending").attempts(0)
                .blockerCount(0).majorCount(0).minorCount(0).modelId(0L).promptVersion(PROMPT_VERSION)
                .inputTokens(0).outputTokens(0).durationMs(0L).diffFiles(0).diffLines(0).redacted(0).build();
        aiReviewTaskMapper.insert(task);
        return task.getId();
    }

    /**
     * 跑一个任务。
     *
     * <p>刻意不加事务：调模型最长 120 秒，包在事务里会长时间占着数据库连接；
     * 状态用条件 UPDATE 先抢占，中间各步各自提交。
     */
    public AiReviewTaskDO review(Long taskId) {
        businessGuard.requirePermission("channel:project-dev:update");
        // 手动点「AI 审查」也要写运行记录（原来只有定时队列写）
        AiReviewTaskDO task = aiReviewTaskMapper.selectById(taskId);
        long startedMs = System.currentTimeMillis();
        Long runId = runLogService.start("review", "manual", task == null ? null : task.getRepositoryId(),
                task == null ? null : task.getChangeRequestId(), 0);
        try {
            AiReviewTaskDO result = reviewInternal(taskId);
            runLogService.finish(runId, runStatusOf(result),
                    StrUtil.blankToDefault(result.getError(), "completed".equals(result.getStatus())
                            ? "审查完成" : "skipped".equals(result.getStatus()) ? "已跳过" : "审查失败"),
                    null, result.getError(), result.getAiRunId() == null ? null : List.of(result.getAiRunId()),
                    result.getInputTokens(), result.getOutputTokens(), startedMs);
            return result;
        } catch (RuntimeException error) {
            runLogService.finish(runId, "failed", "审查失败", null, StrUtil.maxLength(error.getMessage(), 990),
                    null, 0, 0, startedMs);
            throw error;
        }
    }

    /** 定时任务用：不校验接口权限（队列里没有登录用户） */
    public AiReviewTaskDO reviewAsSystem(Long taskId) {
        return reviewInternal(taskId);
    }

    private AiReviewTaskDO reviewInternal(Long taskId) {
        AiReviewTaskDO task = aiReviewTaskMapper.selectById(taskId);
        if (task == null) {
            throw exception(INVALID_REFERENCE);
        }
        if (!List.of("pending", "failed", "running").contains(task.getStatus())) {
            return task;
        }
        // 合并请求已经有更新的提交：这次不用审了（不花额度）
        if (task.getChangeRequestId() != null && task.getChangeRequestId() != 0) {
            DevChangeRequestDO changeRequest = changeRequestMapper.selectById(task.getChangeRequestId());
            if (changeRequest != null && StrUtil.isNotBlank(changeRequest.getHeadSha())
                    && !StrUtil.equals(changeRequest.getHeadSha(), task.getHeadSha())) {
                markSkipped(task, "合并请求已有更新的提交，这次不用审");
                return aiReviewTaskMapper.selectById(taskId);
            }
        }
        if (settingService.overBudget()) {
            defer(task, "今日额度已用完，顺延到明天再审");
            return aiReviewTaskMapper.selectById(taskId);
        }
        DevRepositoryDO repository = repositoryMapper.selectById(task.getRepositoryId());
        long start = System.currentTimeMillis();
        ChannelAgentLlmClient.LlmResult[] llmHolder = new ChannelAgentLlmClient.LlmResult[1];
        String[] inputHolder = new String[1];
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status='running', attempts=attempts+1, error=NULL, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), taskId);
        try {
            List<CodeupClient.DiffFile> diff = loadDiff(task, repository);
            int lines = diff.stream().mapToInt(file -> countChangedLines(file.patch())).sum();
            if (diff.isEmpty()) {
                markSkipped(task, "没有可审的改动（差异为空或全是生成文件）");
                return aiReviewTaskMapper.selectById(taskId);
            }
            if (lines > MAX_DIFF_LINES) {
                markSkipped(task, "改动过大（" + lines + " 行 > " + MAX_DIFF_LINES + "），请拆分合并请求");
                return aiReviewTaskMapper.selectById(taskId);
            }
            int[] redacted = new int[1];
            String prompt = buildPrompt(diff, redacted);
            inputHolder[0] = prompt;
            com.company.sales.module.agent.service.ai.guard.AfvAiGuard.setContext(
                    new com.company.sales.module.agent.service.ai.guard.AfvAiGuard.CallContext(
                            "ai_review", "repository", task.getRepositoryId(), repository.getName()));
            ChannelAgentLlmClient.JsonCall<Report> call;
            try {
                call = llmClient.callForJson(systemPrompt(repository), prompt, Report.class, TIMEOUT_SECONDS);
            } finally {
                com.company.sales.module.agent.service.ai.guard.AfvAiGuard.clearContext();
            }
            llmHolder[0] = call.llm();
            if (call.value() == null) {
                fail(task, "模型未返回可解析的报告", call.llm(), start, prompt);
                return aiReviewTaskMapper.selectById(taskId);
            }
            persist(task, call.value(), diff, lines, redacted[0], call.llm(), start, inputHolder[0]);
            return aiReviewTaskMapper.selectById(taskId);
        } catch (RuntimeException error) {
            fail(task, StrUtil.maxLength(error.getMessage(), 990), llmHolder[0], start, inputHolder[0]);
            throw error;
        }
    }

    /** 后台队列：跑待审任务 */
    public int reviewPending(int limit) {
        businessGuard.requirePermission("channel:project-dev:update");
        return reviewPendingInternal(limit);
    }

    /** 定时任务用：不校验接口权限 */
    public int reviewPendingAsSystem(int limit) {
        return reviewPendingInternal(limit);
    }

    private int reviewPendingInternal(int limit) {
        // 卡在 running 超过 30 分钟的任务（服务重启、线程中断）恢复成待审
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status='pending' WHERE tenant_id=? AND deleted=0"
                        + " AND status='running' AND update_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE)",
                ChannelTenantContext.tenantId());
        List<AiReviewTaskDO> tasks = aiReviewTaskMapper.selectPending(limit);
        if (tasks.isEmpty()) {
            // 没活干就不开记录（每 5 分钟一条会刷屏）
            return 0;
        }
        long startedMs = System.currentTimeMillis();
        Long runId = runLogService.startBatch("review");
        int done = 0;
        int failedCount = 0;
        for (AiReviewTaskDO task : tasks) {
            if (settingService.overBudget()) {
                break;
            }
            Long childRun = runLogService.start("review", "job", task.getRepositoryId(),
                    task.getChangeRequestId(), 0, runId);
            if (lastTriggerRunId.get() != null) {
                runLogService.linkTrigger(childRun, lastTriggerRunId.get());
            }
            long childStart = System.currentTimeMillis();
            try {
                AiReviewTaskDO result = reviewInternal(task.getId());
                int issues = (result.getBlockerCount() == null ? 0 : result.getBlockerCount())
                        + (result.getMajorCount() == null ? 0 : result.getMajorCount())
                        + (result.getMinorCount() == null ? 0 : result.getMinorCount());
                runLogService.finish(childRun, runStatusOf(result),
                        StrUtil.blankToDefault(result.getError(), "completed".equals(result.getStatus())
                                ? "审查完成" : "skipped".equals(result.getStatus()) ? "已跳过" : "审查失败"),
                        null, result.getError(),
                        result.getAiRunId() == null ? null : List.of(result.getAiRunId()),
                        result.getInputTokens(), result.getOutputTokens(), childStart,
                        List.of(ChannelDevRunLogService.target("repository", task.getRepositoryId(), null),
                                ChannelDevRunLogService.target("change_request", task.getChangeRequestId(), null)),
                        List.of(ChannelDevRunLogService.kv("被审版本", StrUtil.blankToDefault(result.getHeadSha(), "")),
                                ChannelDevRunLogService.kv("差异", (result.getDiffFiles() == null ? 0 : result.getDiffFiles())
                                        + " 个文件 / " + (result.getDiffLines() == null ? 0 : result.getDiffLines()) + " 行"),
                                ChannelDevRunLogService.kv("打码", (result.getRedacted() == null ? 0 : result.getRedacted()) + " 处")),
                        List.of(ChannelDevRunLogService.change("合并请求", "审查状态", "未审",
                                "completed".equals(result.getStatus()) ? "已审（" + issues + " 个问题）"
                                        : "skipped".equals(result.getStatus()) ? "已跳过" : "审查失败")));
                done++;
            } catch (RuntimeException error) {
                failedCount++;
                runLogService.finish(childRun, "failed", "审查失败", null, StrUtil.maxLength(error.getMessage(), 990),
                        null, 0, 0, childStart);
                log.warn("[reviewPending][任务({}) 失败：{}]", task.getId(), error.getMessage());
            }
        }
        if (done + failedCount == 0) {
            runLogService.finish(runId, "deferred", "今日额度已用完，待审 " + tasks.size() + " 个顺延", startedMs);
        } else {
            runLogService.finish(runId, failedCount > 0 ? "partial" : "success",
                    "审查完成 " + done + " 个" + (failedCount > 0 ? "，失败 " + failedCount + " 个" : ""), startedMs);
        }
        return done;
    }

    public List<AiReviewTaskDO> tasksByChangeRequest(Long repositoryId, Long changeRequestId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return aiReviewTaskMapper.selectByChangeRequest(repositoryId, changeRequestId);
    }

    public List<AiReviewIssueDO> issues(Long taskId) {
        businessGuard.requirePermission("channel:project-dev:query");
        return aiReviewIssueMapper.selectByTask(taskId);
    }

    /** 采纳 / 驳回（要填原因）/ 标记已修复 */
    @Transactional(rollbackFor = Exception.class)
    public void handleIssue(Long issueId, String status, String feedback) {
        AiReviewIssueDO before = aiReviewIssueMapper.selectById(issueId);
        businessGuard.requirePermission("channel:ai-review:feedback");
        AiReviewIssueDO issue = aiReviewIssueMapper.selectById(issueId);
        if (issue == null) {
            throw exception(INVALID_REFERENCE);
        }
        if (!List.of("adopted", "dismissed", "fixed", "maybe_fixed", "open").contains(status)) {
            throw exception(INVALID_STATE);
        }
        if ("dismissed".equals(status) && StrUtil.isBlank(feedback)) {
            throw exception(INVALID_STATE);
        }
        jdbcTemplate.update("UPDATE channel_ai_review_issue SET status=?, feedback=?, handled_by=?, handled_time=?, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                status, StrUtil.maxLength(feedback, 1000), businessGuard.actor(), LocalDateTime.now(),
                String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), issueId);
        // 研发日志：谁处理了哪个审查问题
        ChannelDevRunLogService.DevLog log = runLogService.op("handle_issue")
                .target("repository", issue.getRepositoryId(), null)
                .target("issue", issueId, issue.getTitle())
                .content("文件", StrUtil.blankToDefault(issue.getFilePath(), "")
                        + (issue.getLineStart() == null ? "" : ":" + issue.getLineStart()))
                .change(StrUtil.blankToDefault(issue.getTitle(), "问题"), "状态",
                        issueStatusLabel(before == null ? null : before.getStatus()), issueStatusLabel(status));
        if (StrUtil.isNotBlank(feedback)) {
            log.content("原因", feedback);
        }
        log.success("处理审查问题：" + issueStatusLabel(status));
    }

    private static String issueStatusLabel(String status) {
        return switch (StrUtil.blankToDefault(status, "")) {
            case "open" -> "待处理";
            case "adopted" -> "已采纳";
            case "dismissed" -> "已驳回";
            case "fixed" -> "已修复";
            case "maybe_fixed" -> "可能已修复";
            default -> status;
        };
    }

    // ------------------------------------------------------------------

    /** 取差异：合并请求用「目标分支 → 源分支」；直接推送才用 sha */
    private List<CodeupClient.DiffFile> loadDiff(AiReviewTaskDO task, DevRepositoryDO repository) {
        String from = task.getBaseSha();
        String to = task.getHeadSha();
        DevChangeRequestDO changeRequest = task.getChangeRequestId() == null || task.getChangeRequestId() == 0
                ? null : changeRequestMapper.selectById(task.getChangeRequestId());
        if (changeRequest != null && StrUtil.isNotBlank(changeRequest.getSourceBranch())) {
            // 官方文档：比较差异用分支名，sha 可能取不到
            from = StrUtil.blankToDefault(changeRequest.getTargetBranch(), from);
            to = changeRequest.getSourceBranch();
        }
        if (StrUtil.isBlank(to)) {
            return List.of();
        }
        if (StrUtil.isBlank(from)) {
            // 没给基线：退到默认分支当前 HEAD
            from = StrUtil.blankToDefault(codeupClient.headSha(repository.getCodeupRepositoryId(),
                    repository.getDefaultBranch()), "");
            if (StrUtil.isBlank(from) || from.equals(to)) {
                return List.of();
            }
        }
        List<CodeupClient.DiffFile> files = new ArrayList<>();
        for (CodeupClient.DiffFile file : codeupClient.compare(repository.getCodeupRepositoryId(), from, to)) {
            if (!SKIP_PATH.matcher(file.path()).find()) {
                files.add(file);
            }
        }
        return files;
    }

    private String systemPrompt(DevRepositoryDO repository) {
        String rules = projectReviewRules(repository);
        return "你在审代码差异，只输出 JSON：{\"summary\":\"总体结论\",\"issues\":[{\"file\":\"路径\","
                + "\"lineStart\":起始行,\"lineEnd\":结束行,\"severity\":\"blocker/major/minor/info\","
                + "\"category\":\"security/permission/tenant/amount/state_machine/concurrency/consistency/test/performance/quality\","
                + "\"title\":\"一句话问题\",\"detail\":\"说明\",\"suggestion\":\"怎么改\"}]}\n"
                + "要求：\n"
                + "1. file 必须是我给的差异里的文件；行号必须落在改动范围内。\n"
                + "2. 只报真问题，不要复述代码；没把握的写 info。\n"
                + "3. 审查要点：" + (StrUtil.isBlank(rules) ? defaultRules() : rules) + "\n";
    }

    private String projectReviewRules(DevRepositoryDO repository) {
        if (repository.getProjectId() == null) {
            return null;
        }
        List<String> rules = jdbcTemplate.queryForList("SELECT review_rules FROM channel_project WHERE tenant_id=? AND id=?"
                + " AND deleted=0", String.class, ChannelTenantContext.tenantId(), repository.getProjectId());
        return rules.isEmpty() ? null : rules.get(0);
    }

    private String defaultRules() {
        String rules = settingService.get().getDefaultReviewRules();
        if (StrUtil.isNotBlank(rules)) {
            return rules;
        }
        return "金额一律 BigDecimal、单位为元、两位小数；所有查询必须带租户；状态变更走动作接口；"
                + "权限与数据可见范围不能绕过；并发要有版本号；异常要有明确错误码。";
    }

    private String buildPrompt(List<CodeupClient.DiffFile> diff, int[] redacted) {
        StringBuilder text = new StringBuilder("差异（最多 ").append(MAX_BATCHES).append(" 个文件）：\n");
        int files = 0;
        for (CodeupClient.DiffFile file : diff) {
            if (files >= MAX_BATCHES) {
                break;
            }
            String patch = StrUtil.maxLength(file.patch(), FILE_PATCH_CHARS);
            String sanitized = ChannelDevRepoAnalysisService.sanitize(patch);
            if (!sanitized.equals(patch)) {
                redacted[0]++;
            }
            text.append("--- ").append(file.path()).append(" ---\n").append(sanitized).append("\n\n");
            files++;
        }
        return text.toString();
    }

    private void persist(AiReviewTaskDO task, Report report, List<CodeupClient.DiffFile> diff, int lines,
                         int redacted, ChannelAgentLlmClient.LlmResult llm, long start, String inputContent) {
        Long modelId = llm == null || llm.modelId() == null ? 0L : llm.modelId();
        Map<String, Set<Integer>> changed = new HashMap<>();
        for (CodeupClient.DiffFile file : diff) {
            changed.put(file.path(), changedLines(file.patch()));
        }
        Set<String> diffPaths = changed.keySet();
        int blocker = 0;
        int major = 0;
        int minor = 0;
        Set<String> fingerprints = new LinkedHashSet<>();
        for (Issue issue : report.issues() == null ? List.<Issue>of() : report.issues()) {
            // 防编造：文件不在差异里的直接丢掉
            if (issue.file() == null || !diffPaths.contains(issue.file())) {
                continue;
            }
            String severity = StrUtil.blankToDefault(issue.severity(), "minor").toLowerCase();
            Set<Integer> lines0 = changed.get(issue.file());
            boolean located = issue.lineStart() != null && lines0 != null && lines0.contains(issue.lineStart());
            if (!located) {
                // 行号不在改动范围：降一级并标注位置不确定
                severity = demote(severity);
            }
            String detail = StrUtil.maxLength(issue.detail(), 4000);
            if (!located) {
                detail = StrUtil.maxLength("位置不确定。" + StrUtil.blankToDefault(detail, ""), 4000);
            }
            // 指纹不用模型写的标题（标题每次可能不同），改用「文件 + 类别 + 行号所在 20 行区间」
            String fingerprint = SecureUtil.md5(issue.file() + "|" + StrUtil.blankToDefault(issue.category(), "quality")
                    + "|" + lineBucket(issue.lineStart()));
            if (!fingerprints.add(fingerprint)) {
                continue;
            }
            aiReviewIssueMapper.insert(AiReviewIssueDO.builder().taskId(task.getId()).repositoryId(task.getRepositoryId())
                    .changeRequestId(task.getChangeRequestId()).filePath(StrUtil.maxLength(issue.file(), 500))
                    .lineStart(issue.lineStart()).lineEnd(issue.lineEnd()).severity(severity)
                    .category(StrUtil.maxLength(StrUtil.blankToDefault(issue.category(), "quality"), 32))
                    .title(StrUtil.maxLength(StrUtil.blankToDefault(issue.title(), "（无标题）"), 500))
                    .detail(detail).suggestion(StrUtil.maxLength(issue.suggestion(), 4000))
                    .fingerprint(fingerprint).status("open").build());
            switch (severity) {
                case "blocker" -> blocker++;
                case "major" -> major++;
                default -> minor++;
            }
        }
        // 同一合并请求出新版本：上一版有、这一版没有的问题，且所在行这次确实被改动过 → 标「可能已修复」等人确认。
        // 已采纳（adopted）的不自动关闭；行没动过的不动（可能只是这次没报）。
        int maybeFixed = 0;
        Set<String> touchedBuckets = new HashSet<>();
        for (Map.Entry<String, Set<Integer>> entry : changed.entrySet()) {
            for (Integer line : entry.getValue()) {
                touchedBuckets.add(entry.getKey() + "|" + lineBucket(line));
            }
        }
        for (AiReviewIssueDO old : aiReviewIssueMapper.selectOpenByChangeRequest(task.getRepositoryId(), task.getChangeRequestId())) {
            if (fingerprints.contains(old.getFingerprint()) || "adopted".equals(old.getStatus())) {
                continue;
            }
            if (touchedBuckets.contains(old.getFilePath() + "|" + lineBucket(old.getLineStart()))) {
                // 单独状态「可能已修复」，由人确认后才变 fixed
                jdbcTemplate.update("UPDATE channel_ai_review_issue SET status='maybe_fixed', feedback=?, updater=?"
                                + " WHERE tenant_id=? AND id=?",
                        "所在代码已改动，可能已修复（请确认）", String.valueOf(businessGuard.actorOrSystem()),
                        ChannelTenantContext.tenantId(), old.getId());
                maybeFixed++;
            }
        }
        int fixed = maybeFixed;
        Long aiRunId = aiRunRecorder.record("code_review", null, modelId, PROMPT_VERSION,
                Map.of("repositoryId", task.getRepositoryId(), "changeRequestId", task.getChangeRequestId(),
                        "headSha", StrUtil.blankToDefault(task.getHeadSha(), "")),
                JsonUtils.toJsonString(report), "succeeded", null,
                llm == null ? 0 : (llm.inputTokens() == null ? 0 : llm.inputTokens()),
                llm == null ? 0 : (llm.outputTokens() == null ? 0 : llm.outputTokens()),
                System.currentTimeMillis() - start, inputContent);
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status='completed', summary=?, blocker_count=?, major_count=?,"
                        + " minor_count=?, model_id=?, duration_ms=?, diff_files=?, diff_lines=?, redacted=?, ai_run_id=?,"
                        + " input_tokens=?, output_tokens=?, finished_time=NOW(), error=NULL, updater=? WHERE tenant_id=? AND id=?",
                StrUtil.maxLength(report.summary(), 2000), blocker, major, minor, modelId,
                System.currentTimeMillis() - start, diff.size(), lines, redacted, aiRunId,
                llm == null || llm.inputTokens() == null ? 0 : llm.inputTokens(),
                llm == null || llm.outputTokens() == null ? 0 : llm.outputTokens(),
                String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), task.getId());
        log.info("[aiReview][任务({}) 完成：blocker {}，major {}，minor {}，自动标已修复 {}]", task.getId(), blocker, major, minor, fixed);
    }

    /** 顺延：保持待审，明天额度恢复后继续跑（不消耗尝试次数） */
    private void defer(AiReviewTaskDO task, String reason) {
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status='pending', attempts=GREATEST(attempts-1,0),"
                        + " error=?, updater=? WHERE tenant_id=? AND id=?",
                StrUtil.maxLength(reason, 990), String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), task.getId());
    }

    /** 任务状态 → 运行记录状态：不是 completed 就不能记成功（解析失败只调 fail 不抛错） */
    private static String runStatusOf(AiReviewTaskDO task) {
        if (task == null) {
            return "failed";
        }
        if ("completed".equals(task.getStatus())) {
            return "success";
        }
        if ("skipped".equals(task.getStatus())) {
            return "skipped";
        }
        // 额度用完是「顺延」不是失败：任务状态仍是 pending，靠 error 里的说明区分
        if ("pending".equals(task.getStatus()) && StrUtil.contains(task.getError(), "顺延")) {
            return "deferred";
        }
        return "failed";
    }

    private void markSkipped(AiReviewTaskDO task, String reason) {
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status='skipped', finished_time=NOW(), error=?, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                StrUtil.maxLength(reason, 990), String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), task.getId());
    }

    private void fail(AiReviewTaskDO task, String error, ChannelAgentLlmClient.LlmResult llm, long start) {
        fail(task, error, llm, start, null);
    }

    private void fail(AiReviewTaskDO task, String error, ChannelAgentLlmClient.LlmResult llm, long start,
                      String inputContent) {
        Long modelId = llm == null || llm.modelId() == null ? 0L : llm.modelId();
        aiRunRecorder.record("code_review", null, modelId, PROMPT_VERSION,
                Map.of("repositoryId", task.getRepositoryId(), "changeRequestId", task.getChangeRequestId()),
                null, "failed", error,
                llm == null || llm.inputTokens() == null ? 0 : llm.inputTokens(),
                llm == null || llm.outputTokens() == null ? 0 : llm.outputTokens(),
                System.currentTimeMillis() - start);
        String status = task.getAttempts() != null && task.getAttempts() + 1 >= MAX_ATTEMPTS ? "failed" : "pending";
        jdbcTemplate.update("UPDATE channel_ai_review_task SET status=?, finished_time=NOW(), error=?, duration_ms=?, updater=?"
                        + " WHERE tenant_id=? AND id=?",
                status, StrUtil.maxLength(error, 990), System.currentTimeMillis() - start,
                String.valueOf(businessGuard.actorOrSystem()), ChannelTenantContext.tenantId(), task.getId());
    }

    /** 行号落在哪个 20 行区间（行号为空时用 -1） */
    static int lineBucket(Integer line) {
        return line == null || line <= 0 ? -1 : (line - 1) / 20;
    }

    private static String demote(String severity) {
        return switch (severity) {
            case "blocker" -> "major";
            case "major" -> "minor";
            default -> "info";
        };
    }

    /** 差异里新增/修改的行号集合（@@ -a,b +c,d @@ → c..c+d-1） */
    static Set<Integer> changedLines(String patch) {
        Set<Integer> lines = new HashSet<>();
        if (StrUtil.isBlank(patch)) {
            return lines;
        }
        int current = -1;
        for (String line : patch.split("\n")) {
            Matcher matcher = HUNK.matcher(line.trim());
            if (matcher.find()) {
                current = Integer.parseInt(matcher.group(1));
                continue;
            }
            if (current < 0) {
                continue;
            }
            if (line.startsWith("+") && !line.startsWith("+++")) {
                lines.add(current);
                current++;
            } else if (line.startsWith("-") && !line.startsWith("---")) {
                // 删除行不占新文件行号
            } else {
                current++;
            }
        }
        return lines;
    }

    static int countChangedLines(String patch) {
        if (StrUtil.isBlank(patch)) {
            return 0;
        }
        int count = 0;
        for (String line : patch.split("\n")) {
            if ((line.startsWith("+") || line.startsWith("-")) && !line.startsWith("+++") && !line.startsWith("---")) {
                count++;
            }
        }
        return count;
    }

    static BigDecimal confidence(Integer value) {
        return value == null ? null : BigDecimal.valueOf(value);
    }

}
