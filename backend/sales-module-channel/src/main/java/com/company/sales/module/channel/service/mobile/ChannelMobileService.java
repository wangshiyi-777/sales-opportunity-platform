package com.company.sales.module.channel.service.mobile;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.dal.dataobject.model.AiModelDO;
import com.company.sales.module.ai.enums.model.AiModelTypeEnum;
import com.company.sales.module.ai.service.model.AiModelService;
import com.company.sales.module.ai.util.AiUtils;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelAmountSummaryVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatRespVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.dal.mysql.aitoolcall.AiToolCallMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.amount.ChannelAmountService;
import com.company.sales.module.channel.service.amount.ChannelAmountSql;
import com.company.sales.module.channel.service.followup.FollowUpService;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import com.company.sales.module.channel.service.proposal.ChannelProposalService;
import jakarta.annotation.Resource;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.AI_ACTION_INVALID;

/**
 * 移动端业务助手：用自然语言完成常见查询，并以「预览 → 用户确认 → 执行」的方式完成写操作。
 *
 * <p>约定（与 docs/ai/Agent接入方案.md 一致）：
 * <ul>
 *   <li>查询类意图直接返回结果，复用数据权限可见性条件；</li>
 *   <li>写操作类意图只生成预览，落库为 {@code channel_ai_tool_call(status=awaiting_confirmation)}，不改业务数据；</li>
 *   <li>用户调用 {@link #confirm} 后，按服务端保存的参数（不信任客户端回传）调用正式业务接口执行，
 *       正式接口会重新校验功能权限、商机写权限与乐观锁版本；</li>
 *   <li>移动端不提供「确认方案/报价」：确认需要客户联系人与确认依据，请在管理端完成。</li>
 * </ul>
 */
@Slf4j
@Service
public class ChannelMobileService {

    public static final String AGENT_MOBILE_CHAT = "channel_mobile_chat";

    public static final String INTENT_CREATE_OPPORTUNITY = "CREATE_OPPORTUNITY";
    public static final String INTENT_QUERY_ALL_PROJECTS = "QUERY_ALL_PROJECTS";
    public static final String INTENT_QUERY_PROJECT_PROGRESS = "QUERY_PROJECT_PROGRESS";
    public static final String INTENT_QUERY_RECEIVABLES = "QUERY_RECEIVABLES";
    public static final String INTENT_ADJUST_VERSION = "ADJUST_VERSION";
    public static final String INTENT_ADD_ATTACHMENT = "ADD_ATTACHMENT";
    public static final String INTENT_RECORD_FOLLOW_UP = "RECORD_FOLLOW_UP";
    public static final String INTENT_UNKNOWN = "UNKNOWN";
    private static final Set<String> INTENTS = Set.of(INTENT_CREATE_OPPORTUNITY, INTENT_QUERY_ALL_PROJECTS,
            INTENT_QUERY_PROJECT_PROGRESS, INTENT_QUERY_RECEIVABLES, INTENT_ADJUST_VERSION, INTENT_ADD_ATTACHMENT, INTENT_RECORD_FOLLOW_UP,
            INTENT_UNKNOWN);

    static final String ACTION_CREATE_OPPORTUNITY = "opportunity.create";
    static final String ACTION_SEND_VERSION = "proposal.send";
    static final String ACTION_CREATE_FOLLOW_UP = "follow_up.create";

    /** 预览有效期：超过后需重新发起，避免确认一个早已过时的预览 */
    private static final int ACTION_EXPIRE_MINUTES = 30;
    private static final String PROMPT_VERSION_LLM = "mobile-v2-llm";
    private static final String PROMPT_VERSION_RULE = "mobile-v2-rule";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelAmountService amountService;
    @Resource
    private OpportunityService opportunityService;
    @Resource
    private ChannelProposalService channelProposalService;
    @Resource
    private FollowUpService followUpService;
    @Resource
    private AiRunMapper aiRunMapper;
    @Resource
    private AiToolCallMapper aiToolCallMapper;
    @Resource
    private AiModelService aiModelService;

    // ============================== 对话入口 ==============================

    public ChannelMobileChatRespVO chat(String message, Long contextOpportunityId) {
        businessGuard.requirePermission("channel:assistant:query");
        if (contextOpportunityId != null) {
            businessGuard.requireOpportunity(contextOpportunityId, false);
        }
        IntentDecision decision = resolveIntent(message);
        ChannelMobileChatRespVO resp = new ChannelMobileChatRespVO();
        resp.setIntent(decision.intent);
        ChatContext context = new ChatContext(message, contextOpportunityId);
        switch (decision.intent) {
            case INTENT_CREATE_OPPORTUNITY -> previewCreateOpportunity(context, resp);
            case INTENT_QUERY_ALL_PROJECTS -> handleQueryAllProjects(resp);
            case INTENT_QUERY_PROJECT_PROGRESS -> handleQueryProjectProgress(message, resp);
            case INTENT_QUERY_RECEIVABLES -> handleQueryReceivables(resp);
            case INTENT_ADJUST_VERSION -> previewAdjustVersion(context, resp);
            case INTENT_RECORD_FOLLOW_UP -> previewFollowUp(context, resp);
            case INTENT_ADD_ATTACHMENT -> {
                resp.setReply("补充附件请在业务详情页操作：进入「商机/合同/到账」详情，在“附件”处上传即可。");
                resp.setSuggestions(List.of("查看全部项目进展", "看已收未收"));
            }
            default -> {
                resp.setReply("我可以帮你：新增商机、发送方案/报价版本、查看项目进展、查看全部项目、查看已收未收。请换个说法试试。");
                resp.setSuggestions(List.of("帮我新增一个商机", "看全部项目进展", "看已收未收"));
            }
        }
        Long runId = recordRun(decision, context, resp);
        if (context.pendingAction != null) {
            resp.setPendingAction(recordPendingAction(runId, context.pendingAction));
        }
        return resp;
    }

    /**
     * 确认或取消一条待确认写操作。
     *
     * <p>执行参数取自服务端保存的预览快照；只有发起人本人、在有效期内、且仍处于待确认状态才可执行。
     */
    public ChannelMobileChatRespVO confirm(Long actionId, boolean accept) {
        businessGuard.requirePermission("channel:assistant:query");
        Long actor = businessGuard.actor();
        Map<String, Object> action = loadPendingAction(actionId, actor);
        Long runId = ((Number) action.get("ai_run_id")).longValue();
        String toolCode = String.valueOf(action.get("tool_code"));
        ChannelMobileChatRespVO resp = new ChannelMobileChatRespVO();
        resp.setIntent(toolCode);
        if (!accept) {
            int rows = jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='rejected', ended_time=NOW(), updater=?"
                    + " WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'", actor.toString(), actionId, tenant());
            if (rows != 1) {
                throw exception(AI_ACTION_INVALID);
            }
            jdbcTemplate.update("UPDATE channel_ai_run SET adoption_status='rejected', adopted_by=?, adopted_time=NOW(),"
                            + " adoption_result=?, updater=? WHERE id=? AND tenant_id=? AND adoption_status='pending'",
                    actor, JsonUtils.toJsonString(Map.of("result", "用户取消")), actor.toString(), runId, tenant());
            resp.setReply("已取消，本次没有修改任何数据。");
            return resp;
        }
        Map<?, ?> params = JsonUtils.parseObject(String.valueOf(action.get("input_snapshot")), Map.class);
        try {
            Map<String, Object> result = new TransactionTemplate(transactionManager).execute(status -> {
                // 先抢占待确认状态，防止同一预览被重复执行
                int claimed = jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='confirmed', confirmed_by=?, confirmed_time=NOW(),"
                        + " started_time=NOW(), updater=? WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'",
                        actor, actor.toString(), actionId, tenant());
                if (claimed != 1) {
                    throw exception(AI_ACTION_INVALID);
                }
                Map<String, Object> output = execute(toolCode, params, resp);
                jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='succeeded', output_snapshot=?, ended_time=NOW(), updater=?"
                        + " WHERE id=? AND tenant_id=?", JsonUtils.toJsonString(output), actor.toString(), actionId, tenant());
                Object opportunityId = output.get("opportunityId");
                jdbcTemplate.update("UPDATE channel_ai_run SET adoption_status='accepted', adopted_by=?, adopted_time=NOW(), adoption_result=?,"
                                + " opportunity_id=COALESCE(NULLIF(opportunity_id,0),?), updater=? WHERE id=? AND tenant_id=?",
                        actor, JsonUtils.toJsonString(output), opportunityId == null ? 0L : opportunityId, actor.toString(), runId, tenant());
                return output;
            });
            resp.setData(result);
            return resp;
        } catch (ServiceException error) {
            if (!Objects.equals(error.getCode(), AI_ACTION_INVALID.getCode())) {
                jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='failed', error_summary=?, ended_time=NOW(), updater=?"
                        + " WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'",
                        StrUtil.maxLength(error.getMessage(), 500), actor.toString(), actionId, tenant());
            }
            throw error;
        }
    }

    public List<ChannelMobileProjectVO> listProjects() {
        businessGuard.requirePermission("channel:assistant:query");
        Long tenant = tenant();
        String vis = businessGuard.visibility("op", false);
        String sql = "SELECT p.id, p.code, p.name, p.status, op.name AS opportunity_name,"
                + " (SELECT COALESCE(SUM(" + ChannelAmountSql.EFFECTIVE_AMOUNT + "),0) FROM channel_contract c WHERE c.opportunity_id=p.opportunity_id"
                + "   AND c.kind='own' AND c.status IN ('signed','terminated') AND c.tenant_id=p.tenant_id AND c.deleted=0) AS own_amount,"
                + " (SELECT COALESCE(SUM(pl.amount),0) FROM channel_receivable_plan pl JOIN channel_contract c ON c.id=pl.contract_id"
                + "   AND c.tenant_id=pl.tenant_id AND c.deleted=0 AND c.kind='own' WHERE c.opportunity_id=p.opportunity_id"
                + "   AND pl.status='active' AND pl.tenant_id=p.tenant_id AND pl.deleted=0) AS receivable_amount,"
                + " (SELECT COALESCE(SUM(a.amount),0) FROM channel_receipt_allocation a JOIN channel_receivable_plan pl ON pl.id=a.receivable_plan_id"
                + "   AND pl.tenant_id=a.tenant_id AND pl.deleted=0 JOIN channel_contract c ON c.id=pl.contract_id AND c.tenant_id=pl.tenant_id"
                + "   AND c.deleted=0 AND c.kind='own' WHERE c.opportunity_id=p.opportunity_id AND a.status='active'"
                + "   AND a.tenant_id=p.tenant_id AND a.deleted=0) AS received_amount"
                + " FROM channel_project p JOIN channel_opportunity op ON op.id=p.opportunity_id"
                + "   AND op.tenant_id=p.tenant_id AND op.deleted=0"
                + " WHERE p.tenant_id=? AND p.deleted=0 AND " + vis + " ORDER BY p.id DESC";
        return jdbcTemplate.query(sql, (rs, rowNum) -> {
            ChannelMobileProjectVO vo = new ChannelMobileProjectVO();
            vo.setId(rs.getLong("id"));
            vo.setCode(rs.getString("code"));
            vo.setName(rs.getString("name"));
            vo.setStatus(rs.getString("status"));
            vo.setOpportunityName(rs.getString("opportunity_name"));
            BigDecimal own = nz(rs.getBigDecimal("own_amount"));
            BigDecimal receivable = nz(rs.getBigDecimal("receivable_amount"));
            BigDecimal received = nz(rs.getBigDecimal("received_amount"));
            vo.setOwnContractAmount(own);
            vo.setReceivableAmount(receivable);
            vo.setReceivedAmount(received);
            vo.setUnpaidAmount(receivable.subtract(received).max(BigDecimal.ZERO));
            return vo;
        }, tenant);
    }

    // ============================== 写操作：预览 ==============================

    private void previewCreateOpportunity(ChatContext context, ChannelMobileChatRespVO resp) {
        businessGuard.requirePermission("channel:opportunity:create");
        String name = extractName(context.message);
        if (StrUtil.isBlank(name) || name.length() < 2) {
            resp.setReply("请告诉我要创建的商机名称，例如：帮我新增一个“某某ERP项目”商机。");
            return;
        }
        name = StrUtil.sub(name, 0, 60);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("name", name);
        context.pendingAction = new PendingDraft(ACTION_CREATE_OPPORTUNITY, null, params,
                "新增商机", List.of("名称：" + name, "负责人：你本人", "阶段：新建", "币种：CNY"));
        resp.setReply("请确认是否新增以下商机：");
    }

    private void previewAdjustVersion(ChatContext context, ChannelMobileChatRespVO resp) {
        String message = context.message;
        boolean solution = message.contains("方案");
        boolean quote = message.contains("报价");
        if (solution == quote) {
            resp.setReply("请说明要处理的是方案版本还是报价版本，例如：把“某某ERP项目”的报价版本发送给客户。");
            return;
        }
        boolean sending = containsAny(message, "发送", "发出", "发给", "已发送");
        if (!sending && containsAny(message, "确认", "通过", "驳回", "拒绝")) {
            resp.setReply("方案/报价的确认或驳回需要记录客户联系人和确认依据，请在管理端「商机详情 → "
                    + (solution ? "方案" : "报价") + "」中操作。");
            return;
        }
        if (!sending) {
            resp.setReply("移动端目前只支持把草稿版本标记为“已发送”，例如：把“某某ERP项目”的方案版本发送给客户。");
            return;
        }
        businessGuard.requirePermission(solution ? "channel:solution-version:change-status" : "channel:quote-version:change-status");
        String keyword = extractQuoted(message);
        if (context.opportunityId == null && StrUtil.isBlank(keyword)) {
            resp.setReply("请用引号写明商机名称，例如：把“某某ERP项目”的" + (solution ? "方案" : "报价") + "版本发送给客户。");
            return;
        }
        List<Map<String, Object>> versions = findDraftVersions(solution, context.opportunityId, keyword);
        if (versions.isEmpty()) {
            resp.setReply("没有找到你有权操作的" + (solution ? "方案" : "报价") + "草稿版本。");
            return;
        }
        long opportunities = versions.stream().map(row -> row.get("opportunity_id")).distinct().count();
        if (opportunities > 1) {
            List<String> names = versions.stream().map(row -> "“" + row.get("opportunity_name") + "”").distinct().limit(5).toList();
            resp.setReply("匹配到多个商机：" + String.join("、", names) + "，请写出完整的商机名称。");
            return;
        }
        Map<String, Object> version = versions.get(0);
        Long opportunityId = ((Number) version.get("opportunity_id")).longValue();
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("kind", solution ? "solution" : "quote");
        params.put("id", ((Number) version.get("id")).longValue());
        params.put("lockVersion", ((Number) version.get("lock_version")).intValue());
        params.put("versionNo", version.get("version_no"));
        params.put("opportunityId", opportunityId);
        List<String> lines = new ArrayList<>();
        lines.add("商机：" + version.get("opportunity_name"));
        lines.add((solution ? "方案" : "报价") + "版本：v" + version.get("version_no")
                + (version.get("title") == null ? "" : " · " + version.get("title")));
        lines.add("状态：草稿 → 已发送（发送后内容冻结）");
        context.opportunityId = opportunityId;
        context.pendingAction = new PendingDraft(ACTION_SEND_VERSION, opportunityId, params,
                "发送" + (solution ? "方案" : "报价") + "版本", lines);
        resp.setReply("请确认是否把以下版本标记为已发送：");
    }

    private void previewFollowUp(ChatContext context, ChannelMobileChatRespVO resp) {
        if (context.opportunityId == null) {
            resp.setReply("请先在「商机」里选中要记录的商机，再告诉我跟进内容，例如：记跟进：今天电话沟通了预算，下一步：周五发方案。");
            return;
        }
        businessGuard.requirePermission("channel:follow-up:create");
        businessGuard.requireOpportunity(context.opportunityId, true);
        FollowUpDraft draft = parseFollowUp(context.message);
        if (StrUtil.isBlank(draft.content())) {
            resp.setReply("请补充本次跟进的沟通内容。");
            return;
        }
        String name = jdbcTemplate.queryForObject("SELECT name FROM channel_opportunity WHERE id=? AND tenant_id=?",
                String.class, context.opportunityId, tenant());
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("opportunityId", context.opportunityId);
        params.put("method", draft.method());
        params.put("content", draft.content());
        params.put("nextAction", draft.nextAction());
        params.put("occurredTime", System.currentTimeMillis());
        List<String> lines = new ArrayList<>();
        lines.add("商机：" + name);
        lines.add("方式：" + methodText(draft.method()));
        lines.add("内容：" + StrUtil.maxLength(draft.content(), 120));
        if (StrUtil.isNotBlank(draft.nextAction())) {
            lines.add("下一步：" + draft.nextAction());
        }
        context.pendingAction = new PendingDraft(ACTION_CREATE_FOLLOW_UP, context.opportunityId, params, "记录跟进", lines);
        resp.setReply("请确认是否记录以下跟进：");
    }

    /** 从口语中拆出跟进方式、内容和下一步（规则解析，用户确认前可在预览中核对） */
    public static FollowUpDraft parseFollowUp(String message) {
        String text = message.replaceFirst("^\\s*(帮我)?(记一下|记录一下|记跟进|记录跟进|跟进记录|记个跟进|记录)[：:，,\\s]*", "").trim();
        String nextAction = null;
        Matcher next = Pattern.compile("(?s)(下一步|下步|接下来|后续)[：:，,\\s]*(.+)$").matcher(text);
        if (next.find()) {
            nextAction = StrUtil.maxLength(next.group(2).trim(), 200);
            text = text.substring(0, next.start()).replaceAll("[，,。；;\\s]+$", "").trim();
        }
        String method = containsAny(text, "电话", "通话", "打给") ? "phone"
                : containsAny(text, "微信", "聊天", "钉钉", "企微") ? "chat"
                : containsAny(text, "拜访", "见面", "会议", "开会", "面谈", "上门") ? "meeting"
                : containsAny(text, "邮件", "邮箱") ? "email" : "other";
        return new FollowUpDraft(method, text, nextAction);
    }

    private static String methodText(String method) {
        return switch (method) {
            case "phone" -> "电话";
            case "chat" -> "即时消息";
            case "meeting" -> "会议/拜访";
            case "email" -> "邮件";
            default -> "其他";
        };
    }

    public record FollowUpDraft(String method, String content, String nextAction) {
    }

    // ============================== 写操作：确认后执行 ==============================

    private Map<String, Object> execute(String toolCode, Map<?, ?> params, ChannelMobileChatRespVO resp) {
        switch (toolCode) {
            case ACTION_CREATE_OPPORTUNITY -> {
                String name = String.valueOf(params.get("name"));
                OpportunitySaveReqVO req = new OpportunitySaveReqVO();
                req.setCode(nextOpportunityCode());
                req.setName(name);
                req.setOwnerUserId(businessGuard.actor());
                req.setCurrency("CNY");
                Long id = opportunityService.createOpportunity(req);
                resp.setReply("已创建商机【" + name + "】，负责人是你，当前阶段为“新建”。");
                resp.setSuggestions(List.of("看全部项目进展", "看已收未收"));
                return Map.of("opportunityId", id, "code", req.getCode(), "name", name);
            }
            case ACTION_SEND_VERSION -> {
                boolean solution = "solution".equals(params.get("kind"));
                ChannelStatusReqVO req = new ChannelStatusReqVO();
                req.setId(((Number) params.get("id")).longValue());
                req.setLockVersion(((Number) params.get("lockVersion")).intValue());
                req.setStatus("sent");
                if (solution) {
                    channelProposalService.changeSolutionStatus(req);
                } else {
                    channelProposalService.changeQuoteStatus(req);
                }
                resp.setReply("已把" + (solution ? "方案" : "报价") + "版本 v" + params.get("versionNo") + " 标记为“已发送”。");
                return Map.of("opportunityId", params.get("opportunityId"), "versionId", req.getId(), "status", "sent");
            }
            case ACTION_CREATE_FOLLOW_UP -> {
                FollowUpSaveReqVO req = new FollowUpSaveReqVO();
                req.setOpportunityId(((Number) params.get("opportunityId")).longValue());
                req.setMethod(String.valueOf(params.get("method")));
                req.setContent(String.valueOf(params.get("content")));
                req.setNextAction(params.get("nextAction") == null ? null : String.valueOf(params.get("nextAction")));
                req.setOccurredTime(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(((Number) params.get("occurredTime")).longValue()),
                        java.time.ZoneId.systemDefault()));
                Long id = followUpService.createFollowUp(req);
                resp.setReply("已记录跟进，商机的最后跟进时间已更新。");
                return Map.of("opportunityId", req.getOpportunityId(), "followUpId", id);
            }
            default -> throw exception(AI_ACTION_INVALID);
        }
    }

    private Map<String, Object> loadPendingAction(Long actionId, Long actor) {
        // 使用 JdbcTemplate 显式按发起人校验：移动端运行可能尚未关联商机，不能依赖按商机的数据权限
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT call_record.id, call_record.ai_run_id, call_record.tool_code,"
                + " call_record.input_snapshot, call_record.create_time FROM channel_ai_tool_call call_record"
                + " JOIN channel_ai_run run ON run.id=call_record.ai_run_id AND run.tenant_id=call_record.tenant_id AND run.deleted=0"
                + " WHERE call_record.id=? AND call_record.tenant_id=? AND call_record.deleted=0 AND call_record.operation='write'"
                + " AND call_record.status='awaiting_confirmation' AND run.actor_user_id=? AND run.agent_code=?",
                actionId, tenant(), actor, AGENT_MOBILE_CHAT);
        if (rows.isEmpty()) {
            throw exception(AI_ACTION_INVALID);
        }
        Map<String, Object> action = rows.get(0);
        Object created = action.get("create_time");
        LocalDateTime createTime = created instanceof java.sql.Timestamp timestamp ? timestamp.toLocalDateTime()
                : created instanceof LocalDateTime time ? time : null;
        if (createTime == null || createTime.plusMinutes(ACTION_EXPIRE_MINUTES).isBefore(LocalDateTime.now())) {
            jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='rejected', error_summary='预览已过期', ended_time=NOW()"
                    + " WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'", actionId, tenant());
            throw exception(AI_ACTION_INVALID);
        }
        return action;
    }

    // ============================== 查询 ==============================

    private void handleQueryAllProjects(ChannelMobileChatRespVO resp) {
        List<ChannelMobileProjectVO> projects = listProjects();
        resp.setData(projects);
        resp.setReply(projects.isEmpty() ? "当前没有项目。" : "共 " + projects.size() + " 个交付项目，明细见下方。");
    }

    private void handleQueryProjectProgress(String message, ChannelMobileChatRespVO resp) {
        String keyword = extractName(message);
        List<ChannelMobileProjectVO> matched = listProjects().stream()
                .filter(p -> StrUtil.isBlank(keyword) || StrUtil.contains(p.getName(), keyword)
                        || StrUtil.contains(p.getOpportunityName(), keyword))
                .toList();
        resp.setData(matched);
        if (matched.isEmpty()) {
            resp.setReply(StrUtil.isBlank(keyword) ? "当前没有项目。" : "没有找到与“" + keyword + "”相关的项目。");
        } else {
            resp.setReply("找到 " + matched.size() + " 个项目，见下方进展。");
        }
    }

    private void handleQueryReceivables(ChannelMobileChatRespVO resp) {
        ChannelAmountSummaryVO summary = amountService.summarize(null);
        BigDecimal receivable = nz(summary.getReceivableAmount());
        BigDecimal received = nz(summary.getReceivedAmount());
        BigDecimal unpaid = nz(summary.getUnpaidAmount());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receivableAmount", receivable);
        data.put("receivedAmount", received);
        data.put("unpaidAmount", unpaid);
        data.put("overdueAmount", nz(summary.getOverdueAmount()));
        resp.setData(data);
        resp.setReply("应收 " + amount(receivable) + " 元，已收 " + amount(received) + " 元，未收 " + amount(unpaid)
                + " 元；其中逾期 " + amount(nz(summary.getOverdueAmount())) + " 元。");
    }

    // ============================== 意图识别（LLM + 规则） ==============================

    private IntentDecision resolveIntent(String message) {
        IntentDecision llm = callModelForIntent(message);
        return llm != null ? llm : new IntentDecision(ruleIntent(message), null);
    }

    public static String ruleIntent(String message) {
        if (message.matches("(?s)^\\s*(帮我)?(记一下|记录一下|记跟进|记录跟进|跟进记录|记个跟进).*")) {
            return INTENT_RECORD_FOLLOW_UP;
        }
        if (message.contains("商机")
                && containsAny(message, "新增", "创建", "增加", "新建", "加一个", "建一个", "加个", "建个", "添加")) {
            return INTENT_CREATE_OPPORTUNITY;
        }
        if (containsAny(message, "全部项目", "所有项目", "项目列表", "全部进展", "所有进展")) {
            return INTENT_QUERY_ALL_PROJECTS;
        }
        if (containsAny(message, "已收", "未收", "回款", "应收", "到账", "收款")) {
            return INTENT_QUERY_RECEIVABLES;
        }
        if (message.contains("版本") && containsAny(message, "发送", "发出", "发给", "改成", "改为", "设为", "标记为", "调整为")) {
            return INTENT_ADJUST_VERSION;
        }
        if (containsAny(message, "附件", "上传", "补充附件")) {
            return INTENT_ADD_ATTACHMENT;
        }
        if (message.contains("项目") && containsAny(message, "进展", "进度", "状态", "情况")) {
            return INTENT_QUERY_PROJECT_PROGRESS;
        }
        return INTENT_UNKNOWN;
    }

    private IntentDecision callModelForIntent(String message) {
        try {
            AiModelDO model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            if (model == null) {
                return null;
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            List<Message> messages = new ArrayList<>();
            messages.add(new SystemMessage("你是移动端助手，负责把用户中文指令分类为意图，不执行任何操作。只输出 JSON："
                    + "{\"intent\":\"CREATE_OPPORTUNITY|QUERY_ALL_PROJECTS|QUERY_PROJECT_PROGRESS|QUERY_RECEIVABLES|ADJUST_VERSION|ADD_ATTACHMENT|RECORD_FOLLOW_UP|UNKNOWN\"}。"
                    + "RECORD_FOLLOW_UP 表示用户在描述一次与客户/渠道的沟通情况并希望记下来。"));
            messages.add(new UserMessage(message));
            ChatResponse response = chatModel.call(new Prompt(messages));
            String content = AiUtils.getChatResponseContent(response);
            if (StrUtil.isNotBlank(content)) {
                int start = content.indexOf('{');
                int end = content.lastIndexOf('}');
                if (start >= 0 && end > start) {
                    IntentResult result = JsonUtils.parseObject(content.substring(start, end + 1), IntentResult.class);
                    if (result != null && INTENTS.contains(result.getIntent())) {
                        return new IntentDecision(result.getIntent(), model.getId());
                    }
                }
            }
        } catch (Exception error) {
            log.warn("[callModelForIntent][意图识别调用失败，回退规则：{}]", error.getMessage());
        }
        return null;
    }

    // ============================== 留痕 ==============================

    private Long recordRun(IntentDecision decision, ChatContext context, ChannelMobileChatRespVO resp) {
        AiRunDO run = new AiRunDO();
        run.setOpportunityId(context.opportunityId == null ? 0L : context.opportunityId);
        run.setActorUserId(businessGuard.actor());
        run.setAgentCode(AGENT_MOBILE_CHAT);
        run.setModelId(decision.modelId == null ? 0L : decision.modelId);
        run.setPromptVersion(decision.modelId == null ? PROMPT_VERSION_RULE : PROMPT_VERSION_LLM);
        run.setInputReferences(JsonUtils.toJsonString(Map.of("intent", decision.intent, "message", context.message)));
        run.setOutputContent(resp.getReply());
        run.setOutputReferences(JsonUtils.toJsonString(Map.of("readOnly", context.pendingAction == null)));
        run.setStatus("succeeded");
        run.setAdoptionStatus("pending");
        run.setStartedTime(LocalDateTime.now());
        run.setEndedTime(LocalDateTime.now());
        aiRunMapper.insert(run);
        return run.getId();
    }

    private ChannelMobileChatRespVO.PendingAction recordPendingAction(Long runId, PendingDraft draft) {
        AiToolCallDO call = new AiToolCallDO();
        call.setAiRunId(runId);
        call.setSequenceNo(1);
        call.setToolCode(draft.toolCode);
        call.setOperation("write");
        call.setInputSnapshot(JsonUtils.toJsonString(draft.params));
        call.setPreviewSnapshot(JsonUtils.toJsonString(Map.of("title", draft.title, "lines", draft.lines)));
        call.setStatus("awaiting_confirmation");
        call.setRequestKey(UUID.randomUUID().toString());
        aiToolCallMapper.insert(call);
        ChannelMobileChatRespVO.PendingAction pending = new ChannelMobileChatRespVO.PendingAction();
        pending.setActionId(call.getId());
        pending.setActionType(draft.toolCode);
        pending.setTitle(draft.title);
        pending.setLines(draft.lines);
        pending.setExpireTime(LocalDateTime.now().plusMinutes(ACTION_EXPIRE_MINUTES));
        return pending;
    }

    // ============================== 工具 ==============================

    private List<Map<String, Object>> findDraftVersions(boolean solution, Long opportunityId, String keyword) {
        String table = solution ? "channel_solution_version" : "channel_quote_version";
        String title = solution ? "v.title" : "NULL";
        StringBuilder sql = new StringBuilder("SELECT v.id, v.version_no, v.lock_version, " + title + " AS title,"
                + " op.id AS opportunity_id, op.name AS opportunity_name FROM " + table + " v"
                + " JOIN channel_opportunity op ON op.id=v.opportunity_id AND op.tenant_id=v.tenant_id AND op.deleted=0"
                + " WHERE v.tenant_id=? AND v.deleted=0 AND v.status='draft' AND " + businessGuard.visibility("op", true));
        List<Object> args = new ArrayList<>();
        args.add(tenant());
        if (opportunityId != null) {
            sql.append(" AND op.id=?");
            args.add(opportunityId);
        }
        if (StrUtil.isNotBlank(keyword)) {
            sql.append(" AND op.name LIKE ?");
            args.add("%" + keyword + "%");
        }
        sql.append(" ORDER BY v.id DESC LIMIT 10");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    private String nextOpportunityCode() {
        return "OPP" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + RandomUtil.randomNumbers(4);
    }

    public static String extractQuoted(String message) {
        Matcher quoted = Pattern.compile("[\"“「『]([^\"”」』]+)[\"”」』]").matcher(message);
        return quoted.find() ? quoted.group(1).trim() : null;
    }

    public static String extractName(String message) {
        String quoted = extractQuoted(message);
        if (quoted != null) {
            return quoted;
        }
        Matcher named = Pattern.compile("(?:叫做|叫|名为|名称为|名称是|名字是)\\s*([^，。,.；;\\s]{2,40})").matcher(message);
        if (named.find()) {
            return named.group(1).trim();
        }
        return message.replaceAll("帮我|请|麻烦|新增|创建|增加|新建|添加|加一个|建一个|加个|建个|一个|一下|看看|查询|查看|的|商机|项目|进展|进度|状态|情况|吧|。|，|,|、|！|!", " ")
                .replaceAll("\\s+", "").trim();
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String amount(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private record IntentDecision(String intent, Long modelId) {
    }

    private static final class ChatContext {
        private final String message;
        private Long opportunityId;
        private PendingDraft pendingAction;

        private ChatContext(String message, Long opportunityId) {
            this.message = message;
            this.opportunityId = opportunityId;
        }
    }

    private record PendingDraft(String toolCode, Long opportunityId, Map<String, Object> params,
                                String title, List<String> lines) {
    }

    @Data
    static class IntentResult {
        private String intent;
    }
}
