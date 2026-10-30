package com.company.sales.module.channel.controller.admin.dev;

import com.company.sales.framework.common.pojo.CommonResult;
import com.company.sales.framework.common.pojo.PageResult;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepositoryDetailRespVO;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepositoryPageReqVO;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRunLogPageReqVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevChangeRequestDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevCommitDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoAnalysisDO;
import com.company.sales.module.channel.controller.admin.dev.vo.DevAttachReqVO;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepoMatchRespVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.service.dev.ChannelDevCommitService;
import com.company.sales.module.channel.service.dev.ChannelDevRepoAnalysisService;
import com.company.sales.module.channel.service.dev.ChannelDevRepoMatchService;
import com.company.sales.module.channel.service.dev.ChannelDevRepositoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.pojo.CommonResult.success;

@Slf4j
@Tag(name = "管理后台 - 代码仓库")
@RestController
@RequestMapping("/channel/dev-repository")
@Validated
public class ChannelDevRepositoryController {

    @Resource
    private ChannelDevRepositoryService repositoryService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevMirrorService mirrorService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevScanService scanService;
    @Resource
    private com.company.sales.module.agent.service.ai.guard.AfvAiGuard aiGuard;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelRepoDeepAgentService deepAgentService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevScopeService scopeService;
    /** 深度分析单独排队，同一时间只跑 1 个 */
    private final java.util.concurrent.ExecutorService deepPool =
            java.util.concurrent.Executors.newSingleThreadExecutor(runnable -> {
                Thread thread = new Thread(runnable, "dev-deep-analysis");
                thread.setDaemon(true);
                return thread;
            });
    @Resource
    private ChannelDevRepoAnalysisService analysisService;
    @Resource
    private ChannelDevRepoMatchService matchService;
    @Resource
    private ChannelDevCommitService commitService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevRunLogService runLogService;
    @Resource
    private com.company.sales.module.channel.service.dev.ChannelDevBrowseService browseService;
    @Resource
    private com.company.sales.module.channel.service.ai.ChannelAgentLlmClient llmClient;

    @GetMapping("/page")
    @Operation(summary = "代码仓库分页")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<PageResult<DevRepositoryDO>> page(@Validated DevRepositoryPageReqVO request) {
        return success(repositoryService.page(request));
    }

    @GetMapping("/counts")
    @Operation(summary = "各匹配状态的仓库数量")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Long>> counts() {
        return success(repositoryService.counts());
    }

    @PostMapping("/sync")
    @Operation(summary = "同步全部仓库：异步执行，立即返回运行记录编号（用 /run-log/get 看进度）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Long> sync() {
        return success(repositoryService.syncCatalogAsync());
    }

    @PostMapping("/backfill-default-branch")
    @Operation(summary = "批量回填默认分支（老仓库的空默认分支）：异步执行，返回运行记录编号")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Long> backfillDefaultBranch() {
        return success(repositoryService.backfillDefaultBranchAsync());
    }

    @GetMapping("/detail")
    @Operation(summary = "仓库详情：分析报告 + 匹配推荐")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<DevRepositoryDetailRespVO> detail(@RequestParam("id") Long id) {
        DevRepositoryDetailRespVO vo = new DevRepositoryDetailRespVO();
        vo.setRepository(repositoryService.get(id));
        vo.setAnalysis(analysisService.latest(id));
        vo.setSuggestions(matchService.suggestions(id));
        vo.setActivity(repositoryService.activity(id));
        vo.setSuggestTrace(repositoryService.suggestTrace(id));
        return success(vo);
    }

    @PostMapping("/analyze")
    @Operation(summary = "分析 / 重新分析这个仓库：只入队立即返回，后台队列处理（前端轮询 analysis-status）")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Boolean> analyze(@RequestParam("id") Long id) {
        analysisService.queueManualAnalysis(id);
        return success(true);
    }

    @GetMapping("/analysis-status")
    @Operation(summary = "分析状态（前端轮询用）")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> analysisStatus(@RequestParam("id") Long id) {
        return success(analysisService.analysisStatus(id));
    }

    @PostMapping("/analyze-pending")
    @Operation(summary = "分析待分析的仓库（后台队列，返回本次分析了几个）")
    @Parameter(name = "limit", description = "本次最多分析几个")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> analyzePending(@RequestParam(value = "limit", defaultValue = "2") Integer limit) {
        return success(analysisService.analyzePending(limit));
    }

    @PostMapping("/suggest")
    @Operation(summary = "重新推荐要匹配的项目（规则 + AI）")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> suggest(@RequestParam("id") Long id) {
        return success(matchService.suggest(id));
    }

    @PostMapping("/confirm")
    @Operation(summary = "确认匹配：把仓库挂到项目（候选是商机就先转项目）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Long> confirm(@RequestParam("id") Long id,
                                     @RequestParam("candidateType") String candidateType,
                                     @RequestParam("candidateId") Long candidateId) {
        return success(matchService.confirm(id, candidateType, candidateId));
    }

    @PostMapping("/mark")
    @Operation(summary = "搁置 / 忽略 / 设为内部项目")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Boolean> mark(@RequestParam("id") Long id, @RequestParam("status") String status,
                                     @RequestParam(value = "internalProjectId", required = false) Long internalProjectId) {
        matchService.mark(id, status, internalProjectId);
        return success(true);
    }

    @GetMapping("/branches")
    @Operation(summary = "分支列表")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<com.company.sales.module.channel.service.dev.CodeupClient.Branch>> branches(
            @RequestParam("id") Long id, @RequestParam(value = "page", defaultValue = "1") Integer page,
            @RequestParam(value = "search", required = false) String search) {
        return success(browseService.branches(id, page, search));
    }

    @GetMapping("/tree")
    @Operation(summary = "一级目录（逐级懒加载）")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:view')")
    public CommonResult<List<com.company.sales.module.channel.service.dev.CodeupClient.TreeEntry>> tree(
            @RequestParam("id") Long id, @RequestParam(value = "ref", required = false) String ref,
            @RequestParam(value = "path", required = false) String path) {
        return success(browseService.tree(id, ref, path));
    }

    @GetMapping("/file")
    @Operation(summary = "文件内容（默认打码）")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:view')")
    public CommonResult<Map<String, Object>> file(@RequestParam("id") Long id,
                                                 @RequestParam(value = "ref", required = false) String ref,
                                                 @RequestParam("path") String path) {
        return success(browseService.file(id, ref, path, false));
    }

    @GetMapping("/file-raw")
    @Operation(summary = "文件未打码原文（需要单独权限，会留事件）")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:secret')")
    public CommonResult<Map<String, Object>> fileRaw(@RequestParam("id") Long id,
                                                    @RequestParam(value = "ref", required = false) String ref,
                                                    @RequestParam("path") String path) {
        return success(browseService.file(id, ref, path, true));
    }

    @GetMapping("/commit-page")
    @Operation(summary = "提交列表（实时分页）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<com.company.sales.module.channel.service.dev.CodeupClient.Commit>> commitPage(
            @RequestParam("id") Long id, @RequestParam(value = "ref", required = false) String ref,
            @RequestParam(value = "since", required = false) String since,
            @RequestParam(value = "until", required = false) String until,
            @RequestParam(value = "page", defaultValue = "1") Integer page) {
        return success(browseService.commitPage(id, ref, since, until, page));
    }

    @GetMapping("/commit")
    @Operation(summary = "提交详情与改动文件")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:view')")
    public CommonResult<Map<String, Object>> commit(@RequestParam("id") Long id, @RequestParam("sha") String sha) {
        return success(browseService.commit(id, sha));
    }

    @GetMapping("/commit-diff")
    @Operation(summary = "单个文件的差异")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:view')")
    public CommonResult<Map<String, Object>> commitDiff(@RequestParam("id") Long id, @RequestParam("sha") String sha,
                                                       @RequestParam("path") String path) {
        return success(browseService.commitDiff(id, sha, path));
    }

    @GetMapping("/run-log/page")
    @Operation(summary = "研发运行记录分页")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<PageResult<com.company.sales.module.channel.dal.dataobject.dev.DevRunLogDO>> runLogPage(
            @Validated DevRunLogPageReqVO request) {
        return success(runLogService.page(request));
    }

    @GetMapping("/run-log/get")
    @Operation(summary = "研发运行记录详情（含子记录与 AI 调用）")
    @Parameter(name = "id", description = "记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> runLogGet(@RequestParam("id") Long id) {
        return success(runLogService.detail(id));
    }

    @GetMapping("/status-bar")
    @Operation(summary = "代码仓库页状态栏：同步/分析/审查/今日用量")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> statusBar() {
        return success(repositoryService.statusBar());
    }

    @PostMapping("/attach")
    @Operation(summary = "手动挂到项目（可多个仓库一起挂；候选是商机就先转项目）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<List<Long>> attach(@RequestBody DevAttachReqVO request) {
        return success(matchService.attach(request.getRepositoryIds(), request.getCandidateType(), request.getCandidateId()));
    }

    @PostMapping("/detach")
    @Operation(summary = "解除仓库与项目的关联")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Boolean> detach(@RequestParam("id") Long id) {
        matchService.detach(id);
        return success(true);
    }

    @PostMapping("/confirm-batch/preview")
    @Operation(summary = "批量确认预览（不写数据）：每行将挂到哪、依据、跳过的原因")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<List<Map<String, Object>>> confirmBatchPreview(@RequestBody List<Long> repositoryIds) {
        return success(matchService.confirmBatchPreview(repositoryIds));
    }

    @GetMapping("/group")
    @Operation(summary = "同组仓库（一套前端+后端）")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<DevRepositoryDO>> group(@RequestParam("id") Long id) {
        return success(repositoryService.groupMembers(id));
    }

    @PostMapping("/confirm-batch")
    @Operation(summary = "批量确认匹配")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> confirmBatch(@RequestBody List<Map<String, Object>> items) {
        return success(matchService.confirmBatch(items));
    }

    @PostMapping("/confirm-top-batch")
    @Operation(summary = "批量确认：优先 AI 选中的（置信度≥0.8），否则规则分≥60 才确认")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<ChannelDevRepoMatchService.BatchConfirmResult> confirmTopBatch(@RequestBody List<Long> repositoryIds) {
        return success(matchService.confirmTopBatch(repositoryIds));
    }

    @PostMapping("/sync-commits")
    @Operation(summary = "同步已匹配仓库的提交与合并请求（轮询）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<ChannelDevCommitService.SyncResult> syncCommits() {
        return success(commitService.syncMatched());
    }

    @GetMapping("/commits")
    @Operation(summary = "仓库的提交")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<DevCommitDO>> commits(@RequestParam("id") Long id,
                                                  @RequestParam(value = "limit", defaultValue = "30") Integer limit) {
        return success(commitService.commits(id, limit));
    }

    @GetMapping("/change-requests")
    @Operation(summary = "仓库的合并请求")
    @Parameter(name = "id", description = "仓库编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<DevChangeRequestDO>> changeRequests(@RequestParam("id") Long id) {
        return success(commitService.changeRequests(id));
    }

    @GetMapping("/internal-projects")
    @Operation(summary = "已有的内部项目（设为内部项目时先选）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<Map<String, Object>>> internalProjects() {
        return success(repositoryService.internalProjects());
    }

    @PostMapping("/deep-analyze")
    @Operation(summary = "深度分析：dryRun=true 只估成本，否则入队执行")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Map<String, Object>> deepAnalyze(@RequestParam("id") Long id,
                                                         @RequestParam(value = "dryRun", defaultValue = "false")
                                                         Boolean dryRun) {
        if (Boolean.TRUE.equals(dryRun)) {
            repositoryService.get(id);
            return success(deepAgentService.estimate(id));
        }
        // 统一走排队状态（重启不丢、不会和全量回填/Job 撞车），入队后立刻踢一下
        return success(deepAgentService.enqueueOne(id));
    }

    @PostMapping("/deep-agent-analyze")
    @Operation(summary = "深度分析（融光智能体版）：发起一组后台运行，由 Job 推进")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Boolean> deepAgentAnalyze(@RequestParam("id") Long id) {
        return success(deepAgentService.start(id));
    }

    @GetMapping("/deep-agent-status")
    @Operation(summary = "深度分析（融光智能体版）进度")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> deepAgentStatus(@RequestParam("id") Long id) {
        return success(deepAgentService.status(id));
    }

    @GetMapping("/deep-agent-runs")
    @Operation(summary = "深度分析（融光智能体版）各段运行：AI 是怎么分析的")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<java.util.List<Map<String, Object>>> deepAgentRuns(@RequestParam("id") Long id) {
        // 先过一遍仓库权限，避免拿别人的仓库编号探运行
        repositoryService.get(id);
        return success(deepAgentService.runs(id));
    }

    @GetMapping("/ai-calls")
    @Operation(summary = "AI 调用流水（每次调用都记，不管成败）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> aiCalls(@RequestParam(value = "caller", required = false) String caller,
                                                     @RequestParam(value = "status", required = false) String status,
                                                     @RequestParam(value = "pageNo", defaultValue = "1") Integer pageNo,
                                                     @RequestParam(value = "pageSize", defaultValue = "20") Integer pageSize) {
        Map<String, Object> result = aiGuard.page(caller, status, null, null, pageNo, pageSize);
        result.putAll(aiGuard.summary());
        return success(result);
    }

    @GetMapping("/ai-current-model")
    @Operation(summary = "当前在用的对话模型名（读「供应商与模型」页面配置，没配返回空）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<String> aiCurrentModel() {
        return success(llmClient.currentModelName());
    }

    @PostMapping("/ai-breaker/resume")
    @Operation(summary = "恢复熔断（充值或换密钥后）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Boolean> resumeBreaker(@RequestParam("modelId") Long modelId) {
        aiGuard.resume(modelId);
        return success(true);
    }

    @PostMapping("/batch-confirm")
    @Operation(summary = "批量确认：一次提交写一条汇总日志")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    @SuppressWarnings("unchecked")
    public CommonResult<Map<String, Object>> batchConfirm(@RequestBody Map<String, Object> body) {
        List<Map<String, Object>> items = (List<Map<String, Object>>) body.getOrDefault("items", List.of());
        return success(matchService.batchConfirm(items));
    }

    @PostMapping("/analyze-all")
    @Operation(summary = "批量分析：所有未分析/分析失败的仓库一次性入队并立刻跑")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> analyzeAll() {
        return success(analysisService.queueAllManual());
    }

    @GetMapping("/analyze-all")
    @Operation(summary = "批量分析进度")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> analyzeAllProgress() {
        return success(analysisService.analyzeAllProgress());
    }

    @PostMapping("/deep-analyze-all")
    @Operation(summary = "全量回填：把所有还没深度分析的仓库排进队列（按研发设置的并发跑）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Map<String, Object>> deepAnalyzeAll() {
        return success(deepAgentService.enqueueAll());
    }

    @GetMapping("/deep-analyze-all")
    @Operation(summary = "全量回填进度")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> deepBackfillProgress() {
        return success(deepAgentService.queueProgress());
    }

    @PostMapping("/deep-queue/pause")
    @Operation(summary = "暂停深度分析队列")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Integer> pauseDeepQueue() {
        return success(deepAgentService.pauseQueue());
    }

    @PostMapping("/deep-queue/resume")
    @Operation(summary = "继续深度分析队列")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Integer> resumeDeepQueue() {
        return success(deepAgentService.resumeQueue());
    }

    @PostMapping("/deep-queue/cancel")
    @Operation(summary = "取消深度分析队列")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Integer> cancelDeepQueue() {
        return success(deepAgentService.cancelQueue());
    }

    @GetMapping("/deep-report")
    @Operation(summary = "深度报告：模块 + 系统报告 + 疑点")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> deepReport(@RequestParam("id") Long id) {
        return success(deepAgentService.report(id));
    }

    @PostMapping("/concern/handle")
    @Operation(summary = "处理疑点：确认是问题 / 不是问题")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Boolean> handleConcern(@RequestParam("concernId") Long concernId,
                                               @RequestParam("status") String status,
                                               @RequestParam(value = "feedback", required = false) String feedback) {
        deepAgentService.handleConcern(concernId, status, feedback);
        return success(true);
    }

    @GetMapping("/scope-check")
    @Operation(summary = "对照合同范围：某个项目的逐条结果与汇总")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> scopeCheck(@RequestParam("projectId") Long projectId) {
        return success(scopeService.report(projectId));
    }

    @PostMapping("/scope-check")
    @Operation(summary = "跑一次对照合同范围")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Integer> runScopeCheck(@RequestParam("projectId") Long projectId) {
        return success(scopeService.run(projectId));
    }

    @PostMapping("/scan")
    @Operation(summary = "仓库侦察（纯程序扫硬事实：模块/接口/实体/权限/工程信号）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:update')")
    public CommonResult<Map<String, Object>> scan(@RequestParam("id") Long id) {
        return success(scanService.runScan(repositoryService.get(id)));
    }

    @GetMapping("/mirror-status")
    @Operation(summary = "本地代码副本：占用、个数、最大的 10 个、失败的仓库")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> mirrorStatus() {
        return success(mirrorService.status());
    }

    @PostMapping("/mirror/clone")
    @Operation(summary = "重新克隆本地副本（管理员）")
    @PreAuthorize("@ss.hasPermission('channel:dev-setting:update')")
    public CommonResult<Boolean> mirrorClone(@RequestParam("id") Long id) {
        mirrorService.clone(repositoryService.get(id));
        return success(true);
    }

    @GetMapping("/ai-input")
    @Operation(summary = "发给模型的完整输入（已打码）；需要源码查看权限")
    @PreAuthorize("@ss.hasPermission('channel:dev-code:view')")
    public CommonResult<Map<String, Object>> aiInput(@RequestParam("aiRunId") Long aiRunId) {
        return success(repositoryService.aiInput(aiRunId));
    }

    @GetMapping("/candidate-search")
    @Operation(summary = "候选搜索：项目 + 赢单商机（手动挂 / 换一个）")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<Map<String, Object>>> candidateSearch(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(matchService.candidateSearch(keyword));
    }

    @GetMapping("/suggested-for")
    @Operation(summary = "挂仓库弹窗顶部：推荐里候选是这个商机或其项目的仓库")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<Map<String, Object>>> suggestedFor(@RequestParam("opportunityId") Long opportunityId) {
        return success(repositoryService.suggestedFor(opportunityId));
    }

    @GetMapping("/by-opportunity")
    @Operation(summary = "商机下项目已挂的仓库（商机详情「研发」页签）")
    @Parameter(name = "opportunityId", description = "商机编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<DevRepositoryDO>> byOpportunity(@RequestParam("opportunityId") Long opportunityId) {
        return success(repositoryService.byOpportunity(opportunityId));
    }

    @GetMapping("/opportunity-dev")
    @Operation(summary = "商机研发页签：仓库分组 + 汇总 + 跨仓库最近提交 + 待处理问题")
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<Map<String, Object>> opportunityDev(@RequestParam("opportunityId") Long opportunityId) {
        return success(repositoryService.opportunityDev(opportunityId));
    }

    @GetMapping("/by-project")
    @Operation(summary = "项目已挂的仓库（项目「研发」页签）")
    @Parameter(name = "projectId", description = "项目编号", required = true)
    @PreAuthorize("@ss.hasPermission('channel:project-dev:query')")
    public CommonResult<List<DevRepositoryDO>> byProject(@RequestParam("projectId") Long projectId) {
        return success(repositoryService.byProject(projectId));
    }

}
