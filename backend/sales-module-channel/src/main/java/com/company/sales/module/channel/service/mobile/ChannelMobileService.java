package com.company.sales.module.channel.service.mobile;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.ai.dal.dataobject.model.AiModelDO;
import com.company.sales.module.ai.enums.model.AiModelTypeEnum;
import com.company.sales.module.ai.service.model.AiModelService;
import com.company.sales.module.ai.util.AiUtils;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileChatRespVO;
import com.company.sales.module.channel.controller.admin.mobile.vo.ChannelMobileProjectVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 移动端业务助手：用自然语言完成常见操作与查询。
 *
 * <p>意图识别优先调用 Yudao AI 默认对话模型（返回 JSON），未配置或失败时回退关键词规则引擎。
 * 支持：创建商机、调整方案/报价版本状态、查询项目进展、查询全部项目、查询已收/未收。
 * 所有操作复用现有 Service（含权限、租户、数据权限校验），并写入 {@code channel_ai_run} 留痕。
 */
@Slf4j
@Service
public class ChannelMobileService {

    public static final String AGENT_MOBILE_CHAT = "channel_mobile_chat";

    private static final String INTENT_CREATE_OPPORTUNITY = "CREATE_OPPORTUNITY";
    private static final String INTENT_QUERY_ALL_PROJECTS = "QUERY_ALL_PROJECTS";
    private static final String INTENT_QUERY_PROJECT_PROGRESS = "QUERY_PROJECT_PROGRESS";
    private static final String INTENT_QUERY_RECEIVABLES = "QUERY_RECEIVABLES";
    private static final String INTENT_ADJUST_VERSION = "ADJUST_VERSION";
    private static final String INTENT_ADD_ATTACHMENT = "ADD_ATTACHMENT";
    private static final String INTENT_UNKNOWN = "UNKNOWN";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDashboardService dashboardService;
    @Resource
    private OpportunityService opportunityService;
    @Resource
    private ChannelProposalService channelProposalService;
    @Resource
    private AiRunMapper aiRunMapper;
    @Resource
    private AiModelService aiModelService;

    public ChannelMobileChatRespVO chat(String message) {
        businessGuard.requirePermission("channel:assistant:query");
        String intent = resolveIntent(message);
        ChannelMobileChatRespVO resp = new ChannelMobileChatRespVO();
        resp.setIntent(intent);
        switch (intent) {
            case INTENT_CREATE_OPPORTUNITY -> handleCreateOpportunity(message, resp);
            case INTENT_QUERY_ALL_PROJECTS -> handleQueryAllProjects(resp);
            case INTENT_QUERY_PROJECT_PROGRESS -> handleQueryProjectProgress(message, resp);
            case INTENT_QUERY_RECEIVABLES -> handleQueryReceivables(resp);
            case INTENT_ADJUST_VERSION -> handleAdjustVersion(message, resp);
            case INTENT_ADD_ATTACHMENT -> {
                resp.setReply("补充附件请在业务详情页操作：进入「商机/合同/到账」详情，在“附件”处上传即可。");
                resp.setSuggestions(List.of("查看全部项目进展", "看已收未收"));
            }
            default -> {
                resp.setReply("我可以帮你：新增商机、调整方案/报价版本、查看项目进展、查看全部项目、查看已收未收。请换个说法试试。");
                resp.setSuggestions(List.of("帮我新增一个商机", "看全部项目进展", "看已收未收"));
            }
        }
        recordRun(intent, message, resp.getReply());
        return resp;
    }

    public List<ChannelMobileProjectVO> listProjects() {
        businessGuard.requirePermission("channel:assistant:query");
        Long tenant = ChannelTenantContext.tenantId();
        String vis = businessGuard.visibility("op", false);
        String sql = "SELECT p.id, p.code, p.name, p.status, op.name AS opportunity_name,"
                + " (SELECT COALESCE(SUM(c.amount),0) FROM channel_contract c WHERE c.opportunity_id=p.opportunity_id"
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

    // ============================== 意图处理 ==============================

    private void handleCreateOpportunity(String message, ChannelMobileChatRespVO resp) {
        String name = extractName(message);
        if (StrUtil.isBlank(name)) {
            resp.setReply("请告诉我要创建的商机名称，例如：帮我新增一个“某某ERP项目”商机。");
            return;
        }
        OpportunitySaveReqVO req = new OpportunitySaveReqVO();
        req.setCode("OPP" + System.currentTimeMillis());
        req.setName(name);
        req.setOwnerUserId(businessGuard.actor());
        req.setCurrency("CNY");
        Long id = opportunityService.createOpportunity(req);
        resp.setReply("已为你创建商机【" + name + "】，负责人是你，当前阶段为“新建”。");
        resp.setData(Map.of("opportunityId", id, "name", name));
        resp.setSuggestions(List.of("看全部项目进展", "看已收未收"));
    }

    private void handleQueryAllProjects(ChannelMobileChatRespVO resp) {
        List<ChannelMobileProjectVO> projects = listProjects();
        resp.setData(projects);
        if (projects.isEmpty()) {
            resp.setReply("当前没有项目。");
        } else {
            resp.setReply("共 " + projects.size() + " 个交付项目，明细见下方。");
        }
    }

    private void handleQueryProjectProgress(String message, ChannelMobileChatRespVO resp) {
        String keyword = extractName(message);
        List<ChannelMobileProjectVO> projects = listProjects();
        List<ChannelMobileProjectVO> matched = projects.stream()
                .filter(p -> StrUtil.isBlank(keyword) || p.getName().contains(keyword) || StrUtil.toStringOrNull(p.getOpportunityName()).contains(keyword))
                .toList();
        resp.setData(matched);
        if (matched.isEmpty()) {
            resp.setReply(StrUtil.isBlank(keyword) ? "当前没有项目。" : "没有找到与“" + keyword + "”相关的项目。");
        } else {
            resp.setReply("找到 " + matched.size() + " 个项目，见下方进展。");
        }
    }

    private void handleQueryReceivables(ChannelMobileChatRespVO resp) {
        ChannelDashboardRespVO summary = dashboardService.summary();
        BigDecimal receivable = nz(summary.getReceivableAmount());
        BigDecimal received = nz(summary.getReceivedAmount());
        BigDecimal unpaid = receivable.subtract(received).max(BigDecimal.ZERO);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("receivableAmount", receivable);
        data.put("receivedAmount", received);
        data.put("unpaidAmount", unpaid);
        data.put("overdueAmount", nz(summary.getOverdueAmount()));
        resp.setData(data);
        resp.setReply("应收 " + amount(receivable) + " 元，已收 " + amount(received) + " 元，未收 " + amount(unpaid)
                + " 元；其中逾期 " + amount(nz(summary.getOverdueAmount())) + " 元。");
    }

    private void handleAdjustVersion(String message, ChannelMobileChatRespVO resp) {
        boolean solution = message.contains("方案");
        boolean quote = message.contains("报价");
        String target = extractTargetStatus(message);
        if (!solution && !quote) {
            resp.setReply("请说明要调整的是方案版本还是报价版本，以及目标状态（草稿/已发送/已确认）。");
            return;
        }
        if (target == null) {
            resp.setReply("请说明目标状态（草稿/已发送/已确认）。");
            return;
        }
        String keyword = extractName(message);
        Map<String, Object> version = findLatestVersion(solution, keyword);
        if (version == null) {
            resp.setReply("没有找到可调整的" + (solution ? "方案" : "报价") + "版本。");
            return;
        }
        Long id = ((Number) version.get("id")).longValue();
        int lockVersion = ((Number) version.get("lock_version")).intValue();
        ChannelStatusReqVO req = new ChannelStatusReqVO();
        req.setId(id);
        req.setLockVersion(lockVersion);
        req.setStatus(target);
        if ("confirmed".equals(target)) {
            req.setConfirmationEvidence("移动端 AI 助手调整");
        }
        if (solution) {
            channelProposalService.changeSolutionStatus(req);
        } else {
            channelProposalService.changeQuoteStatus(req);
        }
        resp.setReply("已把" + (solution ? "方案" : "报价") + "版本 v" + version.get("version_no") + " 调整为“" + statusText(target) + "”。");
        resp.setData(Map.of("id", id, "status", target));
    }

    // ============================== 意图识别（LLM + 规则） ==============================

    private String resolveIntent(String message) {
        IntentResult llm = callModelForIntent(message);
        if (llm != null && StrUtil.isNotBlank(llm.getIntent())) {
            return llm.getIntent();
        }
        return ruleIntent(message);
    }

    private String ruleIntent(String message) {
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
        if (message.contains("版本") && containsAny(message, "调整", "改", "设为", "确认", "发送", "草稿")) {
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

    private IntentResult callModelForIntent(String message) {
        try {
            AiModelDO model = aiModelService.getRequiredDefaultModel(AiModelTypeEnum.CHAT.getType());
            if (model == null) {
                return null;
            }
            ChatModel chatModel = aiModelService.getChatModel(model.getId());
            List<Message> messages = new ArrayList<>();
            messages.add(new SystemMessage("你是移动端助手，负责把用户中文指令分类为意图。只输出 JSON："
                    + "{\"intent\":\"CREATE_OPPORTUNITY|QUERY_ALL_PROJECTS|QUERY_PROJECT_PROGRESS|QUERY_RECEIVABLES|ADJUST_VERSION|ADD_ATTACHMENT|UNKNOWN\"}。"));
            messages.add(new UserMessage(message));
            ChatResponse response = chatModel.call(new Prompt(messages));
            String content = AiUtils.getChatResponseContent(response);
            if (StrUtil.isNotBlank(content)) {
                int start = content.indexOf('{');
                int end = content.lastIndexOf('}');
                if (start >= 0 && end > start) {
                    return JsonUtils.parseObject(content.substring(start, end + 1), IntentResult.class);
                }
            }
        } catch (Exception error) {
            log.warn("[callModelForIntent][意图识别调用失败，回退规则：{}]", error.getMessage());
        }
        return null;
    }

    // ============================== 工具 ==============================

    private Map<String, Object> findLatestVersion(boolean solution, String keyword) {
        Long tenant = ChannelTenantContext.tenantId();
        String table = solution ? "channel_solution_version" : "channel_quote_version";
        String sql = "SELECT v.id, v.version_no, v.lock_version FROM " + table + " v"
                + " JOIN channel_opportunity op ON op.id=v.opportunity_id AND op.tenant_id=v.tenant_id AND op.deleted=0"
                + " WHERE v.tenant_id=? AND v.deleted=0"
                + (StrUtil.isBlank(keyword) ? "" : " AND (op.name LIKE ? OR v.title LIKE ?)")
                + " ORDER BY v.id DESC LIMIT 1";
        List<Map<String, Object>> rows = StrUtil.isBlank(keyword)
                ? jdbcTemplate.queryForList(sql, tenant)
                : jdbcTemplate.queryForList(sql, tenant, "%" + keyword + "%", "%" + keyword + "%");
        return rows.isEmpty() ? null : rows.get(0);
    }

    private void recordRun(String intent, String input, String output) {
        try {
            AiRunDO run = new AiRunDO();
            run.setOpportunityId(0L);
            run.setActorUserId(businessGuard.actor());
            run.setAgentCode(AGENT_MOBILE_CHAT);
            run.setModelId(0L);
            run.setPromptVersion("mobile-v1");
            run.setInputReferences(JsonUtils.toJsonString(Map.of("intent", intent, "message", input)));
            run.setOutputContent(output);
            run.setOutputReferences(JsonUtils.toJsonString(List.of()));
            run.setStatus("succeeded");
            run.setAdoptionStatus("pending");
            run.setStartedTime(LocalDateTime.now());
            run.setEndedTime(LocalDateTime.now());
            aiRunMapper.insert(run);
        } catch (Exception error) {
            log.warn("[recordRun][移动端对话留痕失败：{}]", error.getMessage());
        }
    }

    private String extractName(String message) {
        Matcher quoted = Pattern.compile("[\"“]([^\"”]+)[\"”]").matcher(message);
        if (quoted.find()) {
            return quoted.group(1).trim();
        }
        Matcher named = Pattern.compile("[叫名为称]\\s*([^，。,.；;\\s]{2,40})").matcher(message);
        if (named.find()) {
            return named.group(1).trim();
        }
        return message.replaceAll("帮我|请|麻烦|新增|创建|增加|新建|一个|下|看看|查询|查看|的|商机|项目|进展|进度|状态|情况|调整|版本|改成|改为|设为|方案|报价|吧|。|，|,|、", " ").trim();
    }

    private String extractTargetStatus(String message) {
        if (containsAny(message, "已确认", "确认")) {
            return "confirmed";
        }
        if (containsAny(message, "已发送", "发送", "发出")) {
            return "sent";
        }
        if (containsAny(message, "草稿", "草")) {
            return "draft";
        }
        return null;
    }

    private boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String amount(BigDecimal value) {
        return nz(value).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String statusText(String status) {
        return switch (status) {
            case "draft" -> "草稿";
            case "sent" -> "已发送";
            case "confirmed" -> "已确认";
            default -> status;
        };
    }

    @Data
    static class IntentResult {
        private String intent;
    }
}
