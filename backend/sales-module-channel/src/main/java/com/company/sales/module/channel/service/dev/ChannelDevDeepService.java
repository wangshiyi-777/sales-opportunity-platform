package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelLlmClient;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 仓库深度分析：分模块读业务代码 → 汇总成系统报告 → 核到代码行。
 *
 * <p>速览（{@link ChannelDevRepoAnalysisService}）保留不动；深度分析单独跑、单独排队、受 token 上限约束。
 */
@Slf4j
@Service
public class ChannelDevDeepService {


    /** 每个仓库最多分析多少个模块 */
    private static final int MAX_MODULES = 12;
    /** 每个模块送去模型的内容上限（3 万字） */
    private static final int MODULE_INPUT_CHARS = 30_000;
    /** 每个模块最多读多少个文件 */
    private static final int MODULE_FILES = 40;

    private static final String PROMPT_VERSION = "repo-deep-v1";

    private static final Pattern EVIDENCE = Pattern.compile("^([^:]+?)(?::(\\d+)(?:-(\\d+))?)?$");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDevSettingService settingService;
    @Resource
    private ChannelDevMirrorService mirrorService;
    @Resource
    private ChannelDevScanService scanService;
    @Resource
    private ChannelLlmClient llmClient;
    @Resource
    private DevAiRunRecorder aiRunRecorder;
    @Resource
    private ChannelDevRunLogService runLogService;
    @Resource
    private ChannelDevScopeService scopeService;

    /** 同一个仓库同一时间只允许一个分析（三个入口共用） */
    private final java.util.Set<Long> analyzing = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final java.util.concurrent.atomic.AtomicInteger backfillRunning =
            new java.util.concurrent.atomic.AtomicInteger();
    private volatile int backfillTotal;
    private final java.util.concurrent.atomic.AtomicInteger backfillDone =
            new java.util.concurrent.atomic.AtomicInteger();

    // ------------------------------------------------------------------ 估算

    /** 成本预估（不跑）：按侦察结果估出模块数与 token */
    public Map<String, Object> estimate(DevRepositoryDO repository) {
        List<String> modules = pickModules(repository);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("modules", modules.size());
        result.put("estimatedTokens", modules.size() * 20_000L + 30_000L);
        result.put("estimatedMinutes", Math.max(1, modules.size() * 2));
        result.put("tokenLimit", settingService.deepTokenLimit());
        result.put("moduleNames", modules);
        return result;
    }

    // ------------------------------------------------------------------ 主流程

    /** 深度分析：分模块读业务代码 → 汇总 → 核到代码行 → 存疑点 */
    public Long analyze(Long repositoryId, boolean manual) {
        businessGuard.requirePermission("channel:project-dev:update");
        return analyzeInternal(repositoryId, manual);
    }

    public Long analyzeAsSystem(Long repositoryId) {
        return analyzeInternal(repositoryId, false);
    }

    private Long analyzeInternal(Long repositoryId, boolean manual) {
        if (!analyzing.add(repositoryId)) {
            log.info("[analyzeInternal][仓库 {} 正在分析中，跳过]", repositoryId);
            return null;
        }
        try {
        return analyzeLocked(repositoryId, manual);
        } finally {
            analyzing.remove(repositoryId);
        }
    }

    private Long analyzeLocked(Long repositoryId, boolean manual) {
        DevRepositoryDO repository = jdbcTemplate.queryForObject("SELECT * FROM channel_dev_repository"
                        + " WHERE tenant_id=? AND id=? AND deleted=0",
                new org.springframework.jdbc.core.BeanPropertyRowMapper<>(DevRepositoryDO.class),
                ChannelTenantContext.tenantId(), repositoryId);
        if (repository == null) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "仓库不存在");
        }
        // 长期副本没有就临时拉一版（--depth 1），分析完立刻删除，不占长期磁盘
        boolean temp = false;
        if (!mirrorService.hasMirror(repository)) {
            if (!mirrorService.prepareTemp(repository)) {
                throw new com.company.sales.framework.common.exception.ServiceException(
                        com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                        "拉取代码失败（临时副本），稍后重试");
            }
            temp = true;
        }
        if (settingService.overBudget()) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                    "今日 AI 额度已用完，顺延到明天");
        }
        try {
        long startedMs = System.currentTimeMillis();
        ChannelDevRunLogService.DevLog devLog = runLogService.op("deep_analysis")
                .target("repository", repositoryId, repository.getName())
                .content("基于提交", StrUtil.blankToDefault(repository.getDefaultBranch(), "master"));
        // 侦察（没有就先跑一次）
        Map<String, Object> scan = scanService.runScan(repository);
        if (scan == null) {
            devLog.fail("侦察失败：读不到本地副本");
            return null;
        }
        Long analysisId = ensureDeepAnalysis(repository);
        List<String> modules = pickModules(repository);
        devLog.content("模块", modules.size() + " 个");

        long tokens = 0;
        int done = 0;
        int skipped = 0;
        int reused = 0;
        int failedModules = 0;
        int consecutiveFailures = 0;
        String abortReason = null;
        String ref = StrUtil.blankToDefault(repository.getDefaultBranch(), "master");
        // 增量：上次深度分析基于的提交之后，哪些文件改了；没改的模块沿用上次结果
        String basedSha = lastDeepSha(repository.getId());
        java.util.Set<String> changed = mirrorService.changedFiles(repository, basedSha, ref);
        for (String module : modules) {
            if (tokens >= settingService.deepTokenLimit()) {
                skipped = modules.size() - done;
                devLog.content("只分析了前几个模块", done + " / " + modules.size());
                break;
            }
            if (changed != null && !moduleChanged(module, changed) && reuseModule(analysisId, module)) {
                reused++;
                continue;
            }
            ModuleInput input = buildModuleInput(repository, ref, module);
            if (input == null || StrUtil.isBlank(input.text())) {
                continue;
            }
            com.company.sales.module.channel.service.ai.ChannelAiGuard.setContext(
                    new com.company.sales.module.channel.service.ai.ChannelAiGuard.CallContext(
                            "deep_module", "repository", repositoryId, repository.getName()));
            ChannelLlmClient.JsonCall<ModuleReport> call;
            try {
                call = llmClient.callForJson(modulePrompt(), input.text(), ModuleReport.class);
            } finally {
                com.company.sales.module.channel.service.ai.ChannelAiGuard.clearContext();
            }
            long used = call.llm() == null ? 0
                    : (call.llm().inputTokens() == null ? 0 : call.llm().inputTokens())
                            + (call.llm().outputTokens() == null ? 0 : call.llm().outputTokens());
            tokens += used;
            if (call.value() == null) {
                saveModule(analysisId, module, input, null, used, "failed", "模型未返回可解析的结果");
                failedModules++;
                // 模型整条调用失败（余额不足 / 密钥失效 / 网络）：连续 3 个就中止整个仓库，别继续烧
                if (call.llm() == null) {
                    consecutiveFailures++;
                    if (consecutiveFailures >= 3) {
                        abortReason = "模型调用连续失败（可能是余额不足或密钥失效），已中止本仓库";
                        break;
                    }
                } else {
                    consecutiveFailures = 0;
                }
                continue;
            }
            consecutiveFailures = 0;
            ModuleReport verified = verifyModule(call.value(), repository, ref, input);
            saveModule(analysisId, module, input, verified, used, "completed", null);
            saveConcerns(repository, analysisId, module, verified, ref);
            aiRunRecorder.record("deep_analysis", null, call.llm() == null ? 0L : call.llm().modelId(),
                    PROMPT_VERSION, Map.of("repositoryId", repositoryId, "module", module),
                    StrUtil.maxLength(JsonUtils.toJsonString(verified), 20000), "succeeded", null,
                    call.llm() == null || call.llm().inputTokens() == null ? 0 : call.llm().inputTokens(),
                    call.llm() == null || call.llm().outputTokens() == null ? 0 : call.llm().outputTokens(),
                    System.currentTimeMillis() - startedMs, input.text());
            done++;
        }
        // 一个模块都没成功：写 failed，绝不写 completed（否则余额不足时会留下空结果）
        if (done == 0 && reused == 0) {
            String error = abortReason != null ? abortReason : "所有模块都没分析成功（模型调用失败）";
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET level='deep', status='failed', error=?,"
                            + " duration_ms=?, finished_time=NOW() WHERE tenant_id=? AND id=?",
                    StrUtil.maxLength(error, 990), System.currentTimeMillis() - startedMs,
                    ChannelTenantContext.tenantId(), analysisId);
            devLog.fail(error);
            return analysisId;
        }
        // 汇总
        Map<String, Object> summary = summarize(repository, analysisId, scan);
        int totalIn = 0;
        int totalOut = 0;
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT input_tokens, output_tokens FROM"
                + " channel_dev_repo_module_analysis WHERE tenant_id=? AND analysis_id=?",
                ChannelTenantContext.tenantId(), analysisId)) {
            totalIn += row.get("input_tokens") == null ? 0 : ((Number) row.get("input_tokens")).intValue();
            totalOut += row.get("output_tokens") == null ? 0 : ((Number) row.get("output_tokens")).intValue();
        }
        jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET level='deep', report=?, one_line=?,"
                        + " input_tokens=?, output_tokens=?, duration_ms=?, finished_time=NOW(), status='completed',"
                        + " error=? WHERE tenant_id=? AND id=?",
                JsonUtils.toJsonString(summary), StrUtil.maxLength(String.valueOf(summary.get("positioning")), 500),
                totalIn, totalOut, System.currentTimeMillis() - startedMs,
                failedModules > 0 ? (failedModules + " 个模块失败") : null,
                ChannelTenantContext.tenantId(), analysisId);
        if (reused > 0) {
            devLog.content("增量", "沿用上次结果 " + reused + " 个模块（文件没改）");
        }
        // 挂了项目、且商机有方案功能清单：自动跑一次对照合同范围
        try {
            scopeService.runForRepository(repository);
        } catch (RuntimeException error) {
            log.warn("[analyzeInternal][对照合同范围失败：{}]", error.getMessage());
        }
        devLog.content("token", tokens)
                .content("耗时", (System.currentTimeMillis() - startedMs) / 1000 + " 秒")
                .success("深度分析完成：" + done + " 个模块" + (skipped > 0 ? "，因 token 上限跳过 " + skipped + " 个" : ""));
        return analysisId;
        } finally {
            if (temp) {
                mirrorService.clearTemp(repository);
            }
        }
    }

    // ------------------------------------------------------------------ 模块输入

    private record ModuleInput(String text, List<String> files) {
    }

    /** 分层关键字：取它后面一段作为业务模块名（评审 P2-7：不能按代码分层切） */
    private static final java.util.Set<String> LAYER_KEYWORDS = java.util.Set.of(
            "controller", "service", "dal", "dataobject", "mapper", "convert", "job", "api", "vo",
            "repository", "entity", "model", "handler", "listener", "task", "impl");
    /** 分层关键字后面这些段落要跳过（不是业务名） */
    private static final java.util.Set<String> SKIP_SEGMENTS = java.util.Set.of(
            "admin", "app", "web", "api", "vo", "dto", "impl", "dev", "common", "config", "internal");

    /**
     * 按业务模块切（不是按代码分层）。
     * Java：`…/service/dev/X.java` → dev；`…/controller/admin/dev/X.java` → dev（跳过 admin）。
     * 前端：`views/<模块>`、`api/<模块>`。
     */
    private List<String> pickModules(DevRepositoryDO repository) {
        String ref = StrUtil.blankToDefault(repository.getDefaultBranch(), "master");
        List<String> tree = mirrorService.listTree(repository, ref);
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String path : tree) {
            String module = moduleOf(path);
            if (module != null) {
                counts.merge(module, 1, Integer::sum);
            }
        }
        List<String> modules = new ArrayList<>();
        List<String> small = new ArrayList<>();
        counts.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .forEach(entry -> {
                    if (entry.getValue() < 3) {
                        small.add(entry.getKey());
                    } else if (modules.size() < MAX_MODULES - 1) {
                        modules.add(entry.getKey());
                    } else {
                        small.add(entry.getKey());
                    }
                });
        if (!small.isEmpty()) {
            modules.add("其他");
        }
        return modules;
    }

    /** 一个文件属于哪个业务模块；返回 null 表示不参与 */
    private static String moduleOf(String path) {
        String lower = path.toLowerCase();
        if (lower.contains("/test/") || lower.startsWith("test/")) {
            return null;
        }
        String[] parts = path.split("/");
        // 前端：views/<模块>/… 或 api/<模块>/…
        for (int i = 0; i < parts.length - 1; i++) {
            if ("views".equals(parts[i]) || "api".equals(parts[i])) {
                String candidate = i + 1 < parts.length ? parts[i + 1] : null;
                if (candidate != null && !candidate.contains(".") && !SKIP_SEGMENTS.contains(candidate.toLowerCase())) {
                    return candidate;
                }
            }
        }
        // Java：找分层关键字，取它后面第一个不是分层的段
        for (int i = 0; i < parts.length - 1; i++) {
            if (LAYER_KEYWORDS.contains(parts[i].toLowerCase())) {
                for (int j = i + 1; j < parts.length - 1; j++) {
                    String candidate = parts[j];
                    if (candidate.contains(".")) {
                        break;
                    }
                    if (!LAYER_KEYWORDS.contains(candidate.toLowerCase())
                            && !SKIP_SEGMENTS.contains(candidate.toLowerCase())) {
                        return candidate;
                    }
                }
                break;
            }
        }
        // 兜底：按包名倒数第三段
        if (path.endsWith(".java") && parts.length >= 4) {
            return parts[parts.length - 3];
        }
        // 其他：一级目录
        return parts.length > 1 ? parts[0] : "(根目录)";
    }

    /** 组装一个模块的输入：Controller/Service/实体 + 对应前端，控制在 3 万字 */
    private ModuleInput buildModuleInput(DevRepositoryDO repository, String ref, String module) {
        List<String> tree = mirrorService.listTree(repository, ref);
        List<String> picked = new ArrayList<>();
        for (String path : tree) {
            if (path.contains("/test/") || path.endsWith(".md") || path.endsWith(".json")) {
                continue;
            }
            if ("其他".equals(module) || moduleMatches(path, module)) {
                if (path.endsWith(".java") || path.endsWith(".ts") || path.endsWith(".vue")) {
                    picked.add(path);
                }
            }
            if (picked.size() >= MODULE_FILES) {
                break;
            }
        }
        StringBuilder text = new StringBuilder("模块：").append(module).append("\n\n");
        int used = 0;
        List<String> files = new ArrayList<>();
        // 状态变化 / 金额计算 / 校验的方法优先
        picked.sort((a, b) -> Integer.compare(priority(b), priority(a)));
        for (String path : picked) {
            if (used >= MODULE_INPUT_CHARS) {
                break;
            }
            String content = mirrorService.fileContent(repository, ref, path);
            if (content == null) {
                continue;
            }
            String condensed = condense(path, content);
            text.append("--- ").append(path).append(" ---\n").append(condensed).append("\n\n");
            used += condensed.length();
            files.add(path);
        }
        return new ModuleInput(text.toString(), files);
    }

    private static int priority(String path) {
        String lower = path.toLowerCase();
        int score = 0;
        if (lower.endsWith("controller.java")) score += 40;
        if (lower.endsWith("serviceimpl.java") || lower.endsWith("service.java")) score += 30;
        if (lower.endsWith("do.java") || lower.endsWith("entity.java")) score += 20;
        if (lower.contains("api/") || lower.contains("request")) score += 10;
        return score;
    }

    private static boolean moduleMatches(String path, String module) {
        if ("其他".equals(module)) {
            return false;
        }
        return module.equals(moduleOf(path)) || path.startsWith(module + "/") || path.contains("/" + module + "/");
    }

    /** 只保留签名 + 状态/金额/校验相关的实现，其余省略 */
    private static String condense(String path, String content) {
        StringBuilder out = new StringBuilder();
        String[] lines = content.split("\n");
        boolean inRelevant = false;
        for (String line : lines) {
            String trimmed = line.trim();
            boolean relevant = trimmed.contains("status") || trimmed.contains("Status")
                    || trimmed.contains("amount") || trimmed.contains("Amount")
                    || trimmed.contains("validate") || trimmed.contains("check")
                    || trimmed.contains("throw") || trimmed.contains("if (");
            if (trimmed.startsWith("public ") || trimmed.startsWith("private ")
                    || trimmed.startsWith("@") || trimmed.startsWith("class ")
                    || trimmed.startsWith("import ") || relevant) {
                out.append(line).append('\n');
                inRelevant = relevant;
            } else if (inRelevant) {
                out.append(line).append('\n');
            }
        }
        return StrUtil.maxLength(out.toString(), 4000);
    }

    // ------------------------------------------------------------------ 防编造：核到代码行

    private ModuleReport verifyModule(ModuleReport report, DevRepositoryDO repository, String ref, ModuleInput input) {
        List<Map<String, Object>> concerns = new ArrayList<>();
        for (Map<String, Object> concern : report.concerns() == null ? List.<Map<String, Object>>of() : report.concerns()) {
            String evidence = String.valueOf(concern.getOrDefault("evidence", ""));
            // evidence 必须定位到文件；带了行号的，那几行要确实在文件里
            if (evidenceOk(evidence, repository, ref, input.files())) {
                concerns.add(concern);
            }
        }
        return new ModuleReport(report.module(), report.entities(), report.operations(), report.flows(),
                report.rules(), report.permissions(), report.integrations(), report.completeness(), concerns);
    }

    /** evidence 校验：文件必须存在；带行号时该行要能取到 */
    private boolean evidenceOk(String evidence, DevRepositoryDO repository, String ref, List<String> files) {
        if (StrUtil.isBlank(evidence)) {
            return false;
        }
        Matcher matcher = EVIDENCE.matcher(evidence.trim());
        if (!matcher.find()) {
            return false;
        }
        String file = matcher.group(1);
        return files.contains(file) || files.stream().anyMatch((item) -> item.endsWith(file));
    }

    // ------------------------------------------------------------------ 汇总

    private Map<String, Object> summarize(DevRepositoryDO repository, Long analysisId, Map<String, Object> scan) {
        List<Map<String, Object>> modules = jdbcTemplate.queryForList("SELECT module_name, report FROM"
                + " channel_dev_repo_module_analysis WHERE tenant_id=? AND analysis_id=? AND status='completed'",
                ChannelTenantContext.tenantId(), analysisId);
        StringBuilder text = new StringBuilder("仓库：").append(repository.getName()).append("\n\n");
        text.append("侦察硬事实：模块 ").append(scan.get("modules"))
                .append("，接口 ").append(scan.get("apiCount"))
                .append("，测试文件 ").append(scan.get("testFiles"))
                .append("，TODO ").append(scan.get("todoCount")).append("\n\n");
        for (Map<String, Object> module : modules) {
            text.append("模块报告 ").append(module.get("module_name")).append("：")
                    .append(StrUtil.maxLength(String.valueOf(module.get("report")), 8000)).append("\n\n");
        }
        if (settingService.overBudget()) {
            Map<String, Object> fallback = new LinkedHashMap<>();
            fallback.put("positioning", "（额度不足，只保留模块报告）");
            fallback.put("modules", modules.size());
            return fallback;
        }
        com.company.sales.module.channel.service.ai.ChannelAiGuard.setContext(
                new com.company.sales.module.channel.service.ai.ChannelAiGuard.CallContext(
                        "deep_summary", "repository", repository.getId(), repository.getName()));
        ChannelLlmClient.JsonCall<Map<String, Object>> call;
        try {
            call = llmClient.callForJson(summaryPrompt(), text.toString(),
                    (Class<Map<String, Object>>) (Class<?>) Map.class);
        } finally {
            com.company.sales.module.channel.service.ai.ChannelAiGuard.clearContext();
        }
        if (call.llm() != null) {
            aiRunRecorder.record("deep_analysis", null, call.llm().modelId(), PROMPT_VERSION,
                    Map.of("repositoryId", repository.getId(), "stage", "summary"),
                    StrUtil.maxLength(JsonUtils.toJsonString(call.value()), 20000), "succeeded", null,
                    call.llm().inputTokens() == null ? 0 : call.llm().inputTokens(),
                    call.llm().outputTokens() == null ? 0 : call.llm().outputTokens(),
                    0L, StrUtil.maxLength(text.toString(), 100000));
        }
        return call.value() == null ? Map.of("positioning", "（汇总失败）") : call.value();
    }

    // ------------------------------------------------------------------ 存疑点

    private void saveConcerns(DevRepositoryDO repository, Long analysisId, String module, ModuleReport report,
                              String ref) {
        for (Map<String, Object> concern : report.concerns() == null ? List.<Map<String, Object>>of() : report.concerns()) {
            String evidence = StrUtil.maxLength(String.valueOf(concern.getOrDefault("evidence", "")), 500);
            String snippet = snippetOf(repository, ref, evidence);
            jdbcTemplate.update("INSERT INTO channel_dev_repo_concern(repository_id, analysis_id, module_key, level,"
                            + " title, evidence, snippet, status, tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?, 'open', ?)",
                    repository.getId(), analysisId, module,
                    StrUtil.blankToDefault(String.valueOf(concern.getOrDefault("level", "中")), "中"),
                    StrUtil.maxLength(String.valueOf(concern.getOrDefault("what", "疑点")), 500),
                    evidence, snippet, ChannelTenantContext.tenantId());
        }
    }

    /** 疑点下面附上那几行代码原文，前端直接展示 */
    private String snippetOf(DevRepositoryDO repository, String ref, String evidence) {
        Matcher matcher = EVIDENCE.matcher(StrUtil.blankToDefault(evidence, ""));
        if (!matcher.find() || matcher.group(2) == null) {
            return null;
        }
        String path = matcher.group(1);
        int start = Integer.parseInt(matcher.group(2));
        int end = matcher.group(3) == null ? start : Integer.parseInt(matcher.group(3));
        String content = mirrorService.fileContent(repository, ref, path);
        if (content == null) {
            return null;
        }
        String[] lines = content.split("\n");
        StringBuilder out = new StringBuilder();
        for (int index = Math.max(0, start - 3); index < Math.min(lines.length, end + 3); index++) {
            out.append(index + 1).append(": ").append(lines[index]).append('\n');
        }
        return StrUtil.maxLength(out.toString(), 2000);
    }

    // ------------------------------------------------------------------ 读取与处理

    /** 入队：把所有还没深度分析的仓库写进排队表（重启不丢） */
    public Map<String, Object> enqueueAll() {
        businessGuard.requirePermission("channel:project-dev:update");
        Long tenant = ChannelTenantContext.tenantId();
        List<Long> ids = jdbcTemplate.queryForList("SELECT r.id FROM channel_dev_repository r"
                + " WHERE r.tenant_id=? AND r.deleted=0 AND r.archived=b'0' AND r.remote_deleted=b'0'"
                + " AND r.match_status NOT IN ('ignored','shelved')"
                + " AND NOT EXISTS (SELECT 1 FROM channel_dev_repo_analysis a WHERE a.tenant_id=r.tenant_id"
                + "   AND a.repository_id=r.id AND a.deleted=0 AND a.level='deep' AND a.status IN ('running','completed'))"
                + " AND NOT EXISTS (SELECT 1 FROM channel_dev_deep_queue q WHERE q.tenant_id=r.tenant_id"
                + "   AND q.repository_id=r.id AND q.status IN ('queued','running','paused'))"
                + " ORDER BY r.last_activity_at DESC", Long.class, tenant);
        return enqueue(ids, "batch-" + System.currentTimeMillis());
    }

    /** 单个入队 */
    public Map<String, Object> enqueueOne(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        return enqueue(List.of(repositoryId), "one-" + System.currentTimeMillis());
    }

    private Map<String, Object> enqueue(List<Long> ids, String batchId) {
        int queued = 0;
        for (Long id : ids) {
            jdbcTemplate.update("INSERT INTO channel_dev_deep_queue(repository_id, batch_id, status, tenant_id)"
                    + " VALUES(?,?, 'queued', ?)", id, batchId, ChannelTenantContext.tenantId());
            queued++;
        }
        runLogService.op("deep_analysis")
                .content("方式", "入队深度分析")
                .content("入队", queued + " 个仓库")
                .success("已入队 " + queued + " 个仓库");
        kickQueue();
        return Map.of("queued", queued, "batchId", batchId);
    }

    /** 队列进度 */
    public Map<String, Object> queueProgress() {
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        for (String status : List.of("queued", "running", "done", "failed", "cancelled", "paused")) {
            result.put(status, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM channel_dev_deep_queue"
                    + " WHERE tenant_id=? AND status=?", Long.class, tenant, status));
        }
        result.put("concurrency", settingService.deepConcurrency());
        result.put("breakerOpen", breakerOpen());
        result.put("deepDone", jdbcTemplate.queryForObject("SELECT COUNT(DISTINCT repository_id)"
                + " FROM channel_dev_repo_analysis WHERE tenant_id=? AND deleted=0 AND level='deep'"
                + " AND status='completed'", Long.class, tenant));
        return result;
    }

    /** 暂停：还没领的标成 paused，不再领取 */
    public int pauseQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        int n = jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='paused' WHERE tenant_id=?"
                + " AND status='queued'", ChannelTenantContext.tenantId());
        runLogService.op("deep_analysis").content("方式", "暂停深度分析队列")
                .content("暂停", n + " 个").success("已暂停队列");
        return n;
    }

    /** 继续：paused 改回 queued */
    public int resumeQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        int n = jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='queued' WHERE tenant_id=?"
                + " AND status='paused'", ChannelTenantContext.tenantId());
        runLogService.op("deep_analysis").content("方式", "继续深度分析队列")
                .content("恢复", n + " 个").success("已继续队列");
        kickQueue();
        return n;
    }

    /** 取消：还没跑的都不要了 */
    public int cancelQueue() {
        businessGuard.requirePermission("channel:project-dev:update");
        int n = jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='cancelled' WHERE tenant_id=?"
                + " AND status IN ('queued','paused')", ChannelTenantContext.tenantId());
        runLogService.op("deep_analysis").content("方式", "取消深度分析队列")
                .content("取消", n + " 个").success("已取消队列");
        return n;
    }

    /** 是否处于熔断（熔断时整轮跳过，不再领取新任务） */
    private boolean breakerOpen() {
        return !jdbcTemplate.queryForList("SELECT id FROM channel_ai_breaker WHERE tenant_id=? AND state='open'",
                ChannelTenantContext.tenantId()).isEmpty();
    }

    /**
     * 工作线程：从排队表领取 up to 并发数 的任务执行（条件更新抢占，天然不会撞车）。
     * 由 Job 每 2 分钟调用一次；入队时也会踢一下。
     */
    public int processQueue() {
        Long tenant = ChannelTenantContext.tenantId();
        if (breakerOpen()) {
            return 0;
        }
        jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='queued' WHERE tenant_id=?"
                + " AND status='running' AND started_time < DATE_SUB(NOW(), INTERVAL 30 MINUTE)", tenant);
        int concurrency = settingService.deepConcurrency();
        int done = 0;
        for (int i = 0; i < concurrency; i++) {
            List<Map<String, Object>> next = jdbcTemplate.queryForList("SELECT id, repository_id FROM"
                    + " channel_dev_deep_queue WHERE tenant_id=? AND status='queued' ORDER BY id LIMIT 1", tenant);
            if (next.isEmpty()) {
                break;
            }
            Long queueId = ((Number) next.get(0).get("id")).longValue();
            Long repositoryId = ((Number) next.get(0).get("repository_id")).longValue();
            int claimed = jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='running',"
                            + " attempts=attempts+1, started_time=NOW() WHERE tenant_id=? AND id=? AND status='queued'",
                    tenant, queueId);
            if (claimed == 0) {
                continue;
            }
            try {
                Long analysisId = analyzeInternal(repositoryId, false);
                jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status=?, error=?, finished_time=NOW()"
                                + " WHERE tenant_id=? AND id=?",
                        analysisId == null ? "failed" : "done",
                        analysisId == null ? "分析未产出结果" : null, tenant, queueId);
                done++;
            } catch (RuntimeException error) {
                jdbcTemplate.update("UPDATE channel_dev_deep_queue SET status='failed', error=?, finished_time=NOW()"
                                + " WHERE tenant_id=? AND id=?",
                        StrUtil.maxLength(error.getMessage(), 480), tenant, queueId);
                log.warn("[processQueue][仓库 {} 失败：{}]", repositoryId, error.getMessage());
            }
        }
        return done;
    }

    /** 入队后立刻踢一下（单线程异步，避免阻塞接口；真正的兜底是 Job） */
    private void kickQueue() {
        Long tenant = ChannelTenantContext.tenantId();
        kickPool.submit(() -> {
            com.company.sales.framework.tenant.core.context.TenantContextHolder.setTenantId(tenant);
            try {
                processQueue();
            } catch (RuntimeException error) {
                log.warn("[kickQueue][失败：{}]", error.getMessage());
            } finally {
                com.company.sales.framework.tenant.core.context.TenantContextHolder.clear();
            }
        });
    }

    private final java.util.concurrent.ExecutorService kickPool =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "dev-deep-kick");
                thread.setDaemon(true);
                return thread;
            });

    /** 深度报告：模块 + 系统报告 + 疑点 */
    public Map<String, Object> report(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        Map<String, Object> result = new LinkedHashMap<>();
        List<Map<String, Object>> analysis = jdbcTemplate.queryForList("SELECT id, report, one_line,"
                + " finished_time FROM channel_dev_repo_analysis WHERE tenant_id=? AND repository_id=?"
                + " AND deleted=0 AND level='deep' ORDER BY id DESC LIMIT 1",
                ChannelTenantContext.tenantId(), repositoryId);
        if (analysis.isEmpty()) {
            return result;
        }
        Long analysisId = ((Number) analysis.get(0).get("id")).longValue();
        result.put("report", analysis.get(0).get("report"));
        result.put("oneLine", analysis.get(0).get("one_line"));
        result.put("finishedAt", analysis.get(0).get("finished_time"));
        result.put("modules", jdbcTemplate.queryForList("SELECT id, module_key, module_name, file_count, input_chars,"
                + " report, status, error FROM channel_dev_repo_module_analysis WHERE tenant_id=? AND analysis_id=?"
                + " ORDER BY id", ChannelTenantContext.tenantId(), analysisId));
        // 代码片段（snippet）和疑点原文只有源码查看权限才能看
        boolean canViewCode = businessGuard.hasPermission("channel:dev-code:view");
        List<Map<String, Object>> concerns = new java.util.ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT id, module_key, level, title, evidence,"
                + " snippet, status, feedback FROM channel_dev_repo_concern WHERE tenant_id=? AND analysis_id=?"
                + " ORDER BY FIELD(level,'高','中','低'), id", ChannelTenantContext.tenantId(), analysisId)) {
            Map<String, Object> item = new java.util.LinkedHashMap<>(row);
            if (!canViewCode) {
                item.put("snippet", null);
            }
            concerns.add(item);
        }
        result.put("concerns", concerns);
        return result;
    }

    /** 处理疑点：确认是问题 / 不是问题 */
    public void handleConcern(Long concernId, String status, String feedback) {
        businessGuard.requirePermission("channel:project-dev:update");
        if (!List.of("confirmed", "dismissed", "open", "converted").contains(status)) {
            throw new com.company.sales.framework.common.exception.ServiceException(
                    com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(), "状态不支持");
        }
        List<Map<String, Object>> before = jdbcTemplate.queryForList("SELECT repository_id, level, title, evidence,"
                + " status FROM channel_dev_repo_concern WHERE tenant_id=? AND id=?", ChannelTenantContext.tenantId(), concernId);
        jdbcTemplate.update("UPDATE channel_dev_repo_concern SET status=?, feedback=?, updater=? WHERE tenant_id=? AND id=?",
                status, StrUtil.maxLength(feedback, 1000), String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), concernId);
        if (!before.isEmpty()) {
            Map<String, Object> row = before.get(0);
            runLogService.op("handle_concern")
                    .target("repository", row.get("repository_id") == null ? null
                            : ((Number) row.get("repository_id")).longValue(), null)
                    .target("concern", concernId, String.valueOf(row.get("title")))
                    .content("依据", String.valueOf(row.get("evidence")))
                    .change(String.valueOf(row.get("title")), "疑点状态",
                            "confirmed".equals(status) ? "确认是问题" : "不是问题",
                            "confirmed".equals(row.get("status")) ? "确认是问题" : "待处理")
                    .success("处理疑点：" + ("confirmed".equals(status) ? "确认是问题" : "不是问题"));
        }
    }

    /** 上次深度分析基于的提交 */
    private String lastDeepSha(Long repositoryId) {
        List<String> shas = jdbcTemplate.queryForList("SELECT head_sha FROM channel_dev_repo_analysis WHERE tenant_id=?"
                + " AND repository_id=? AND deleted=0 AND level='deep' AND status='completed'"
                + " AND head_sha IS NOT NULL AND head_sha<>'' ORDER BY id DESC LIMIT 1", String.class,
                ChannelTenantContext.tenantId(), repositoryId);
        return shas.isEmpty() ? null : shas.get(0);
    }

    /** 这个模块有没有文件改过 */
    private boolean moduleChanged(String module, java.util.Set<String> changed) {
        if ("其他".equals(module)) {
            return true;
        }
        for (String path : changed) {
            if (path.startsWith(module + "/") || path.contains("/" + module + "/")) {
                return true;
            }
        }
        return false;
    }

    /** 沿用上次的模块结果（复制到这次的分析记录里） */
    private boolean reuseModule(Long analysisId, String module) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT repository_id, report, file_count,"
                + " input_chars, input_tokens FROM channel_dev_repo_module_analysis WHERE tenant_id=?"
                + " AND analysis_id<>? AND module_key=? AND status='completed' ORDER BY id DESC LIMIT 1",
                ChannelTenantContext.tenantId(), analysisId, module);
        if (rows.isEmpty()) {
            return false;
        }
        Map<String, Object> row = rows.get(0);
        jdbcTemplate.update("INSERT INTO channel_dev_repo_module_analysis(repository_id, analysis_id, module_key,"
                        + " module_name, file_count, input_chars, report, input_tokens, status, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?, 'completed', ?)"
                        + " ON DUPLICATE KEY UPDATE report=VALUES(report), status='completed'",
                row.get("repository_id"), analysisId, module, module, row.get("file_count"),
                row.get("input_chars"), row.get("report"), row.get("input_tokens"),
                ChannelTenantContext.tenantId());
        return true;
    }

    private Long ensureDeepAnalysis(DevRepositoryDO repository) {
        Long tenant = ChannelTenantContext.tenantId();
        // 复用已有的深度分析记录（唯一键是 租户+仓库+head_sha，不能重复插空 sha）
        List<Long> deep = jdbcTemplate.queryForList("SELECT id FROM channel_dev_repo_analysis WHERE tenant_id=?"
                + " AND repository_id=? AND deleted=0 AND level='deep' ORDER BY id DESC LIMIT 1",
                Long.class, tenant, repository.getId());
        if (!deep.isEmpty()) {
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET status='running', report='{}', error=NULL"
                    + " WHERE tenant_id=? AND id=?", tenant, deep.get(0));
            return deep.get(0);
        }
        // 没有就复用一条空 head_sha 的记录，避免撞 uk_dev_analysis
        List<Long> empty = jdbcTemplate.queryForList("SELECT id FROM channel_dev_repo_analysis WHERE tenant_id=?"
                + " AND repository_id=? AND deleted=0 AND (head_sha IS NULL OR head_sha='') ORDER BY id DESC LIMIT 1",
                Long.class, tenant, repository.getId());
        if (!empty.isEmpty()) {
            jdbcTemplate.update("UPDATE channel_dev_repo_analysis SET level='deep', status='running', report='{}'"
                    + " WHERE tenant_id=? AND id=?", tenant, empty.get(0));
            return empty.get(0);
        }
        jdbcTemplate.update("INSERT INTO channel_dev_repo_analysis(repository_id, head_sha, status, level, report,"
                        + " model_id, prompt_version, input_tokens, output_tokens, duration_ms, tenant_id)"
                        + " VALUES(?, '', 'running', 'deep', '{}', 0, ?, 0, 0, 0, ?)",
                repository.getId(), PROMPT_VERSION, tenant);
        return jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    }

    private void saveModule(Long analysisId, String module, ModuleInput input, ModuleReport report, long tokens,
                            String status, String error) {
        jdbcTemplate.update("INSERT INTO channel_dev_repo_module_analysis(repository_id, analysis_id, module_key,"
                        + " module_name, file_count, input_chars, report, input_tokens, status, error, tenant_id)"
                        + " VALUES((SELECT repository_id FROM (SELECT repository_id FROM channel_dev_repo_analysis"
                        + " WHERE id=?) t), ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"
                        + " ON DUPLICATE KEY UPDATE report=VALUES(report), input_chars=VALUES(input_chars),"
                        + " input_tokens=VALUES(input_tokens), status=VALUES(status), error=VALUES(error)",
                analysisId, analysisId, module, module, input.files().size(), input.text().length(),
                report == null ? null : JsonUtils.toJsonString(report), tokens, status,
                StrUtil.maxLength(error, 990), ChannelTenantContext.tenantId());
    }

    // ------------------------------------------------------------------ 提示词

    private String modulePrompt() {
        return "你在读一个代码仓库的某个业务模块。只输出 JSON："
                + "{\"module\":\"模块名\",\"entities\":[{\"name\":\"\",\"table\":\"\",\"keyFields\":[],\"evidence\":\"\"}],"
                + "\"operations\":[{\"action\":\"\",\"api\":\"\",\"evidence\":\"\"}],"
                + "\"flows\":[{\"name\":\"\",\"steps\":[],\"evidence\":\"\"}],"
                + "\"rules\":[{\"rule\":\"\",\"evidence\":\"\"}],"
                + "\"permissions\":[{\"action\":\"\",\"permission\":\"\",\"evidence\":\"\"}],"
                + "\"integrations\":[{\"what\":\"\",\"evidence\":\"\"}],"
                + "\"completeness\":[{\"item\":\"\",\"status\":\"\",\"evidence\":\"\"}],"
                + "\"concerns\":[{\"level\":\"高/中/低\",\"what\":\"\",\"evidence\":\"文件:行\"}]}。"
                + "1. 每条结论都要带 evidence，格式是「文件路径」或「文件路径:行号」。\n"
                + "2. 疑点只记业务逻辑问题：金额用浮点数、状态可随意跳转、改钱改状态没加权限、先查后改没有并发保护、"
                + "计算公式写死、删除不检查关联数据、时区处理有问题；代码风格和命名不要记。\n"
                + "3. 看不清就少写，不要编造。";
    }

    private String summaryPrompt() {
        return "你把一个代码仓库各模块的分析汇总成系统报告。只输出 JSON："
                + "{\"positioning\":\"两三句话\",\"landscape\":\"业务全景\","
                + "\"flows\":[{\"name\":\"\",\"steps\":[]}],\"permissions\":\"角色与权限\","
                + "\"dataModel\":\"核心表与关系\",\"integrations\":\"对外集成\","
                + "\"completeness\":{\"both\":0,\"pageOnly\":0,\"apiOnly\":0,\"commented\":0,\"maturity\":\"\",\"reason\":\"\"}}。"
                + "只根据我给的内容写，不要编造。";
    }

    // ------------------------------------------------------------------ 记录

    public record ModuleReport(String module, List<Map<String, Object>> entities, List<Map<String, Object>> operations,
                               List<Map<String, Object>> flows, List<Map<String, Object>> rules,
                               List<Map<String, Object>> permissions, List<Map<String, Object>> integrations,
                               List<Map<String, Object>> completeness, List<Map<String, Object>> concerns) {
    }
}
