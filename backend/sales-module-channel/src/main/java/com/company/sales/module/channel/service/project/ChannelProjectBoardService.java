package com.company.sales.module.channel.service.project;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardReqVO;
import com.company.sales.module.channel.controller.admin.project.vo.ChannelProjectBoardRespVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityInsightRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.controller.admin.project.vo.ProjectPeekRespVO;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityInsightService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.BUSINESS_ACCESS_DENIED;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_REFERENCE;

/**
 * 「项目」列表：一个商机就是一个项目，从线索一直到收完钱。
 *
 * <p>原来的商机、合同、交付项目、应收在这张表里合成一行，按阶段切成几个视图：
 * 在谈 / 已签待交付 / 交付中 / 待收款 / 已结清 / 丢单。
 * 金额口径统一走 {@link ChannelAmountSql}（本方合同 = 已签署有效金额；已收 = 有效核销）；
 * 「卡在哪」复用商机洞察（欠款 / 卡了几天 / 风险），没有欠款权限时自动降级为按阶段判断。
 *
 * <p>数据量是「几百个商机」级别，一次取回后在内存里分类、筛选、分页，避免为每种视图写一套 SQL。
 */
@Service
public class ChannelProjectBoardService {

    private static final List<String> ACTIVE_STAGES =
            List.of("new", "discovery", "proposal", "quotation", "negotiation");

    @Resource
    private com.company.sales.module.channel.service.permission.ChannelPriceMasker priceMasker;

    /**
     * P2：relation()/canWriteCommercial() 现在由 ChannelAccessContext 在请求内自行缓存
     * （同一请求同一商机只算一次），看板不再需要另建线程内 Map，直接在循环里调用即可。
     */
    /** 四期：本单关系判定（下发 relation / 许可位） */
    @Resource
    private com.company.sales.module.channel.service.permission.ChannelAccessContext accessContext;

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelOpportunityInsightService insightService;

    /**
     * R5-08：能力位与当前用户在看板主查询里只取一次，避免逐行重复问权限接口。
     *
     * @param userId           当前登录用户（无登录态时为 null）
     * @param secret           是否总控（channel:finance:secret）
     * @param contract         是否可看合同经办（channel:finance:contract）
     * @param presales         是否可看售前（channel:finance:presales）
     * @param canCreateProject 是否可立项（channel:project:create）
     */
    private record BoardCaps(boolean secret, boolean contract, boolean presales, boolean canCreateProject,
                             Long userId) {
    }

    private BoardCaps caps() {
        return new BoardCaps(priceMasker.secret(), priceMasker.contract(), priceMasker.presales(),
                businessGuard.hasPermission("channel:project:create"),
                com.company.sales.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
    }

    private ChannelProjectBoardInsightLoader insightLoader() {
        return new ChannelProjectBoardInsightLoader(insightService);
    }

    private ChannelProjectPeekLoader peekLoader() {
        return new ChannelProjectPeekLoader(jdbcTemplate, accessContext);
    }

    public ChannelProjectBoardRespVO board(ChannelProjectBoardReqVO request) {
        return doBoard(request);
    }

    /**
     * 看板主查询。
     *
     * <p>行为（R5-08/R8-01/R8-02 + P0-3）：先用 {@code businessGuard.visibility} 把「本用户可见的全部商机 id」
     * 一次取回（SQL 层只下推租户 + 可见性，不下推 tab/关键词/渠道），再分块（每块 500）批量挂派生表聚合
     * → 逐行脱敏 → 算关系/许可位/分类。计数（counts）与当前页都来自这同一遍「全可见集」遍历：
     * counts 因此是「可见全量」口径，不受当前筛选影响；行级筛选（tab/关键词/渠道/里程碑/我的/卡点）
     * 全部在脱敏之后于 {@link #match} 判断，避免用脱敏前的渠道名/ID 下推筛选被 counts 反推。
     *
     * <p>取舍：脱敏正确性优先，故对「全可见集」在内存里筛选与分页（分页偏移用 long、受请求 @Max 约束）；
     * 关联子查询已由「每行 24+」改为派生表整表 LEFT JOIN，无逐行 N+1。当单租户可见商机规模
     * {@code > 2000} 时需要再做优化（例如把 tab 分类与 counts 下推到 SQL 聚合）。
     */
    private ChannelProjectBoardRespVO doBoard(ChannelProjectBoardReqVO request) {
        businessGuard.requirePermission("channel:opportunity:query");
        long pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1L : request.getPageNo().longValue();
        long pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 20L : request.getPageSize().longValue();

        // 全可见集（SQL 只带租户+可见性）→ 分块批量派生表聚合 → 逐行脱敏 → 分类 → 计数 + 内存筛选/分页。
        // 之所以不下推 tab/关键词/渠道：这些依赖脱敏结果，必须先脱敏再判断（P0-3 防反推）。
        List<Long> candidates = loadCandidateIds(request);
        // R5-08：洞察（欠款/卡点/风险）对整张看板只算一次——原来每 500 行一块算一次，
        // 每次内部都要重算欠款明细与风险清单，翻页越深越浪费。
        Map<Long, OpportunityInsightRespVO> insights = insightLoader().load(candidates);
        List<ChannelProjectBoardRespVO.Row> filteredRows = new ArrayList<>();
        Map<String, Integer> counts = enrichCountAndFilter(candidates, filteredRows, request, caps(), insights);

        ChannelProjectBoardRespVO resp = new ChannelProjectBoardRespVO();
        resp.setCounts(counts);
        long from = Math.multiplyExact(Math.max(0L, pageNo - 1L), pageSize);
        resp.setTotal((long) filteredRows.size());
        if (from >= filteredRows.size()) {
            resp.setRows(new ArrayList<>());
        } else {
            int start = (int) from;
            int end = (int) Math.min((long) filteredRows.size(), from + pageSize);
            resp.setRows(new ArrayList<>(filteredRows.subList(start, end)));
        }
        return resp;
    }

    /**
     * 本用户「可见的全部商机」id（按 id 倒序）。
     *
     * <p>只带租户 + 可见性谓词，作为 counts 与当前页的共同来源；所有业务筛选（tab/渠道/关键词/
     * 里程碑超期/我的/卡点）都在脱敏之后于 {@link #match} 判断，避免用脱敏前的渠道名/ID 下推筛选
     * 被 counts 反推（P0-3）。
     */
    private List<Long> loadCandidateIds(ChannelProjectBoardReqVO request) {
        // 只带租户 + 可见性谓词：这是「本用户可见的全部商机」集合，counts 与当前页都从这里派生，
        // 不再把 tab/关键词/渠道/里程碑等条件下推（那些依赖脱敏结果，必须脱敏后判断，P0-3）。
        String sql = "SELECT op.id FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0 AND "
                + businessGuard.visibility("op", false) + " ORDER BY op.id DESC";
        return jdbcTemplate.queryForList(sql, Long.class, ChannelTenantContext.tenantId());
    }

    /**
     * 对候选 id 分块加载（每块 500，控制 IN 长度），脱敏、算关系/许可位/分类，
     * 一边累计计数、一边按 {@link #match} 收集进当前筛选结果 {@code matchedRows}。
     *
     * <p>只做一次全量遍历：计数与当前页来自同一遍计算，避免重复全表扫描（R8-02）。
     */
    private Map<String, Integer> enrichCountAndFilter(List<Long> candidates,
                                                      List<ChannelProjectBoardRespVO.Row> matchedRows,
                                                      ChannelProjectBoardReqVO request,
                                                      BoardCaps caps,
                                                      Map<Long, OpportunityInsightRespVO> insights) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        counts.put("all", 0);
        for (String tab : List.of("talking", "signed", "delivering", "collecting", "settled", "lost")) {
            counts.put(tab, 0);
        }
        counts.put("overdue", 0);
        counts.put("stale", 0);
        counts.put("big", 0);
        if (candidates == null || candidates.isEmpty()) {
            return counts;
        }
        Map<String, String> stageLabels = dictLabels("channel_opportunity_stage");
        Map<Long, String> owners = ownerNames();
        int chunk = 500;
        for (int i = 0; i < candidates.size(); i += chunk) {
            List<Long> slice = candidates.subList(i, Math.min(candidates.size(), i + chunk));
            List<ChannelProjectBoardRespVO.Row> rows = loadRows(slice, stageLabels, owners);
            // R5-08：整块先一次性预热 relation / 可写位 / 财务写位，之后逐行 maskBoardRowFor 只命中请求级缓存，
            // 不再逐行查库（原来每行要打好几次 SQL）。无请求上下文时 prefetchExport 内部直接返回，
            // 逐行路径与改造前逐字一致，不改变任何判定结果。
            priceMasker.prefetchExport(slice);
            ChannelProjectBoardInsightLoader.applyTo(rows, insights);
            for (ChannelProjectBoardRespVO.Row row : rows) {
                priceMasker.maskBoardRowFor(row, row.getOpportunityId());
                fillPermissions(row, caps);
                classify(row);
                if (!caps.contract()) {
                    row.setSignedContractCount(null);
                    row.setPendingContractCount(null);
                    row.getSegments().remove("collect");
                }
                // 计数（全量口径）
                if (!"lost".equals(row.getTab())) {
                    counts.merge("all", 1, Integer::sum);
                }
                counts.merge(row.getTab(), 1, Integer::sum);
                if (zero(row.getOverdueAmount()).signum() > 0) {
                    counts.merge("overdue", 1, Integer::sum);
                }
                if (staleFollow(row)) {
                    counts.merge("stale", 1, Integer::sum);
                }
                if (bigDeal(row)) {
                    counts.merge("big", 1, Integer::sum);
                }
                // 当前页筛选
                if (match(row, request, caps)) {
                    matchedRows.add(row);
                }
            }
        }
        return counts;
    }

    // ---------------------------------------------------------------- 取数


    private List<ChannelProjectBoardRespVO.Row> loadRows(List<Long> ids) {
        // 字典与负责人昵称一次查好，避免每块（每 500 行）重复查库（P1-6）
        return loadRows(ids, dictLabels("channel_opportunity_stage"), ownerNames());
    }

    /**
     * 按 id 列表批量取看板行（关联字段由派生表整表 LEFT JOIN，无逐行子查询）。
     * 入参 ids 顺序即返回顺序；找不到的（被并发删/不可见）跳过。
     */
    private List<ChannelProjectBoardRespVO.Row> loadRows(List<Long> ids, Map<String, String> stageLabels,
                                                         Map<Long, String> owners) {
        if (ids == null || ids.isEmpty()) {
            return new ArrayList<>();
        }
        StringBuilder in = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            in.append(i == 0 ? "?" : ",?");
        }
        // R5-08：把这一页的 id 下推到每个派生表的 WHERE，派生聚合只算这一页涉及的行，
        // 不再每次为整张合同/发票/计划/项目表做全量聚合。
        // 传 List<Long> 给 builder 自己转 id 串，调用方不再有机会拼进任意文本；
        // 内联后派生表不再各自占位，只剩外层租户 1 个参数，避免 8 处派生表绑参错位。
        String sql = "SELECT " + ChannelProjectBoardSqlBuilder.rowProjections() + " FROM channel_opportunity op"
                + " " + ChannelProjectBoardSqlBuilder.boardJoins(ids)
                + " WHERE op.tenant_id=? AND op.deleted=0 AND op.id IN (" + in + ")";
        List<Object> args = new ArrayList<>();
        args.add(ChannelTenantContext.tenantId());
        args.addAll(ids);

        Map<Long, ChannelProjectBoardRespVO.Row> byId = new LinkedHashMap<>();
        for (Map<String, Object> data : jdbcTemplate.queryForList(sql, args.toArray())) {
            ChannelProjectBoardRespVO.Row row = ChannelProjectBoardRowMapper.toRow(data, stageLabels, owners);
            byId.put(row.getOpportunityId(), row);
        }
        // 保持传入 id 的顺序，找不到的（被并发删/不可见）跳过
        List<ChannelProjectBoardRespVO.Row> rows = new ArrayList<>(ids.size());
        for (Long id : ids) {
            ChannelProjectBoardRespVO.Row row = byId.get(id);
            if (row != null) {
                rows.add(row);
            }
        }
        return rows;
    }

    // ---------------------------------------------------------------- 速览

    /**
     * 看板右侧速览：复用看板同一行（已按本单关系脱敏、已分类），再补最近跟进与未完成待办。
     *
     * <p>为什么复用 {@link #loadRows(List)} 而不是另写一套 SQL：金额口径（本方合同 = 已签有效额、
     * 已收 = 有效核销）只有一处，抽屉里看到的价格必须和列表那一格一模一样；
     * 关系判定同理，{@code DELIVERY_ONLY} 的人在抽屉里也看不到渠道名与价格。
     */
    public ProjectPeekRespVO peek(Long opportunityId) {
        if (opportunityId == null) {
            throw exception(INVALID_REFERENCE);
        }
        businessGuard.requirePermission("channel:opportunity:query");
        businessGuard.requireOpportunity(opportunityId, false);
        List<ChannelProjectBoardRespVO.Row> loaded = loadRows(List.of(opportunityId));
        ChannelProjectBoardInsightLoader.applyTo(loaded, insightLoader().load(List.of(opportunityId)));
        ChannelProjectBoardRespVO.Row row = loaded.stream()
                .filter(item -> opportunityId.equals(item.getOpportunityId()))
                .findFirst()
                .orElseThrow(() -> exception(BUSINESS_ACCESS_DENIED));
        priceMasker.maskBoardRowFor(row, opportunityId);
        fillPermissions(row, caps());
        classify(row);

        ProjectPeekRespVO resp = new ProjectPeekRespVO();
        resp.setOpportunityId(row.getOpportunityId());
        resp.setName(row.getName());
        resp.setCode(row.getCode());
        resp.setStageLabel(row.getStageLabel());
        resp.setSegments(new LinkedHashMap<>(row.getSegments()));
        resp.setCurrentMilestone(row.getCurrentMilestone());
        resp.setMilestoneOverdueDays(row.getMilestoneOverdueDays());
        // 金额只用脱敏后的这一行：脱了就是 null，前端据此显示「不可见」而不是 0
        resp.setContractAmount(row.getContractAmount());
        resp.setInvoicedAmount(row.getInvoicedAmount());
        resp.setReceivedAmount(row.getReceivedAmount());
        resp.setOwedAmount(row.getOwedAmount());
        resp.setOverdueAmount(row.getOverdueAmount());
        ChannelProjectPeekLoader peekLoader = peekLoader();
        Map<Long, String> owners = ownerNames();
        peekLoader.loadMilestones(resp);
        boolean canSeeCommercial = (row.getCanWriteCommercial() != null && row.getCanWriteCommercial())
                || row.getContractAmount() != null || row.getOwedAmount() != null;
        if (canSeeCommercial) {
            resp.setFollowUps(peekLoader.loadFollowUps(opportunityId, owners));
        }
        resp.setTasks(peekLoader.loadTasks(opportunityId, owners));
        return resp;
    }

    // ---------------------------------------------------------------- 分类与阶段条

    /** 归属视图 + 阶段条四格状态 */
    /**
     * 四期：算本行的关系与许可位。
     *
     * @see com.company.sales.module.channel.service.permission.ChannelAccessContext
     */
    private void fillPermissions(ChannelProjectBoardRespVO.Row row, BoardCaps caps) {
        Long userId = caps.userId();
        // P2：relation()/canWriteCommercial() 内部已有请求内缓存，同一请求同一商机只算一次，直接调用即可。
        var relation = accessContext.relation(row.getOpportunityId(), userId);
        row.setRelation(relation.name());
        boolean secret = caps.secret();
        // F-13/P2：可写许可位走与 Web/移动端统一的 masker.canWriteCommercial（relation + 写守卫 + 商务能力）
        row.setCanWriteCommercial(priceMasker.canWriteCommercial(row.getOpportunityId(), userId));
        // P1#4：纯财务「登记到账」行级许可位
        // P2：用请求内缓存的「可财务写商机 id 集合」判，避免逐行再打一次 SQL（N+1）
        row.setCanWriteFinance(accessContext.financeWritableOpportunityIds().contains(row.getOpportunityId()));
        // 四期修复：能管交付看的是「交付项目负责人」(project_owner_user_id)，
        // 不是商机销售负责人 (owner_user_id)。原来比错了人，真正的 PM 反而没权限。
        // 还没立项时，允许有立项权的商机负责人发起立项。
        boolean projectOwner = userId != null && row.getProjectOwnerUserId() != null
                && userId.equals(row.getProjectOwnerUserId());
        boolean noProject = row.getProjectCount() == null || row.getProjectCount() == 0;
        boolean canStartProject = noProject && userId != null && row.getOwnerUserId() != null
                && userId.equals(row.getOwnerUserId())
                && caps.canCreateProject();
        row.setCanManageProject(secret || projectOwner || canStartProject);
    }

    private void classify(ChannelProjectBoardRespVO.Row row) {
        boolean signed = intValue(row.getSignedContractCount()) > 0;
        BigDecimal contract = zero(row.getContractAmount());
        BigDecimal received = zero(row.getReceivedAmount());
        boolean settled = contract.signum() > 0 && received.add(zero(row.getDeductedAmount())).compareTo(contract) >= 0;
        String status = row.getProjectStatus();
        boolean stuck = isStuck(row);

        String tab;
        if ("lost".equals(row.getStage())) {
            tab = "lost";
        } else if (!signed) {
            // 四期 §4.1：未签本方合同再拆两类——
            //   talking：还在跑的活线索（活跃阶段、无项目、无待签合同草稿）
            //   pending_contract：上游已定 / 已建交付项目 / 已有待签合同草稿（历史未补签老单）
            boolean upstreamWon = "won".equals(row.getStage());
            boolean hasProject = intValue(row.getProjectCount()) > 0;
            boolean hasPendingContract = intValue(row.getPendingContractCount()) > 0;
            tab = (upstreamWon || hasProject || hasPendingContract) ? "pending_contract" : "talking";
        } else if (settled) {
            tab = "settled";
        } else if ("delivering".equals(status) || "accepting".equals(status)) {
            tab = "delivering";
        } else if ("accepted".equals(status) || "closed".equals(status) || received.signum() > 0) {
            tab = "collecting";
        } else {
            tab = "signed";
        }
        row.setTab(tab);

        Map<String, String> segments = new LinkedHashMap<>();
        segments.put("talk", signed || "won".equals(row.getStage()) ? "done" : ("lost".equals(row.getStage()) ? "todo" : "doing"));
        if (signed) {
            segments.put("sign", "done");
        } else if (intValue(row.getPendingContractCount()) > 0) {
            segments.put("sign", "doing");
        } else if ("won".equals(row.getStage())) {
            segments.put("sign", "stuck");
        } else {
            segments.put("sign", "todo");
        }
        segments.put("deliver", deliverSegment(status, stuck));
        if (settled) {
            segments.put("collect", "done");
        } else if (zero(row.getOverdueAmount()).signum() > 0) {
            segments.put("collect", "stuck");
        } else if (received.signum() > 0) {
            segments.put("collect", "doing");
        } else {
            segments.put("collect", "todo");
        }
        row.setSegments(segments);
    }

    private static String deliverSegment(String status, boolean stuck) {
        if (status == null) {
            return "todo";
        }
        return switch (status) {
            case "accepted", "closed" -> "done";
            case "delivering", "accepting" -> stuck ? "stuck" : "doing";
            case "planned" -> "doing";
            default -> "todo";
        };
    }

    private static boolean isStuck(ChannelProjectBoardRespVO.Row row) {
        if ("high".equals(row.getRiskLevel())) {
            return true;
        }
        if (row.getStuckDays() != null && row.getStuckDays() >= 30) {
            return true;
        }
        return row.getDevStaleDays() != null && row.getDevStaleDays() >= 14;
    }

    // ---------------------------------------------------------------- 筛选与分页

    private boolean match(ChannelProjectBoardRespVO.Row row, ChannelProjectBoardReqVO request, BoardCaps caps) {
        String tab = StrUtil.blankToDefault(request.getTab(), "all");
        if (!"all".equals(tab) && !tab.equals(row.getTab())) {
            return false;
        }
        // 渠道筛选只对「本单商务关系」生效：DELIVERY_ONLY / FINANCE 的渠道名与本单渠道 ID 已按关系脱敏，
        // 不能再用它做筛选，否则可凭筛选命中反推同事单的渠道（P0-3）。
        boolean commercial = "COMMERCIAL".equals(row.getRelation());
        if (request.getChannelPartyId() != null
                && (!commercial || !request.getChannelPartyId().equals(row.getChannelPartyId()))) {
            return false;
        }
        if ("follow-today".equals(request.getFlag())
                && (!caps.presales() || !"talking".equals(row.getTab()) || row.getNextFollowUpTime() == null
                    || row.getNextFollowUpTime().toLocalDate().isAfter(java.time.LocalDate.now()))) {
            return false;
        }
        if ("stuck".equals(request.getFlag())) {
            if (!isStuck(row) && zero(row.getOverdueAmount()).signum() == 0) {
                return false;
            }
        }
        if ("missing-price".equals(request.getFlag()) && (!caps.secret() || StrUtil.isBlank(row.getMissing()))) {
            return false;
        }
        if ("stale-follow".equals(request.getFlag()) && !staleFollow(row)) {
            return false;
        }
        if ("big-deal".equals(request.getFlag()) && !bigDeal(row)) {
            return false;
        }
        if (Boolean.TRUE.equals(request.getMine())) {
            Long me = caps.userId();
            if (me == null || !me.equals(row.getOwnerUserId())) {
                return false;
            }
        }
        if (Boolean.TRUE.equals(request.getOverdueOnly()) && zero(row.getOverdueAmount()).signum() <= 0) {
            return false;
        }
        if (Boolean.TRUE.equals(request.getMilestoneOverdue()) && intValue(row.getOverdueMilestoneCount()) == 0) {
            return false;
        }
        String keyword = StrUtil.trim(request.getKeyword());
        if (StrUtil.isBlank(keyword)) {
            return true;
        }
        // 关键词匹配范围（P2-5）：name/code 对所有关系都可搜；渠道名 channelName 与客户名 customerName
        // 只在 relation==COMMERCIAL 下参与匹配——非商务关系这两个字段已被 ChannelPriceMasker 抹为 null，
        // 即便参与也不会命中，这里显式用 commercial 门控，避免将来遮罩变化时泄露。
        return contains(row.getName(), keyword) || contains(row.getCode(), keyword)
                || (commercial && (contains(row.getChannelName(), keyword) || contains(row.getCustomerName(), keyword)));
    }

    /**
     * 超 14 天没跟进：没填过跟进日与赢单日时按建单日算。
     * 已结清与丢单不算——这两类本来就不用跟进。
     */
    private static boolean staleFollow(ChannelProjectBoardRespVO.Row row) {
        if ("settled".equals(row.getTab()) || "lost".equals(row.getTab())) {
            return false;
        }
        java.time.LocalDateTime last = row.getLastFollowUpTime();
        if (last == null) {
            return false;
        }
        return java.time.Duration.between(last, java.time.LocalDateTime.now()).toDays() >= 14;
    }

    /** 大额重点单：本方合同额 ≥ 50 万，或（未签时）预计额 ≥ 50 万；与看板金额口径一致 */
    private static boolean bigDeal(ChannelProjectBoardRespVO.Row row) {
        BigDecimal amount = row.getContractAmount() != null && row.getContractAmount().signum() > 0
                ? row.getContractAmount()
                : (row.getAgreedPrice() != null ? row.getAgreedPrice() : row.getExpectedContractAmount());
        return amount != null && amount.compareTo(new BigDecimal("500000")) >= 0;
    }

    private static boolean contains(String text, String keyword) {
        return text != null && text.toLowerCase().contains(keyword.toLowerCase());
    }

    // ---------------------------------------------------------------- 小工具

    private Map<String, String> dictLabels(String dictType) {
        Map<String, String> labels = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT value, label FROM system_dict_data WHERE dict_type=? AND deleted=0", dictType)) {
            labels.put((String) row.get("value"), (String) row.get("label"));
        }
        return labels;
    }

    private Map<Long, String> ownerNames() {
        Map<Long, String> names = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, nickname FROM system_users WHERE deleted=0")) {
            names.put(number(row.get("id")), (String) row.get("nickname"));
        }
        return names;
    }

    static Long number(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }

    private static Integer intValue(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    private static BigDecimal zero(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    static java.time.LocalDateTime dateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.time.LocalDateTime time) {
            return time;
        }
        return null;
    }
}
