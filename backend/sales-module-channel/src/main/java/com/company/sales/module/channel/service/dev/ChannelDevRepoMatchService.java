package com.company.sales.module.channel.service.dev;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.framework.common.util.string.StrUtils;
import com.company.sales.framework.mybatis.core.query.LambdaQueryWrapperX;
import com.company.sales.module.channel.controller.admin.dev.vo.DevRepoMatchRespVO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoAnalysisDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepoMatchDO;
import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.dataobject.project.ProjectDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepoAnalysisMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevRepoMatchMapper;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import com.company.sales.module.channel.dal.mysql.project.ProjectMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.agent.service.ai.guard.AfvAiGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.ai.ChannelAgentLlmClient;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.service.amount.ChannelAmountSql.EFFECTIVE_AMOUNT;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 仓库匹配：规则分先粗筛前 20 个候选，再交 AI 判定；结果全部需人工确认。
 *
 * <p>候选 = 所有项目 + 「公司签约但还没有项目」的商机（确认后自动转项目再挂仓库）。
 */
@Slf4j
@Service
public class ChannelDevRepoMatchService {

    /** 交给 AI 的候选数 */
    private static final int CANDIDATE_LIMIT = 20;
    /** 批量确认：AI 置信度门槛 */
    private static final BigDecimal AI_BATCH_MIN_CONFIDENCE = new BigDecimal("0.8");
    /** 批量确认：没有 AI 判定时，规则分门槛（调高避免几分弱匹配被误确认） */
    private static final BigDecimal RULE_BATCH_MIN_SCORE = new BigDecimal("60");
    @Resource private DevRepositoryMapper repositoryMapper;
    @Resource private DevRepoMatchMapper matchMapper;
    @Resource private DevRepoAnalysisMapper analysisMapper;
    @Resource private ProjectMapper projectMapper;
    @Resource private ChannelAgentLlmClient llmClient;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource @org.springframework.context.annotation.Lazy private ChannelDeliveryService deliveryService;
    @Resource private ChannelDevRepoGroupService groupService;
    @Resource private DevAiRunRecorder aiRunRecorder;
    @Resource private ChannelDevSettingService settingService;
    @Resource private ChannelDevRunLogService runLogService;
    @Resource private JdbcTemplate jdbcTemplate;

    /** 一个候选（项目或商机） */
    public record Candidate(String type, Long id, String name, String customer, String channel,
                            BigDecimal amount, String signedDate, String progress) {
    }

    /** AI 判定结果 */
    public record Judgement(String candidateType, Long candidateId, Double confidence, String reason,
                            List<Map<String, Object>> others) {
    }

    /** 重新推荐（规则 + AI），返回落库的推荐条数；调模型不放在事务里 */
    public int suggest(Long repositoryId) {
        return suggest(repositoryId, null);
    }

    public int suggest(Long repositoryId, Long triggerRunId) {
        businessGuard.requirePermission("channel:project-dev:update");
        return suggestInternal(repositoryId, triggerRunId);
    }

    /** 定时任务用：不校验接口权限（分析完成后自动推荐走这里） */
    public int suggestAsSystem(Long repositoryId) {
        return suggestAsSystem(repositoryId, null);
    }

    /** 由分析触发的推荐：带上触发记录编号，方便从分析跳到推荐 */
    public int suggestAsSystem(Long repositoryId, Long triggerRunId) {
        return suggestInternal(repositoryId, triggerRunId);
    }

    private int suggestInternal(Long repositoryId, Long triggerRunId) {
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        List<Candidate> candidates = candidates();
        // 客户线索查一次就够，不要每个候选都查库
        DevRepoAnalysisDO analysis = analysisMapper.selectLatest(repositoryId);
        String customerHints = analysis == null ? null : analysis.getCustomerHints();
        // 同组已挂的项目一次算出来（注意：商机编号和项目编号是两套序号，只有项目候选才比）
        Map<Long, String> groupAttached = groupService.attachedProjectsByRepository()
                .getOrDefault(repositoryId, Map.of());
        List<Scored> scored = new ArrayList<>();
        for (Candidate candidate : candidates) {
            String attachedMember = "project".equals(candidate.type()) && candidate.id() != null
                    ? groupAttached.get(candidate.id()) : null;
            RuleResult rule = ruleScore(repository, candidate, customerHints, attachedMember);
            scored.add(new Scored(candidate, rule.score(), attachedMember, rule.hits(), rule.breakdown()));
        }
        scored.sort(Comparator.comparing(Scored::score).reversed());
        // 流程条要的是截断前的真实数字
        int scoredAll = scored.size();
        long zeroScore = scored.stream().filter((item) -> item.score() == null
                || item.score().compareTo(java.math.BigDecimal.ZERO) <= 0).count();
        String ruleTopKey = scored.isEmpty() ? null : scored.get(0).candidate().type() + "#" + scored.get(0).candidate().id();
        if (scored.size() > CANDIDATE_LIMIT) {
            scored = new ArrayList<>(scored.subList(0, CANDIDATE_LIMIT));
        }
        // 记录在 AI 判定之前就开，判定这一步也在记录里
        long suggestStart = System.currentTimeMillis();
        Long suggestRun = runLogService.start("suggest", "auto", repositoryId, null, 0);
        if (triggerRunId != null) {
            runLogService.linkTrigger(suggestRun, triggerRunId);
        }
        try {
        // 始终把规则分最高的 20 个交给 AI：名字对不上时恰恰需要 AI 按语义判断
        JudgeOutcome outcome = judge(repository, scored);
        Judgement judgement = outcome.judgement();
        // 重推：先清掉还没确认的旧推荐，保留已确认的
        for (DevRepoMatchDO old : matchMapper.selectByRepository(repositoryId)) {
            if (!"confirmed".equals(old.getStatus())) {
                jdbcTemplate.update("DELETE FROM channel_dev_repo_match WHERE tenant_id=? AND id=?",
                        ChannelTenantContext.tenantId(), old.getId());
            }
        }
        int saved = 0;
        for (Scored item : scored) {
            // 已确认过的推荐不动
            DevRepoMatchDO exists = matchMapper.selectOne(repositoryId, item.candidate().type(), item.candidate().id());
            if (exists != null && "confirmed".equals(exists.getStatus())) {
                continue;
            }
            boolean picked = judgement != null && judgement.candidateId() != null
                    && judgement.candidateType() != null
                    && judgement.candidateType().equals(item.candidate().type())
                    && judgement.candidateId().equals(item.candidate().id());
            matchMapper.insert(DevRepoMatchDO.builder()
                    .repositoryId(repositoryId).candidateType(item.candidate().type()).candidateId(item.candidate().id())
                    .ruleScore(item.score())
                    .aiConfidence(picked && judgement.confidence() != null ? BigDecimal.valueOf(judgement.confidence()) : null)
                    .aiVerdict(picked ? "picked"
                            : judgement != null && othersReason(judgement, item.candidate()) != null ? "rejected" : null)
                    .reason(picked ? StrUtil.maxLength(judgement.reason(), 1000)
                            : judgement == null ? null : othersReason(judgement, item.candidate()))
                    .ruleDetail(JsonUtils.toJsonString(Map.of("hits", item.hits() == null ? List.of() : item.hits(),
                            "breakdown", item.breakdown() == null ? List.of() : item.breakdown(),
                            "name", item.candidate().name(),
                            "customer", StrUtil.blankToDefault(item.candidate().customer(), ""),
                            "channel", StrUtil.blankToDefault(item.candidate().channel(), ""))))
                    .status("suggested").build());
            saved++;
        }
        // 记下「AI 已判定」：判定为「都不是」时也算，批量确认才不会退回按规则分挂错项目
        DevRepositoryDO update = DevRepositoryDO.builder().id(repositoryId).aiJudged(judgement != null)
                .aiJudgeReason(judgement == null ? null : StrUtil.maxLength(judgement.reason(), 1000)).build();
        // 只有「待分析 / 待匹配」才改成「待匹配」；已匹配、已忽略、已搁置、内部项目一律不动，
        // 否则对已匹配的仓库点「重新推荐」会把它打回待匹配、掉出提交同步与审查
        if (List.of("unanalyzed", "pending").contains(repository.getMatchStatus())) {
            update.setMatchStatus("pending");
        }
        repositoryMapper.updateById(update);
        String pickedName = judgement != null && judgement.candidateId() != null
                ? candidateName(judgement.candidateType(), judgement.candidateId())
                : null;
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("pool", Map.of("project", candidates.stream().filter((c) -> "project".equals(c.type())).count(),
                "opportunity", candidates.stream().filter((c) -> "opportunity".equals(c.type())).count()));
        detail.put("scored", scoredAll);
        detail.put("sentToAi", Math.min(scoredAll, CANDIDATE_LIMIT));
        detail.put("zeroScore", zeroScore);
        // AI 判定结果写清楚：「都不对」和「没判定」要分得出来
        Map<String, Object> aiTrace = new LinkedHashMap<>();
        aiTrace.put("verdict", judgement == null ? "skipped"
                : judgement.candidateId() == null ? "none" : "picked");
        aiTrace.put("reason", judgement == null ? "今日额度已用完，没让 AI 判定"
                : StrUtil.blankToDefault(judgement.reason(), judgement.candidateId() == null
                        ? "AI 认为候选都不对" : ""));
        if (judgement != null && judgement.candidateId() != null) {
            aiTrace.put("picked", Map.of("type", String.valueOf(judgement.candidateType()),
                    "id", String.valueOf(judgement.candidateId())));
            aiTrace.put("confidence", judgement.confidence() == null ? 0 : judgement.confidence());
            // 和规则第一名比，而不是「在不在前 20 里」
            aiTrace.put("agreesWithRuleTop",
                    (judgement.candidateType() + "#" + judgement.candidateId()).equals(ruleTopKey));
        }
        detail.put("ai", aiTrace);
        detail.put("autoConfirmable", pickBatchTarget(repositoryId, repository) != null);
        detail.put("autoConfirmRule", "AI ≥ 80% 或规则 ≥ 60（AI 判「都不对」时需逐个看）");
        runLogService.finish(suggestRun, "success",
                "推荐 " + saved + " 个候选" + (pickedName != null ? "，AI 选中「" + pickedName + "」"
                        : judgement == null ? "（未做 AI 判定）" : "（AI 认为都不对）"),
                detail, null, outcome.aiRunId() == null ? null : List.of(outcome.aiRunId()),
                outcome.inputTokens(), outcome.outputTokens(), suggestStart);
        return saved;
        } catch (RuntimeException error) {
            // 中途出错不能让记录一直停在「进行中」
            runLogService.finish(suggestRun, "failed", "推荐失败", null,
                    StrUtil.maxLength(error.getMessage(), 990), null, 0, 0, suggestStart);
            throw error;
        }
    }

    /** AI 对这个未选中候选的一句话看法（others 里按类型+编号匹配） */
    private static String othersReason(Judgement judgement, Candidate candidate) {
        if (judgement.others() == null) {
            return null;
        }
        for (Map<String, Object> item : judgement.others()) {
            if (String.valueOf(item.get("candidateType")).equals(candidate.type())
                    && String.valueOf(item.get("candidateId")).equals(String.valueOf(candidate.id()))) {
                return StrUtil.maxLength(String.valueOf(item.get("reason")), 1000);
            }
        }
        return null;
    }

    /** 按候选类型只查对应的那张表：项目和商机编号会撞，混查会显示成另一个的名字 */
    private String candidateName(String candidateType, Long candidateId) {
        String table = "project".equals(candidateType) ? "channel_project"
                : "opportunity".equals(candidateType) ? "channel_opportunity" : null;
        if (table == null) {
            return String.valueOf(candidateId);
        }
        return jdbcTemplate.queryForList("SELECT name FROM " + table + " WHERE tenant_id=? AND id=? AND deleted=0",
                String.class, ChannelTenantContext.tenantId(), candidateId).stream().findFirst()
                .orElse(String.valueOf(candidateId));
    }

    /**
     * 新建项目后，对「待匹配」的仓库重跑一遍**仅规则**推荐（不调模型），把新项目补进候选。
     * 每次最多处理 200 个仓库，避免一次性扫太多。
     */
    public int resuggestPendingRuleOnly() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT id FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND match_status='pending' AND remote_deleted=b'0'"
                + " ORDER BY last_activity_at DESC LIMIT 200", ChannelTenantContext.tenantId());
        if (rows.isEmpty()) {
            return 0;
        }
        List<Candidate> candidates = candidates();
        Map<Long, Map<Long, String>> groupAttached = groupService.attachedProjectsByRepository();
        int added = 0;
        for (Map<String, Object> row : rows) {
            Long repositoryId = ((Number) row.get("id")).longValue();
            DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
            if (repository == null) {
                continue;
            }
            DevRepoAnalysisDO analysis = analysisMapper.selectLatest(repositoryId);
            String hints = analysis == null ? null : analysis.getCustomerHints();
            // 只保留规则分最高的 20 条，避免推荐表越堆越多
            Map<Long, String> attached = groupAttached.getOrDefault(repositoryId, Map.of());
            List<Scored> scored = new ArrayList<>();
            for (Candidate candidate : candidates) {
                String member = "project".equals(candidate.type()) && candidate.id() != null
                        ? attached.get(candidate.id()) : null;
                RuleResult rule = ruleScore(repository, candidate, hints, member);
                BigDecimal score = rule.score();
                if (score.signum() > 0) {
                    scored.add(new Scored(candidate, score, member, rule.hits(), rule.breakdown()));
                }
            }
            scored.sort(Comparator.comparing(Scored::score).reversed());
            if (scored.size() > CANDIDATE_LIMIT) {
                scored = new ArrayList<>(scored.subList(0, CANDIDATE_LIMIT));
            }
            for (Scored item : scored) {
                Candidate candidate = item.candidate();
                if (matchMapper.selectOne(repositoryId, candidate.type(), candidate.id()) != null) {
                    continue;
                }
                matchMapper.insert(DevRepoMatchDO.builder().repositoryId(repositoryId).candidateType(candidate.type())
                        .candidateId(candidate.id()).ruleScore(item.score()).status("suggested")
                        .ruleDetail(JsonUtils.toJsonString(Map.of("hits", item.hits(),
                                "breakdown", item.breakdown(), "name", candidate.name(),
                                "customer", StrUtil.blankToDefault(candidate.customer(), ""),
                                "channel", StrUtil.blankToDefault(candidate.channel(), "")))).build());
                added++;
            }
        }
        return added;
    }

    /** 批量确认结果 */
    public record BatchConfirmResult(int confirmed, int skipped) {
    }

    /**
     * 批量确认：优先用 AI 选中的那条（置信度 ≥ 0.8）；没有 AI 判定时，规则分 ≥ 60 才确认。
     * 其余跳过，交给用户逐个看，避免按「名字最像」把仓库挂错项目。
     */
    @Transactional(rollbackFor = Exception.class)
    public BatchConfirmResult confirmTopBatch(List<Long> repositoryIds) {
        businessGuard.requirePermission("channel:project-dev:update");
        int confirmed = 0;
        int skipped = 0;
        for (Long repositoryId : repositoryIds == null ? List.<Long>of() : repositoryIds) {
            DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
            DevRepoMatchDO target = pickBatchTarget(repositoryId, repository);
            if (target == null) {
                skipped++;
                continue;
            }
            confirm(repositoryId, target.getCandidateType(), target.getCandidateId());
            confirmed++;
        }
        return new BatchConfirmResult(confirmed, skipped);
    }

    /** 批量确认：逐条走 confirm */
    @Transactional(rollbackFor = Exception.class)
    public int confirmBatch(List<Map<String, Object>> items) {
        businessGuard.requirePermission("channel:project-dev:update");
        int done = 0;
        for (Map<String, Object> item : items) {
            Long repositoryId = item.get("repositoryId") == null ? null : ((Number) item.get("repositoryId")).longValue();
            Long candidateId = item.get("candidateId") == null ? null : ((Number) item.get("candidateId")).longValue();
            String candidateType = String.valueOf(item.get("candidateType"));
            if (repositoryId == null || candidateId == null) {
                continue;
            }
            confirm(repositoryId, candidateType, candidateId);
            done++;
        }
        return done;
    }

    /** 人工确认：挂到项目；候选是商机就先转项目 */
    @Transactional(rollbackFor = Exception.class)
    public Long confirm(Long repositoryId, String candidateType, Long candidateId) {
        businessGuard.requirePermission("channel:project-dev:update");
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        Long projectId;
        Long opportunityId = null;
        if ("opportunity".equals(candidateType)) {
            // 先找这个商机已有的项目：有就直接挂，不要顺手新建一个交付项目
            List<ProjectDO> existing = projectMapper.selectList(new LambdaQueryWrapperX<ProjectDO>()
                    .eq(ProjectDO::getOpportunityId, candidateId).orderByAsc(ProjectDO::getId).last("LIMIT 1"));
            if (!existing.isEmpty()) {
                projectId = existing.get(0).getId();
            } else {
                // 没有项目：只有赢单才能挂（原来直接 convertOpportunity，方案/谈判阶段也会建项目，且要求建项目权限）
                List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT stage FROM channel_opportunity"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", candidateId, ChannelTenantContext.tenantId());
                if (rows.isEmpty() || !"won".equals(String.valueOf(rows.get(0).get("stage")))) {
                    throw new com.company.sales.framework.common.exception.ServiceException(
                            com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_STATE.getCode(),
                            "商机还没赢单，不能挂仓库");
                }
                projectId = deliveryService.convertOpportunity(candidateId);
            }
            opportunityId = candidateId;
        } else if ("project".equals(candidateType)) {
            ProjectDO project = projectMapper.selectById(candidateId);
            if (project == null) {
                throw exception(INVALID_REFERENCE);
            }
            projectId = project.getId();
            opportunityId = project.getOpportunityId();
        } else {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.lockProjectForDelivery(projectId);
        DevRepositoryDO update = DevRepositoryDO.builder().id(repositoryId).projectId(projectId)
                .matchStatus(Boolean.TRUE.equals(projectMapper.selectById(projectId).getInternal()) ? "internal" : "matched")
                .build();
        if (opportunityId != null) {
            update.setOpportunityId(opportunityId);
        }
        repositoryMapper.updateById(update);
        Long attachRun = runLogService.start("attach", "manual", repositoryId, null, 0);
        long attachStart = System.currentTimeMillis();
        String projectName = jdbcTemplate.queryForList("SELECT name FROM channel_project WHERE tenant_id=? AND id=?",
                String.class, ChannelTenantContext.tenantId(), projectId).stream().findFirst().orElse(String.valueOf(projectId));
        runLogService.finish(attachRun, "success",
                "把「" + StrUtil.blankToDefault(repository.getName(), "") + "」挂到项目「" + projectName + "」", attachStart);
        businessGuard.record(opportunityId, "dev_repository", repositoryId, "attach_project", null,
                Map.of("repositoryName", StrUtil.blankToDefault(repository.getName(), ""), "projectId", projectId),
                "仓库挂到项目");
        DevRepoMatchDO match = matchMapper.selectOne(repositoryId, candidateType, candidateId);
        if (match != null) {
            matchMapper.updateById(DevRepoMatchDO.builder().id(match.getId()).status("confirmed")
                    .confirmedBy(businessGuard.actor()).confirmedTime(LocalDateTime.now()).build());
        }
        return projectId;
    }

    /** 搁置 / 忽略 / 设为内部项目 */
    @Transactional(rollbackFor = Exception.class)
    public void mark(Long repositoryId, String status, Long internalProjectId) {
        businessGuard.requirePermission("channel:project-dev:update");
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null) {
            throw exception(INVALID_REFERENCE);
        }
        // pending 用于「恢复」（已搁置/已忽略 → 待匹配）
        if (!List.of("shelved", "ignored", "unanalyzed", "internal", "pending").contains(status)) {
            throw exception(INVALID_REFERENCE);
        }
        DevRepositoryDO update = DevRepositoryDO.builder().id(repositoryId).matchStatus(status).build();
        if ("internal".equals(status)) {
            // 内部项目必须挂到一个具体的内部项目上
            if (internalProjectId == null) {
                throw exception(INVALID_REFERENCE);
            }
            ProjectDO project = projectMapper.selectById(internalProjectId);
            if (project == null || !Boolean.TRUE.equals(project.getInternal())) {
                throw exception(INVALID_REFERENCE);
            }
            update.setProjectId(internalProjectId);
            update.setOpportunityId(project.getOpportunityId());
        }
        if ("pending".equals(status)) {
            update.setProjectId(null);
        }
        repositoryMapper.updateById(update);
        // 研发日志：搁置 / 忽略 / 恢复 / 设为内部项目
        String action = "pending".equals(status) ? "restore"
                : "internal".equals(status) ? "set_internal"
                : "shelved".equals(status) ? "shelve" : "ignore";
        ChannelDevRunLogService.DevLog log = runLogService.op(action)
                .target("repository", repositoryId, repository.getName())
                .change(repository.getName(), "状态", matchStatusLabel(repository.getMatchStatus()),
                        matchStatusLabel(status));
        if ("internal".equals(status) && internalProjectId != null) {
            List<String> name = jdbcTemplate.queryForList("SELECT name FROM channel_project WHERE tenant_id=? AND id=?",
                    String.class, ChannelTenantContext.tenantId(), internalProjectId);
            log.content("内部项目", name.isEmpty() ? String.valueOf(internalProjectId) : name.get(0));
            log.target("project", internalProjectId, name.isEmpty() ? null : name.get(0));
        }
        log.success(matchStatusLabel(status) + "「" + StrUtil.blankToDefault(repository.getName(), "") + "」");
    }

    /** 匹配状态中文 */
    static String matchStatusLabel(String status) {
        return switch (StrUtil.blankToDefault(status, "")) {
            case "unanalyzed" -> "待分析";
            case "pending" -> "待确认";
            case "matched" -> "已挂项目";
            case "shelved" -> "已搁置";
            case "ignored" -> "已忽略";
            case "internal" -> "内部项目";
            default -> status;
        };
    }

    /** 推荐列表：带候选名称、客户、渠道、阶段、金额、签约日、已挂仓库；AI 选中的置顶 */
    public List<DevRepoMatchRespVO> suggestions(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:query");
        Map<String, Candidate> byKey = new HashMap<>();
        for (Candidate candidate : candidates()) {
            byKey.put(candidate.type() + "#" + candidate.id(), candidate);
        }
        // 批量目标只算一次（原来每条推荐都要查 3~4 次仓库、算两遍）
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        boolean aiJudged = repository != null && Boolean.TRUE.equals(repository.getAiJudged());
        DevRepoMatchDO batchTarget = pickBatchTarget(repositoryId, repository);
        String batchKey = batchTarget == null ? null
                : batchTarget.getCandidateType() + "#" + batchTarget.getCandidateId();
        List<DevRepoMatchRespVO> result = new ArrayList<>();
        for (DevRepoMatchDO match : matchMapper.selectByRepository(repositoryId)) {
            Candidate candidate = byKey.get(match.getCandidateType() + "#" + match.getCandidateId());
            DevRepoMatchRespVO vo = new DevRepoMatchRespVO();
            vo.setId(match.getId());
            vo.setRepositoryId(repositoryId);
            vo.setCandidateType(match.getCandidateType());
            vo.setCandidateId(match.getCandidateId());
            vo.setRuleScore(match.getRuleScore());
            vo.setAiConfidence(match.getAiConfidence());
            vo.setReason(match.getReason());
            vo.setAiPicked(match.getAiConfidence() != null);
            vo.setConfirmed("confirmed".equals(match.getStatus()));
            if (candidate != null) {
                vo.setCandidateName(candidate.name());
                vo.setCustomer(candidate.customer());
                vo.setChannel(candidate.channel());
                vo.setStage(candidate.progress());
                vo.setAmount(candidate.amount());
                vo.setSignedDate(StrUtil.isBlank(candidate.signedDate()) ? null
                        : LocalDate.parse(candidate.signedDate().substring(0, 10)));
            }
            vo.setHits(hitsOf(match.getRuleDetail()));
            Map<String, Object> detail = parseDetail(match.getRuleDetail());
            vo.setBreakdown(detail == null ? List.of() : (List<Map<String, Object>>) detail.getOrDefault("breakdown", List.of()));
            // 编号会撞：必须类型 + 编号一起比
            vo.setAutoConfirmable(batchKey != null
                    && batchKey.equals(match.getCandidateType() + "#" + match.getCandidateId()));
            vo.setAutoConfirmReason(autoConfirmReason(match, aiJudged));
            vo.setAiVerdict(match.getAiVerdict());
            vo.setAttachedRepos(attachedRepos(match.getCandidateType(), match.getCandidateId()));
            result.add(vo);
        }
        // AI 选中的置顶，其余按规则分
        result.sort(Comparator.comparing(DevRepoMatchRespVO::getAiPicked, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(DevRepoMatchRespVO::getRuleScore, Comparator.nullsLast(Comparator.reverseOrder())));
        return result;
    }

    /**
     * 能不能批量确认：和实际批量确认用同一套规则（pickBatchTarget）。
     * AI 判过「都不对」时，即便规则分高也要逐个看。
     */
    static String autoConfirmReason(DevRepoMatchDO match, boolean aiJudged) {
        if (aiJudged) {
            if (match.getAiConfidence() != null) {
                return "AI " + match.getAiConfidence().multiply(java.math.BigDecimal.valueOf(100)).intValue()
                        + "% ≥ 80%，可批量确认";
            }
            return "AI 认为候选都不对，需要逐个看";
        }
        return "AI 没判定，规则 " + (match.getRuleScore() == null ? "—" : match.getRuleScore().intValue())
                + (match.getRuleScore() != null && match.getRuleScore().compareTo(RULE_BATCH_MIN_SCORE) >= 0
                        ? " ≥ 60，可批量确认" : " < 60，需要逐个看");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> parseDetail(String detail) {
        if (StrUtil.isBlank(detail)) {
            return null;
        }
        try {
            return JsonUtils.parseObject(detail, Map.class);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 从 rule_detail 里取依据标签 */
    private List<String> hitsOf(String ruleDetail) {
        if (StrUtil.isBlank(ruleDetail)) {
            return List.of();
        }
        try {
            Map<String, Object> map = JsonUtils.parseObject(ruleDetail, Map.class);
            Object hits = map == null ? null : map.get("hits");
            if (hits instanceof List<?> list) {
                List<String> result = new ArrayList<>();
                for (Object item : list) {
                    result.add(String.valueOf(item));
                }
                return result;
            }
        } catch (RuntimeException error) {
            log.warn("[hitsOf][解析 rule_detail 失败：{}]", error.getMessage());
        }
        return List.of();
    }

    /** 候选搜索：项目 + 赢单商机合并（手动挂 / 换一个用）；只返回能直接挂的（赢单商机或已有项目） */
    public List<Map<String, Object>> candidateSearch(String keyword) {
        businessGuard.requirePermission("channel:project-dev:query");
        List<Map<String, Object>> result = new ArrayList<>();
        String like = "%" + StrUtil.blankToDefault(keyword, "") + "%";
        for (Candidate candidate : candidates()) {
            if (StrUtil.isNotBlank(keyword)
                    && !StrUtil.contains(StrUtil.blankToDefault(candidate.name(), ""), keyword)
                    && !StrUtil.contains(StrUtil.blankToDefault(candidate.customer(), ""), keyword)
                    && !StrUtil.contains(StrUtil.blankToDefault(candidate.channel(), ""), keyword)) {
                continue;
            }
            Map<String, Object> row = new java.util.LinkedHashMap<>();
            row.put("candidateType", candidate.type());
            row.put("candidateId", candidate.id());
            row.put("candidateName", candidate.name());
            row.put("customer", candidate.customer());
            row.put("channel", candidate.channel());
            row.put("stage", candidate.progress());
            row.put("amount", candidate.amount());
            row.put("signedDate", candidate.signedDate());
            result.add(row);
            if (result.size() >= 50) {
                break;
            }
        }
        return result;
    }

    /** 这个候选已挂的仓库（如「已挂 1 个：xxx-web」） */
    private String attachedRepos(String candidateType, Long candidateId) {
        if (!"project".equals(candidateType)) {
            return null;
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT name FROM channel_dev_repository"
                + " WHERE tenant_id=? AND deleted=0 AND project_id=? ORDER BY id LIMIT 5",
                ChannelTenantContext.tenantId(), candidateId);
        if (rows.isEmpty()) {
            return null;
        }
        List<String> names = rows.stream().map(row -> String.valueOf(row.get("name"))).toList();
        return "已挂 " + names.size() + " 个：" + String.join("、", names);
    }

    /** 手动挂：可一次传多个仓库（同组一起挂）；候选是商机就先转项目 */
    @Transactional(rollbackFor = Exception.class)
    public List<Long> attach(List<Long> repositoryIds, String candidateType, Long candidateId) {
        businessGuard.requirePermission("channel:project-dev:update");
        if (repositoryIds == null || repositoryIds.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        List<Long> projectIds = new ArrayList<>();
        String targetName = candidateName(candidateType, candidateId);
        for (Long repositoryId : repositoryIds) {
            projectIds.add(confirm(repositoryId, candidateType, candidateId));
        }
        // 研发日志：谁把哪些仓库挂到了哪个项目
        ChannelDevRunLogService.DevLog log = runLogService.op("attach")
                .content("目标", targetName)
                .content("一起挂", repositoryIds.size() + " 个仓库");
        for (Long repositoryId : repositoryIds) {
            DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
            log.target("repository", repositoryId, repository == null ? null : repository.getName());
            log.change(repository == null ? String.valueOf(repositoryId) : repository.getName(), "状态",
                    "待确认", "已挂项目");
        }
        log.target("project", projectIds.isEmpty() ? null : projectIds.get(0), targetName);
        log.success("挂上 " + repositoryIds.size() + " 个仓库 → " + targetName);
        return projectIds;
    }

    /** 批量确认：一次提交写一条汇总日志（勾选 N 个、成功 N、失败名单） */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> batchConfirm(List<Map<String, Object>> items) {
        businessGuard.requirePermission("channel:project-dev:update");
        if (items == null || items.isEmpty()) {
            throw exception(INVALID_REFERENCE);
        }
        int success = 0;
        List<String> failed = new ArrayList<>();
        List<String> targets = new ArrayList<>();
        ChannelDevRunLogService.DevLog log = runLogService.op("batch_confirm")
                .content("勾选", items.size() + " 个仓库");
        for (Map<String, Object> item : items) {
            Long repositoryId = item.get("repositoryId") == null ? null
                    : Long.valueOf(String.valueOf(item.get("repositoryId")));
            String candidateType = item.get("candidateType") == null ? null
                    : String.valueOf(item.get("candidateType"));
            Long candidateId = item.get("candidateId") == null ? null
                    : Long.valueOf(String.valueOf(item.get("candidateId")));
            if (repositoryId == null || candidateType == null || candidateId == null) {
                continue;
            }
            DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
            String name = repository == null ? String.valueOf(repositoryId) : repository.getName();
            String target = candidateName(candidateType, candidateId);
            try {
                confirm(repositoryId, candidateType, candidateId);
                success++;
                log.target("repository", repositoryId, name);
                log.change(name, "状态", "待确认", "已挂项目");
                targets.add(name + " → " + target);
            } catch (RuntimeException error) {
                failed.add(name + "：" + StrUtil.maxLength(error.getMessage(), 100));
            }
        }
        log.content("成功", success + " 个");
        if (!failed.isEmpty()) {
            log.content("失败", String.join("；", failed));
            log.partial("批量确认：成功 " + success + " 个，失败 " + failed.size() + " 个", String.join("；", failed));
        } else {
            log.success("批量确认：成功 " + success + " 个");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("success", success);
        result.put("failed", failed);
        result.put("targets", targets);
        return result;
    }

    /** 解除：仓库回到待匹配，写事件 */
    @Transactional(rollbackFor = Exception.class)
    public void detach(Long repositoryId) {
        businessGuard.requirePermission("channel:project-dev:update");
        DevRepositoryDO repository = repositoryMapper.selectById(repositoryId);
        if (repository == null || repository.getProjectId() == null) {
            throw exception(INVALID_REFERENCE);
        }
        jdbcTemplate.update("UPDATE channel_dev_repository SET project_id=NULL, match_status='pending', updater=?"
                + " WHERE tenant_id=? AND id=?", String.valueOf(businessGuard.actorOrSystem()),
                ChannelTenantContext.tenantId(), repositoryId);
        businessGuard.record(repository.getOpportunityId(), "dev_repository", repositoryId, "detach_project",
                null, Map.of("repositoryName", StrUtil.blankToDefault(repository.getName(), "")), "解除仓库与项目的关联");
        List<String> oldProject = jdbcTemplate.queryForList("SELECT name FROM channel_project WHERE tenant_id=? AND id=?",
                String.class, ChannelTenantContext.tenantId(), repository.getProjectId());
        runLogService.op("detach")
                .target("repository", repositoryId, repository.getName())
                .content("原项目", oldProject.isEmpty() ? "—" : oldProject.get(0))
                .change(repository.getName(), "状态", "已挂项目", "待确认")
                .change(repository.getName(), "项目", oldProject.isEmpty() ? "—" : oldProject.get(0), "空")
                .success("已解除「" + StrUtil.blankToDefault(repository.getName(), "") + "」与项目的关联");
    }

    /** 批量确认预览：返回每行将挂到哪、依据、跳过的原因（不写数据） */
    public List<Map<String, Object>> confirmBatchPreview(List<Long> repositoryIds) {
        businessGuard.requirePermission("channel:project-dev:update");
        List<Map<String, Object>> result = new ArrayList<>();
        // 去重：不折叠时若同时勾了同组的 A 和 B，A 会把 B 当成员带进来，B 自己又单独一行
        Set<Long> added = new HashSet<>();
        for (Long repositoryId : repositoryIds == null ? List.<Long>of() : repositoryIds) {
            DevRepositoryDO head = repositoryMapper.selectById(repositoryId);
            // 组头的目标
            DevRepoMatchDO headTarget = pickBatchTarget(repositoryId, head);
            if (added.add(repositoryId)) {
                result.add(previewRow(repositoryId, head, headTarget, headTarget));
            }
            // 折叠时勾的是「组头」：一组算一行，把同组里**待匹配 / 未分析**的成员一起带上。
            // 已挂项目、已忽略、已设为内部项目的成员不动（否则一点提交就被改挂到别的项目）；
            // 成员的目标默认跟随组头，避免一套仓库被分到不同项目
            for (DevRepositoryDO member : groupService.members(repositoryId)) {
                if (!List.of("pending", "unanalyzed").contains(member.getMatchStatus())) {
                    continue;
                }
                if (added.add(member.getId())) {
                    result.add(previewRow(member.getId(), member, headTarget, headTarget));
                }
            }
        }
        return result;
    }

    /** 预览的一行；target 为 null 表示跳过 */
    private Map<String, Object> previewRow(Long repositoryId, DevRepositoryDO repository,
                                           DevRepoMatchDO target, DevRepoMatchDO fallback) {
        Map<String, Object> row = new java.util.LinkedHashMap<>();
        row.put("repositoryId", repositoryId);
        row.put("repositoryName", repository == null ? null : repository.getName());
        DevRepoMatchDO effective = target != null ? target : fallback;
        if (effective == null) {
            row.put("skip", true);
            row.put("reason", "AI 没把握或规则分太低，需要逐个看");
            return row;
        }
        row.put("skip", false);
        row.put("candidateType", effective.getCandidateType());
        row.put("candidateId", effective.getCandidateId());
        row.put("by", effective.getAiConfidence() != null ? "AI" : "规则");
        row.put("confidence", effective.getAiConfidence());
        row.put("ruleScore", effective.getRuleScore());
        Candidate candidate = candidateOf(effective.getCandidateType(), effective.getCandidateId());
        row.put("candidateName", candidate == null ? null : candidate.name());
        // 可选目标：这个仓库的候选列表，预览里可以逐行改；组头的目标一定要在选项里
        List<Map<String, Object>> options = new ArrayList<>();
        options.add(optionOf(effective.getCandidateType(), effective.getCandidateId(), effective.getAiConfidence(),
                effective.getRuleScore()));
        for (DevRepoMatchDO item : matchMapper.selectByRepository(repositoryId)) {
            if ("confirmed".equals(item.getStatus())
                    || (item.getCandidateType().equals(effective.getCandidateType())
                        && item.getCandidateId().equals(effective.getCandidateId()))) {
                continue;
            }
            options.add(optionOf(item.getCandidateType(), item.getCandidateId(), item.getAiConfidence(),
                    item.getRuleScore()));
        }
        row.put("options", options);
        return row;
    }

    private Map<String, Object> optionOf(String candidateType, Long candidateId, java.math.BigDecimal confidence,
                                         java.math.BigDecimal ruleScore) {
        Candidate option = candidateOf(candidateType, candidateId);
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        map.put("candidateType", candidateType);
        map.put("candidateId", candidateId);
        map.put("candidateName", option == null ? "" : StrUtil.blankToDefault(option.name(), ""));
        map.put("aiConfidence", confidence == null ? "" : confidence);
        map.put("ruleScore", ruleScore == null ? "" : ruleScore);
        return map;
    }

    private DevRepoMatchDO pickBatchTarget(Long repositoryId, DevRepositoryDO repository) {
        List<DevRepoMatchDO> pending = matchMapper.selectByRepository(repositoryId).stream()
                .filter(item -> !"confirmed".equals(item.getStatus())).toList();
        DevRepoMatchDO aiPick = pending.stream().filter(item -> item.getAiConfidence() != null).findFirst().orElse(null);
        if (repository != null && Boolean.TRUE.equals(repository.getAiJudged())) {
            return aiPick != null && aiPick.getAiConfidence().compareTo(AI_BATCH_MIN_CONFIDENCE) >= 0 ? aiPick : null;
        }
        return !pending.isEmpty() && pending.get(0).getRuleScore() != null
                && pending.get(0).getRuleScore().compareTo(RULE_BATCH_MIN_SCORE) >= 0 ? pending.get(0) : null;
    }

    private Candidate candidateOf(String type, Long id) {
        for (Candidate candidate : candidates()) {
            if (candidate.type().equals(type) && candidate.id().equals(id)) {
                return candidate;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------

    /** 候选：所有项目 + 公司签约但还没有项目的商机 */
    private List<Candidate> candidates() {
        List<Candidate> result = new ArrayList<>();
        String customerSelect = "(SELECT party.name FROM channel_opportunity_party link"
                + " JOIN channel_party party ON party.id=link.party_id AND party.deleted=0"
                + " WHERE link.opportunity_id=o.id AND link.tenant_id=o.tenant_id AND link.deleted=0"
                + " AND link.role='end_customer' ORDER BY link.id LIMIT 1)";
        String channelJoin = " LEFT JOIN channel_party channel ON channel.id=o.primary_channel_party_id AND channel.deleted=0";
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT p.id, p.name, " + customerSelect + " customer,"
                + " channel.name channel_name, p.status progress,"
                + " (SELECT COALESCE(SUM(" + EFFECTIVE_AMOUNT + "),0) FROM channel_contract c WHERE c.id=p.own_contract_id"
                + "   AND c.tenant_id=p.tenant_id AND c.deleted=0) amount,"
                + " (SELECT MAX(c.signed_date) FROM channel_contract c WHERE c.id=p.own_contract_id"
                + "   AND c.tenant_id=p.tenant_id AND c.deleted=0) signed_date"
                + " FROM channel_project p"
                + " JOIN channel_opportunity o ON o.id=p.opportunity_id AND o.tenant_id=p.tenant_id AND o.deleted=0"
                + channelJoin
                + " WHERE p.tenant_id=? AND p.deleted=0 AND p.internal=b'0'", ChannelTenantContext.tenantId())) {
            result.add(new Candidate("project", ((Number) row.get("id")).longValue(), (String) row.get("name"),
                    (String) row.get("customer"), (String) row.get("channel_name"), (BigDecimal) row.get("amount"),
                    row.get("signed_date") == null ? null : String.valueOf(row.get("signed_date")),
                    projectStatusLabel(String.valueOf(row.get("progress")))));
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT o.id, o.name, o.stage, " + customerSelect + " customer,"
                + " channel.name channel_name, o.expected_contract_amount amount,"
                + " (SELECT MAX(c.signed_date) FROM channel_contract c WHERE c.opportunity_id=o.id AND c.tenant_id=o.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')) signed_date"
                + " FROM channel_opportunity o" + channelJoin
                + " WHERE o.tenant_id=? AND o.deleted=0 AND o.stage='won'"
                + " AND NOT EXISTS (SELECT 1 FROM channel_project p WHERE p.opportunity_id=o.id AND p.deleted=0)",
                ChannelTenantContext.tenantId())) {
            result.add(new Candidate("opportunity", ((Number) row.get("id")).longValue(), (String) row.get("name"),
                    (String) row.get("customer"), (String) row.get("channel_name"), (BigDecimal) row.get("amount"),
                    row.get("signed_date") == null ? null : String.valueOf(row.get("signed_date")), "赢单待转项目"));
        }
        return result;
    }

    /** 项目状态 → 中文 */
    static String projectStatusLabel(String status) {
        return switch (StrUtil.blankToDefault(status, "")) {
            case "planned" -> "未开始";
            case "delivering" -> "交付中";
            case "accepting" -> "验收中";
            case "accepted" -> "已验收";
            case "closed" -> "已关闭";
            case "cancelled" -> "已取消";
            default -> status;
        };
    }

    /** 商机阶段 → 中文 */
    static String opportunityStageLabel(String stage) {
        return switch (StrUtil.blankToDefault(stage, "")) {
            case "new" -> "新线索";
            case "discovery" -> "需求调研";
            case "proposal" -> "方案";
            case "quotation" -> "报价";
            case "negotiation" -> "谈判";
            case "won" -> "赢单待转项目";
            case "lost" -> "丢单";
            default -> stage;
        };
    }

    /** 规则分的结果：分数 + 命中依据（标签）+ 明细（哪段文字对上的） */
    private record RuleResult(BigDecimal score, List<String> hits, List<Map<String, Object>> breakdown) {
    }

    /** 规则分：仓库名/路径/描述 与 候选名称/客户/渠道 的相似度（中文与拼音首字母都算） */
    private RuleResult ruleScore(DevRepositoryDO repository, Candidate candidate, String customerHints,
                                 String attachedMemberName) {
        String namePart = StrUtil.blankToDefault(repository.getName(), "").toLowerCase();
        String pathPart = StrUtil.blankToDefault(repository.getPathWithNamespace(), "").toLowerCase();
        String descPart = StrUtil.blankToDefault(repository.getDescription(), "").toLowerCase();
        String text = namePart + " " + pathPart + " " + descPart;
        // 命中在哪一段：仓库名 / 路径 / 描述
        java.util.function.Function<String, String> whereOf = (String value) -> {
            if (!namePart.isEmpty() && namePart.contains(value)) return "仓库名";
            if (!pathPart.isEmpty() && pathPart.contains(value)) return "路径";
            if (!descPart.isEmpty() && descPart.contains(value)) return "描述";
            return "仓库名";
        };
        String compact = text.replaceAll("[^a-z0-9]", "");
        double score = 0;
        List<String> hits = new ArrayList<>();
        List<Map<String, Object>> breakdown = new ArrayList<>();
        String name = StrUtil.blankToDefault(candidate.name(), "").toLowerCase();
        if (!name.isEmpty() && text.contains(name)) {
            score += 40;
            hits.add("名称相近");
            breakdown.add(hit("名称完全一致", 40, candidate.name(), whereOf.apply(name)));
        }
        for (String part : name.split("[\\s\\-_/（）()]+")) {
            if (part.length() >= 2 && text.contains(part)) {
                score += 12;
                if (!hits.contains("名称相近")) {
                    hits.add("名称相近");
                }
                breakdown.add(hit("名称片段", 12, part, whereOf.apply(part)));
            }
        }
        String initials = pinyinInitials(candidate.name());
        if (initials.length() >= 2 && compact.contains(initials)) {
            score += 30;
            hits.add("拼音缩写一致");
            breakdown.add(hit("拼音缩写一致", 30, initials, whereOf.apply(initials)));
        }
        for (String hint : new String[]{candidate.customer(), candidate.channel()}) {
            if (StrUtil.isNotBlank(hint)) {
                String value = hint.toLowerCase();
                if (text.contains(value)) {
                    score += 20;
                    hits.add("客户名出现在代码里");
                    breakdown.add(hit("客户名出现", 20, hint, whereOf.apply(value)));
                }
                String hintInitials = pinyinInitials(hint);
                if (hintInitials.length() >= 2 && compact.contains(hintInitials)) {
                    score += 15;
                    if (!hits.contains("客户名出现在代码里")) {
                        hits.add("客户名出现在代码里");
                    }
                    breakdown.add(hit("客户名拼音缩写", 15, hintInitials, whereOf.apply(hintInitials)));
                }
            }
        }
        // AI 分析出的客户线索与候选客户一致
        if (StrUtil.isNotBlank(customerHints) && StrUtil.isNotBlank(candidate.customer())
                && customerHints.contains(candidate.customer())) {
            score += 20;
            if (!hits.contains("客户名出现在代码里")) {
                hits.add("客户名出现在代码里");
            }
            breakdown.add(hit("客户名出现", 20, candidate.customer(), "分析出的客户线索"));
        }
        // 同组仓库已经挂到这个项目：一套代码算一套，直接大幅加分
        if (StrUtil.isNotBlank(attachedMemberName)) {
            score += 60;
            hits.add("同组仓库已挂");
            breakdown.add(hit("同组仓库已挂", 60, attachedMemberName, "同组仓库"));
        }
        return new RuleResult(BigDecimal.valueOf(score).setScale(2, RoundingMode.HALF_UP), hits, breakdown);
    }

    private static Map<String, Object> hit(String rule, int points, String text, String where) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("rule", rule);
        map.put("points", points);
        map.put("text", StrUtil.maxLength(text, 100));
        map.put("where", where);
        return map;
    }

    /** 中文转拼音首字母；拼音引擎不可用时退回原文 */
    private static String pinyinInitials(String text) {
        if (StrUtil.isBlank(text)) {
            return "";
        }
        try {
            String pinyin = StrUtils.toPinyin(text.replaceAll("[\\s\\-_/（）()]+", ""));
            if (StrUtil.isBlank(pinyin)) {
                return "";
            }
            StringBuilder initials = new StringBuilder();
            for (String word : pinyin.trim().split("\\s+")) {
                if (!word.isEmpty()) {
                    initials.append(word.charAt(0));
                }
            }
            return initials.toString().toLowerCase();
        } catch (Throwable error) {
            return "";
        }
    }

    /** AI 判定：把分析报告和前 20 个候选一起交给模型，返回最可能的一个（也可以是「都不是」） */
    /** AI 判定的结果，连同这次的 AI 记录编号与用量（要记进运行记录、要计入额度） */
    private record JudgeOutcome(Judgement judgement, Long aiRunId, int inputTokens, int outputTokens) {
    }

    private JudgeOutcome judge(DevRepositoryDO repository, List<Scored> scored) {
        if (scored.isEmpty()) {
            return new JudgeOutcome(null, null, 0, 0);
        }
        DevRepoAnalysisDO analysis = analysisMapper.selectLatest(repository.getId());
        StringBuilder text = new StringBuilder("仓库：").append(repository.getName()).append("（")
                .append(StrUtil.blankToDefault(repository.getPathWithNamespace(), "")).append("）\n");
        if (analysis != null) {
            text.append("AI 分析报告：").append(StrUtil.maxLength(analysis.getReport(), 4000)).append("\n");
        }
        text.append("\n候选（type|id|名称|客户|渠道|金额|签约日|进展）：\n");
        for (Scored item : scored) {
            Candidate candidate = item.candidate();
            text.append(candidate.type()).append("|").append(candidate.id()).append("|").append(candidate.name())
                    .append("|").append(StrUtil.blankToDefault(candidate.customer(), "")).append("|")
                    .append(StrUtil.blankToDefault(candidate.channel(), "")).append("|")
                    .append(candidate.amount() == null ? "" : candidate.amount().toPlainString()).append("|")
                    .append(StrUtil.blankToDefault(candidate.signedDate(), "")).append("|")
                    .append(StrUtil.blankToDefault(candidate.progress(), "")).append("\n");
        }
        if (settingService.overBudget()) {
            log.info("[judge][今日额度已用完，跳过 AI 判定，只用规则分]");
            return new JudgeOutcome(null, null, 0, 0);
        }
        // 带上调用方标识：它同时是智能体类型，「调用流水」按它归到「推荐判定」
        AfvAiGuard.setContext(new AfvAiGuard.CallContext(
                "repo_match", "repository", repository.getId(), null));
        ChannelAgentLlmClient.JsonCall<Judgement> call;
        try {
            call = llmClient.callForJson(
                    "你在判断一个代码仓库最可能属于哪个项目。只输出 JSON："
                            + "{\"candidateType\":\"project 或 opportunity 或 null\",\"candidateId\":编号或null,"
                            + "\"confidence\":0.0,\"reason\":\"一句话理由\","
                            + "\"others\":[{\"candidateType\":\"project\",\"candidateId\":11,\"reason\":\"为什么不选它（一句话）\"}]}。"
                            + "others 只写规则分前 5 名里你没选中的，每条一句话。都不像就都填 null。",
                    text.toString(), Judgement.class, ChannelAgentLlmClient.BACKGROUND_TIMEOUT_SECONDS);
        } finally {
            AfvAiGuard.clearContext();
        }
        Long aiRunId = null;
        int inputTokens = 0;
        int outputTokens = 0;
        if (call.llm() != null) {
            inputTokens = call.llm().inputTokens() == null ? 0 : call.llm().inputTokens();
            outputTokens = call.llm().outputTokens() == null ? 0 : call.llm().outputTokens();
            // 解析失败时 value 为空：不能记 succeeded
            boolean ok = call.value() != null;
            aiRunId = aiRunRecorder.record("repo_match_judge", null, call.llm().modelId(), "repo-match-v2",
                    Map.of("repositoryId", repository.getId(), "candidates", scored.size()),
                    StrUtil.maxLength(JsonUtils.toJsonString(call.value()), 20000), ok ? "succeeded" : "failed",
                    ok ? null : "模型未返回可解析的判定结果",
                    inputTokens, outputTokens, 0L);
        }
        return new JudgeOutcome(call.value(), aiRunId, inputTokens, outputTokens);
    }

    private record Scored(Candidate candidate, BigDecimal score, String attachedMemberName, List<String> hits,
                          List<Map<String, Object>> breakdown) {
    }

}
