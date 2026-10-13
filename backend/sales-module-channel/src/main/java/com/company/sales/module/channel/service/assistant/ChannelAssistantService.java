package com.company.sales.module.channel.service.assistant;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.assistant.vo.ChannelAssistantRespVO;
import com.company.sales.module.channel.controller.admin.dashboard.vo.ChannelDashboardRespVO;
import com.company.sales.module.channel.controller.admin.task.vo.ChannelRiskRespVO;
import com.company.sales.module.channel.dal.dataobject.airun.AiRunDO;
import com.company.sales.module.channel.dal.mysql.airun.AiRunMapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.dashboard.ChannelDashboardService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 渠道业务助手（只读）：跟进/催办助手与经营摘要助手。
 *
 * <p>当前采用确定性的规则引擎生成建议与摘要，并统一通过 {@code channel_ai_run} 留痕
 * （助手编码、提示词版本、输入输出引用、状态、采纳状态）。当配置了可用的大模型后，
 * 可在 {@link #generate} 中接入模型生成自然语言叙述，规则要点仍作为约束与兜底。
 */
@Service
public class ChannelAssistantService {

    /** 助手编码 */
    public static final String AGENT_FOLLOW_UP = "channel_followup";
    public static final String AGENT_SUMMARY = "channel_summary";
    /** 提示词版本 */
    private static final String PROMPT_VERSION = "rule-v1";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelReminderService reminderService;
    @Resource
    private ChannelDashboardService dashboardService;
    @Resource
    private AiRunMapper aiRunMapper;

    /**
     * 跟进/催办助手：基于商机当前数据给出下一步动作与风险要点。
     */
    public ChannelAssistantRespVO followUpAdvice(Long opportunityId) {
        businessGuard.requirePermission("channel:assistant:query");
        businessGuard.requireOpportunity(opportunityId, false);
        Long tenant = ChannelTenantContext.tenantId();

        Map<String, Object> context = new LinkedHashMap<>();
        Map<String, Object> opp = jdbcTemplate.queryForMap(
                "SELECT name,stage,owner_user_id,last_follow_up_time,next_follow_up_time,next_action"
                        + " FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                opportunityId, tenant);
        context.put("opportunity", opp);

        List<String> highlights = new ArrayList<>();
        // 风险（停滞/待反馈/催签/逾期/变更等）
        for (ChannelRiskRespVO risk : reminderService.risksForDashboard()) {
            if (opportunityId.equals(risk.getOpportunityId())) {
                highlights.add(risk.getTitle());
            }
        }
        // 待确认需求
        Long pendingRequirement = count(
                "SELECT COUNT(*) FROM channel_requirement WHERE opportunity_id=? AND status='pending' AND tenant_id=? AND deleted=0",
                opportunityId, tenant);
        if (pendingRequirement > 0) {
            highlights.add("有 " + pendingRequirement + " 条需求/问题待客户确认");
        }
        // 未确认变更
        Long openChange = count(
                "SELECT COUNT(*) FROM channel_change ch JOIN channel_project p ON p.id=ch.project_id AND p.tenant_id=ch.tenant_id"
                        + " WHERE p.opportunity_id=? AND ch.status IN ('draft','assessing','pending_confirmation') AND ch.tenant_id=? AND ch.deleted=0",
                opportunityId, tenant);
        if (openChange > 0) {
            highlights.add("有 " + openChange + " 条变更未完成评估/确认，暂不纳入交付范围");
        }
        // 逾期未收
        BigDecimal overdue = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(p.amount - COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a"
                        + " WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id AND a.deleted=0 AND a.status='active'),0)),0)"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " AND c.deleted=0 AND c.kind='own'"
                        + " WHERE c.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active'"
                        + " AND p.due_date IS NOT NULL AND p.due_date < CURRENT_DATE",
                BigDecimal.class, opportunityId, tenant);
        if (overdue != null && overdue.signum() > 0) {
            highlights.add("存在逾期未收 " + overdue.setScale(2, java.math.RoundingMode.HALF_UP) + " 元，建议尽快催收");
        }
        if (highlights.isEmpty()) {
            highlights.add("暂无突出风险，按既定计划推进下一步跟进");
        }
        context.put("highlights", highlights);

        String content = buildFollowUpText(opp, highlights);
        Long runId = recordRun(opportunityId, AGENT_FOLLOW_UP, context, content, highlights);
        return buildResp(runId, AGENT_FOLLOW_UP, content, highlights);
    }

    /**
     * 经营摘要助手：基于经营看板数据生成一句话经营摘要与要点。
     */
    public ChannelAssistantRespVO businessSummary() {
        businessGuard.requirePermission("channel:assistant:query");
        ChannelDashboardRespVO summary = dashboardService.summary();

        List<String> highlights = new ArrayList<>();
        highlights.add("商机 " + nz(summary.getOpportunityCount()) + " 个，其中活跃 " + nz(summary.getActiveOpportunityCount()) + " 个");
        highlights.add("本方合同额 " + amount(summary.getOwnContractAmount()) + " 元");
        highlights.add("应收 " + amount(summary.getReceivableAmount()) + " 元，已收 " + amount(summary.getReceivedAmount()) + " 元");
        if (summary.getOverdueAmount() != null && summary.getOverdueAmount().signum() > 0) {
            highlights.add("逾期未收 " + amount(summary.getOverdueAmount()) + " 元，需重点催收");
        }
        if (summary.getRiskCounts() != null && !summary.getRiskCounts().isEmpty()) {
            StringBuilder risk = new StringBuilder("风险待办：");
            summary.getRiskCounts().forEach((kind, count) -> risk.append(kindText(kind)).append(" ").append(count).append("；"));
            highlights.add(risk.toString());
        }

        Map<String, Object> context = new LinkedHashMap<>();
        context.put("opportunityCount", summary.getOpportunityCount());
        context.put("activeOpportunityCount", summary.getActiveOpportunityCount());
        context.put("ownContractAmount", summary.getOwnContractAmount());
        context.put("receivableAmount", summary.getReceivableAmount());
        context.put("receivedAmount", summary.getReceivedAmount());
        context.put("overdueAmount", summary.getOverdueAmount());
        context.put("riskCounts", summary.getRiskCounts());

        String content = buildSummaryText(highlights);
        Long runId = recordRun(null, AGENT_SUMMARY, context, content, highlights);
        return buildResp(runId, AGENT_SUMMARY, content, highlights);
    }

    private String buildFollowUpText(Map<String, Object> opp, List<String> highlights) {
        StringBuilder text = new StringBuilder();
        text.append("【").append(opp.get("name")).append("】当前阶段：").append(stageText(String.valueOf(opp.get("stage")))).append("。");
        text.append("建议关注以下 ").append(highlights.size()).append(" 项：");
        for (int i = 0; i < highlights.size(); i++) {
            text.append("\n").append(i + 1).append(". ").append(highlights.get(i));
        }
        return text.toString();
    }

    private String buildSummaryText(List<String> highlights) {
        StringBuilder text = new StringBuilder("经营摘要：");
        text.append(String.join("；", highlights)).append("。");
        return text.toString();
    }

    private Long recordRun(Long opportunityId, String agentCode, Object inputRefs, String output, List<String> highlights) {
        AiRunDO run = new AiRunDO();
        // opportunity_id / model_id 为非空列：经营摘要无具体商机用 0 表示；未接入大模型用 0 表示
        run.setOpportunityId(opportunityId == null ? 0L : opportunityId);
        run.setActorUserId(businessGuard.actor());
        run.setAgentCode(agentCode);
        run.setModelId(0L);
        run.setPromptVersion(PROMPT_VERSION);
        run.setInputReferences(JsonUtils.toJsonString(inputRefs));
        run.setOutputContent(output);
        run.setOutputReferences(JsonUtils.toJsonString(highlights));
        run.setStatus("succeeded");
        run.setAdoptionStatus("pending");
        run.setStartedTime(LocalDateTime.now());
        run.setEndedTime(LocalDateTime.now());
        aiRunMapper.insert(run);
        return run.getId();
    }

    private ChannelAssistantRespVO buildResp(Long runId, String agentCode, String content, List<String> highlights) {
        ChannelAssistantRespVO resp = new ChannelAssistantRespVO();
        resp.setRunId(runId);
        resp.setAgentCode(agentCode);
        resp.setContent(content);
        resp.setHighlights(highlights);
        resp.setGeneratedTime(LocalDateTime.now());
        return resp;
    }

    private Long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value;
    }

    private String amount(BigDecimal value) {
        return value == null ? "0.00" : value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    private String nz(Long value) {
        return String.valueOf(value == null ? 0 : value);
    }

    private String stageText(String stage) {
        return switch (stage == null ? "" : stage) {
            case "new" -> "新建";
            case "discovery" -> "需求沟通";
            case "proposal" -> "方案迭代";
            case "quotation" -> "报价";
            case "negotiation" -> "招标/谈判";
            case "won" -> "赢单";
            case "lost" -> "丢单";
            default -> stage;
        };
    }

    private String kindText(String kind) {
        return switch (kind == null ? "" : kind) {
            case "stale_opportunity" -> "商机停滞";
            case "solution_feedback" -> "方案无反馈";
            case "quote_feedback" -> "报价无反馈";
            case "own_contract_unsigned" -> "本方合同未签";
            case "overdue_receivable" -> "逾期回款";
            case "unconfirmed_change" -> "变更未确认";
            default -> kind;
        };
    }
}
