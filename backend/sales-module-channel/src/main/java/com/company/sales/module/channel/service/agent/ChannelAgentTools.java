package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO.Field;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineReqVO;
import com.company.sales.module.channel.controller.admin.pipeline.vo.ChannelPipelineRespVO;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.module.channel.service.common.ChannelRowUtils;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.time.LocalDateTime;
import java.util.*;

import static com.company.sales.module.channel.service.agent.ChannelAgentActionService.*;

/**
 * 助手可调用的业务工具（每次对话新建一个实例，记录本轮产生的卡片与调用序号）。
 *
 * <p>读工具直接查询（按当前用户数据权限）；写工具名以 propose_ 开头，只生成待确认卡片，不改数据。
 * 工具出错时返回中文错误说明给模型，而不是抛异常中断对话。
 */
public class ChannelAgentTools {

    private final ChannelAgentService agent;
    private final Long runId;
    private final Long contextOpportunityId;
    private final List<AgentChatRespVO.Card> cards = new ArrayList<>();
    private int sequence = 0;

    ChannelAgentTools(ChannelAgentService agent, Long runId, Long contextOpportunityId) {
        this.agent = agent;
        this.runId = runId;
        this.contextOpportunityId = contextOpportunityId;
    }

    List<AgentChatRespVO.Card> cards() {
        return cards;
    }

    // ============================== 读工具 ==============================

    @Tool(name = "query_pipeline", description = "按固定业务口径查询卡在某一步的项目。type 取值："
            + "unsigned_contract=报价/谈判/赢单但还没签本方合同；pending_sign=本方合同待签；signed_not_invoiced=签了合同还没开完票；"
            + "invoiced_not_received=开了票还没收到款；overdue_receivable=应收逾期未收；unplanned_receivable=签了合同没排满应收计划；"
            + "stale_opportunity=很久没跟进的商机。结果会以表格卡片展示给用户，你只需概括数量、合计金额和最需要关注的几项。")
    public String queryPipeline(
            @ToolParam(description = "查询类型，见工具说明") String type,
            @ToolParam(description = "是否只看当前用户负责的，用户说“我的”时为 true", required = false) Boolean mine,
            @ToolParam(description = "商机名称关键字，可空", required = false) String keyword,
            @ToolParam(description = "停滞天数阈值，仅 stale_opportunity，默认 14", required = false) Integer days) {
        return call("query_pipeline", Map.of("type", String.valueOf(type)), () -> {
            ChannelPipelineReqVO request = new ChannelPipelineReqVO();
            request.setType(type);
            request.setMine(mine);
            request.setKeyword(keyword);
            request.setDays(days);
            ChannelPipelineRespVO result = agent.pipelineQueryService.query(request);
            card("pipeline", result);
            List<Map<String, Object>> top = result.getRows().stream().limit(8).map(row -> {
                Map<String, Object> brief = new LinkedHashMap<>();
                result.getColumns().keySet().forEach(key -> brief.put(result.getColumns().get(key), row.get(key)));
                return brief;
            }).toList();
            return Map.of("title", result.getTitle(), "count", result.getCount(), result.getAmountLabel() + "合计", result.getTotalAmount(),
                    "前几条", top, "口径", result.getDefinition());
        });
    }

    @Tool(name = "search_opportunities", description = "按名称关键字搜索商机，返回编号、名称、阶段、负责人、下一步。用户提到某个项目/商机名称时先用它找到 opportunityId。")
    public String searchOpportunities(
            @ToolParam(description = "名称关键字，可空表示最近更新的") String keyword,
            @ToolParam(description = "是否只看当前用户负责的", required = false) Boolean mine) {
        return call("search_opportunities", Map.of("keyword", String.valueOf(keyword)), () -> {
            List<Map<String, Object>> rows = agent.mobileQueryService.opportunities(keyword, mine, 10);
            if (!rows.isEmpty()) {
                card("opportunities", rows);
            }
            return rows;
        });
    }

    @Tool(name = "get_opportunity", description = "获取一个商机的详情：阶段、金额口径（合同/开票/回款）、最近跟进、待办、待确认需求数、联系人。")
    public String getOpportunity(@ToolParam(description = "商机编号") Long opportunityId) {
        return call("get_opportunity", Map.of("opportunityId", String.valueOf(opportunityId)), () -> {
            Map<String, Object> detail = agent.mobileQueryService.opportunity(opportunityId);
            card("opportunity", detail);
            return detail;
        });
    }

    @Tool(name = "list_receivable_plans", description = "列出某个商机下本方合同的应收计划，含每期金额、到期日、已开票、已收款，用于开票或回款相关操作前定位期次。")
    public String listReceivablePlans(@ToolParam(description = "商机编号") Long opportunityId) {
        return call("list_receivable_plans", Map.of("opportunityId", String.valueOf(opportunityId)), () -> {
            agent.businessGuard.requireOpportunity(opportunityId, false);
            return ChannelRowUtils.rows(agent.jdbcTemplate.queryForList("SELECT p.id AS plan_id, c.name AS contract_name, c.status AS contract_status,"
                    + " p.installment_no, p.name AS plan_name, p.amount, p.due_date,"
                    + " COALESCE((SELECT SUM(i.amount) FROM channel_invoice i WHERE i.receivable_plan_id=p.id AND i.tenant_id=p.tenant_id"
                    + "   AND i.deleted=0 AND i.status IN ('draft','issued')),0) AS invoiced_or_pending,"
                    + " COALESCE((SELECT SUM(a.amount) FROM channel_receipt_allocation a WHERE a.receivable_plan_id=p.id AND a.tenant_id=p.tenant_id"
                    + "   AND a.deleted=0 AND a.status='active'),0) AS received"
                    + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id AND c.deleted=0"
                    + " WHERE c.opportunity_id=? AND p.tenant_id=? AND p.deleted=0 AND p.status='active' ORDER BY c.id, p.installment_no",
                    opportunityId, agent.tenant()));
        });
    }

    @Tool(name = "search_parties", description = "按名称搜索参与主体（客户、渠道、介绍人、付款方等），返回编号与名称。")
    public String searchParties(@ToolParam(description = "名称关键字") String keyword) {
        return call("search_parties", Map.of("keyword", String.valueOf(keyword)), () ->
                ChannelRowUtils.rows(agent.jdbcTemplate.queryForList("SELECT id, name, kind FROM channel_party WHERE tenant_id=? AND deleted=0"
                        + " AND name LIKE ? ORDER BY id DESC LIMIT 10", agent.tenant(), "%" + StrUtil.nullToEmpty(keyword).trim() + "%")));
    }

    @Tool(name = "business_summary", description = "当前用户可见范围（或只看自己）的经营汇总：渠道合同额、本方合同额、应收、已开票、已收、开票未收、逾期。")
    public String businessSummary(@ToolParam(description = "是否只看当前用户负责的", required = false) Boolean mine) {
        return call("business_summary", Map.of(), () -> {
            Object summary = agent.amountService.summarize(null, Boolean.TRUE.equals(mine) ? agent.businessGuard.actor() : null);
            card("summary", summary);
            return summary;
        });
    }

    @Tool(name = "list_my_tasks", description = "列出当前用户未完成的待办（风险提醒），含待办编号、标题、所属商机、截止时间。")
    public String listMyTasks() {
        return call("list_my_tasks", Map.of(), () -> agent.mobileQueryService.home().get("tasks"));
    }

    // ============================== 写工具（只生成待确认卡片） ==============================

    @Tool(name = "propose_create_opportunity", description = "用户描述了一个新商机时调用：生成「新增商机」待确认卡片，用户确认后才会创建。"
            + "会同时关联最终客户/渠道/介绍人（不存在则确认后新建），并把本次描述记为一条跟进。名称必填，其余没提到的留空，不要编造。")
    public String proposeCreateOpportunity(
            @ToolParam(description = "商机名称，简洁，如「XX医院信息化项目」") String name,
            @ToolParam(description = "最终客户名称", required = false) String customerName,
            @ToolParam(description = "渠道/合作伙伴名称", required = false) String channelName,
            @ToolParam(description = "介绍人名称", required = false) String introducerName,
            @ToolParam(description = "客户预算（元），如 200 万写 2000000", required = false) String customerBudget,
            @ToolParam(description = "预计签约或招标日期 yyyy-MM-dd", required = false) String expectedSignDate,
            @ToolParam(description = "来源，如 渠道推荐、老客户、展会", required = false) String source,
            @ToolParam(description = "用户描述的情况摘要，作为首条跟进内容", required = false) String summary,
            @ToolParam(description = "下一步动作", required = false) String nextAction,
            @ToolParam(description = "下次跟进日期 yyyy-MM-dd", required = false) String nextFollowUpDate) {
        return propose("propose_create_opportunity", () -> {
            agent.businessGuard.requirePermission("channel:opportunity:create");
            if (StrUtil.isBlank(name)) {
                return "缺少商机名称，请先向用户确认名称。";
            }
            List<String> notes = new ArrayList<>();
            agent.actionService.partyNote(notes, "最终客户", customerName);
            agent.actionService.partyNote(notes, "渠道", channelName);
            agent.actionService.partyNote(notes, "介绍人", introducerName);
            notes.add("负责人为你本人，阶段为「新建」；确认后可在商机详情继续补充。");
            List<Field> fields = List.of(
                    Field.of("name", "商机名称", "text", name, true),
                    Field.of("customerName", "最终客户", "text", customerName, false),
                    Field.of("channelName", "渠道", "text", channelName, false),
                    Field.of("introducerName", "介绍人", "text", introducerName, false),
                    Field.of("customerBudget", "客户预算（元）", "number", customerBudget, false),
                    Field.of("expectedSignDate", "预计签约/招标", "date", expectedSignDate, false),
                    Field.of("source", "来源", "text", source, false),
                    Field.of("summary", "情况说明（记为跟进）", "textarea", summary, false),
                    Field.of("nextAction", "下一步", "text", nextAction, false),
                    Field.of("nextFollowUpDate", "下次跟进", "date", nextFollowUpDate, false));
            return pending(CREATE_OPPORTUNITY, "新增商机", notes, fields);
        });
    }

    @Tool(name = "propose_record_follow_up", description = "用户描述了与客户/渠道的一次沟通时调用：生成「记录跟进」待确认卡片。需要 opportunityId，不知道时先用 search_opportunities 查。")
    public String proposeRecordFollowUp(
            @ToolParam(description = "商机编号") Long opportunityId,
            @ToolParam(description = "沟通内容") String content,
            @ToolParam(description = "方式：phone 电话、chat 即时消息、meeting 会议/拜访、email 邮件、other 其他", required = false) String method,
            @ToolParam(description = "下一步动作", required = false) String nextAction,
            @ToolParam(description = "下次跟进日期 yyyy-MM-dd", required = false) String nextFollowUpDate) {
        return propose("propose_record_follow_up", () -> {
            Long id = opportunity(opportunityId);
            agent.businessGuard.requirePermission("channel:follow-up:create");
            agent.businessGuard.requireOpportunity(id, true);
            List<Field> fields = List.of(
                    Field.of("opportunityId", "商机", "hidden", id, true),
                    Field.of("opportunityName", "商机", "readonly", agent.opportunityName(id), false),
                    Field.of("method", "方式", "select", StrUtil.blankToDefault(method, "other"), true).options(METHODS),
                    Field.of("content", "沟通内容", "textarea", content, true),
                    Field.of("nextAction", "下一步", "text", nextAction, false),
                    Field.of("nextFollowUpDate", "下次跟进", "date", nextFollowUpDate, false));
            return pending(RECORD_FOLLOW_UP, "记录跟进", List.of(), fields);
        });
    }

    @Tool(name = "propose_create_requirement", description = "用户提到客户需求或待确认问题时调用：生成「登记需求/问题」待确认卡片。")
    public String proposeCreateRequirement(
            @ToolParam(description = "商机编号") Long opportunityId,
            @ToolParam(description = "标题") String title,
            @ToolParam(description = "详细内容", required = false) String content,
            @ToolParam(description = "requirement 需求 或 question 待确认问题", required = false) String kind) {
        return propose("propose_create_requirement", () -> {
            Long id = opportunity(opportunityId);
            agent.businessGuard.requirePermission("channel:requirement:create");
            List<Field> fields = List.of(
                    Field.of("opportunityId", "商机", "hidden", id, true),
                    Field.of("opportunityName", "商机", "readonly", agent.opportunityName(id), false),
                    Field.of("kind", "类型", "select", "question".equals(kind) ? "question" : "requirement", true)
                            .options(List.of(AgentChatRespVO.Option.of("requirement", "需求"), AgentChatRespVO.Option.of("question", "待确认问题"))),
                    Field.of("title", "标题", "text", title, true),
                    Field.of("content", "内容", "textarea", content, false));
            return pending(CREATE_REQUIREMENT, "登记需求/问题", List.of(), fields);
        });
    }

    @Tool(name = "propose_change_stage", description = "用户说商机进入某阶段、赢单、丢单或重新打开时调用：生成「变更商机阶段」待确认卡片。回退、跳阶段、赢单、丢单、重开需要原因。")
    public String proposeChangeStage(
            @ToolParam(description = "商机编号") Long opportunityId,
            @ToolParam(description = "目标阶段：new、discovery、proposal、quotation、negotiation、won、lost") String stage,
            @ToolParam(description = "原因或说明", required = false) String reason) {
        return propose("propose_change_stage", () -> {
            Long id = opportunity(opportunityId);
            agent.businessGuard.requirePermission("channel:opportunity:change-stage");
            List<Field> fields = List.of(
                    Field.of("opportunityId", "商机", "hidden", id, true),
                    Field.of("opportunityName", "商机", "readonly", agent.opportunityName(id), false),
                    Field.of("stage", "目标阶段", "select", stage, true).options(STAGES),
                    Field.of("reason", "原因/说明", "textarea", reason, false));
            return pending(CHANGE_STAGE, "变更商机阶段", List.of(), fields);
        });
    }

    @Tool(name = "propose_register_receipt", description = "用户说收到某商机的一笔款时调用：生成「登记到账」待确认卡片（登记为待核验，财务确认后再核销）。")
    public String proposeRegisterReceipt(
            @ToolParam(description = "商机编号") Long opportunityId,
            @ToolParam(description = "到账金额（元）") String amount,
            @ToolParam(description = "付款方名称") String payerName,
            @ToolParam(description = "到账日期 yyyy-MM-dd，默认今天", required = false) String receivedDate,
            @ToolParam(description = "银行流水号", required = false) String bankReference) {
        return propose("propose_register_receipt", () -> {
            Long id = opportunity(opportunityId);
            agent.businessGuard.requirePermission("channel:receipt:create");
            List<String> notes = new ArrayList<>();
            agent.actionService.partyNote(notes, "付款方", payerName);
            List<Field> fields = List.of(
                    Field.of("opportunityId", "商机", "hidden", id, true),
                    Field.of("opportunityName", "商机", "readonly", agent.opportunityName(id), false),
                    Field.of("amount", "到账金额（元）", "number", amount, true),
                    Field.of("payerName", "付款方", "text", payerName, true),
                    Field.of("receivedDate", "到账日期", "date", StrUtil.blankToDefault(receivedDate, java.time.LocalDate.now().toString()), true),
                    Field.of("bankReference", "银行流水号", "text", bankReference, false));
            return pending(REGISTER_RECEIPT, "登记到账（待核验）", notes, fields);
        });
    }

    @Tool(name = "propose_register_invoice", description = "用户说要开票或已开票时调用：生成「登记待开票」待确认卡片。需要应收计划编号，先用 list_receivable_plans 找到对应期次。")
    public String proposeRegisterInvoice(
            @ToolParam(description = "应收计划编号 plan_id") Long receivablePlanId,
            @ToolParam(description = "开票金额（元）") String amount,
            @ToolParam(description = "normal 普票 或 special 专票", required = false) String invoiceType,
            @ToolParam(description = "备注，如抬头、开票内容", required = false) String remark) {
        return propose("propose_register_invoice", () -> {
            agent.businessGuard.requirePermission("channel:invoice:create");
            Map<String, Object> plan = agent.jdbcTemplate.queryForMap("SELECT p.name, c.opportunity_id, c.name AS contract_name FROM channel_receivable_plan p"
                    + " JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id WHERE p.id=? AND p.tenant_id=? AND p.deleted=0",
                    receivablePlanId, agent.tenant());
            agent.businessGuard.requireOpportunity(((Number) plan.get("opportunity_id")).longValue(), true);
            List<Field> fields = List.of(
                    Field.of("receivablePlanId", "应收计划", "hidden", receivablePlanId, true),
                    Field.of("planName", "应收期次", "readonly", plan.get("contract_name") + " · " + plan.get("name"), false),
                    Field.of("amount", "开票金额（元）", "number", amount, true),
                    Field.of("invoiceType", "发票类型", "select", "special".equals(invoiceType) ? "special" : "normal", true)
                            .options(List.of(AgentChatRespVO.Option.of("normal", "增值税普通发票"), AgentChatRespVO.Option.of("special", "增值税专用发票"))),
                    Field.of("remark", "备注", "text", remark, false));
            return pending(REGISTER_INVOICE, "登记待开票", List.of("开具后请在「开票」中登记发票号码，状态才会变为已开票。"), fields);
        });
    }

    @Tool(name = "propose_complete_task", description = "用户说某个待办已处理时调用：生成「完成待办」待确认卡片，需要处理结果。")
    public String proposeCompleteTask(
            @ToolParam(description = "待办编号") Long taskId,
            @ToolParam(description = "处理结果") String result) {
        return propose("propose_complete_task", () -> {
            agent.businessGuard.requirePermission("channel:task:update");
            Map<String, Object> task = agent.jdbcTemplate.queryForMap("SELECT title, opportunity_id FROM channel_task WHERE id=? AND tenant_id=? AND deleted=0",
                    taskId, agent.tenant());
            agent.businessGuard.requireOpportunity(((Number) task.get("opportunity_id")).longValue(), false);
            List<Field> fields = List.of(
                    Field.of("taskId", "待办", "hidden", taskId, true),
                    Field.of("title", "待办", "readonly", task.get("title"), false),
                    Field.of("result", "处理结果", "textarea", result, true));
            return pending(COMPLETE_TASK, "完成待办", List.of(), fields);
        });
    }

    // ============================== 内部 ==============================

    private Long opportunity(Long opportunityId) {
        Long id = opportunityId != null ? opportunityId : contextOpportunityId;
        if (id == null) {
            throw new ServiceException(400, "缺少商机编号：请先用 search_opportunities 找到商机");
        }
        agent.businessGuard.requireOpportunity(id, false);
        return id;
    }

    private String pending(String type, String title, List<String> notes, List<Field> fields) {
        AgentChatRespVO.PendingCard pending = agent.actionService.createPending(runId, ++sequence, type, title, notes, fields);
        AgentChatRespVO.Card card = new AgentChatRespVO.Card();
        card.setType("pending");
        card.setPending(pending);
        cards.add(card);
        return "已生成待确认卡片（编号 " + pending.getActionId() + "），请让用户核对卡片内容后点击确认；不要重复生成同一操作。";
    }

    void addCard(String type, Object data) {
        card(type, data);
    }

    private void card(String type, Object data) {
        AgentChatRespVO.Card card = new AgentChatRespVO.Card();
        card.setType(type);
        card.setData(data);
        cards.add(card);
    }

    private String propose(String tool, ToolBody body) {
        try {
            Object result = body.run();
            return result instanceof String text ? text : JsonUtils.toJsonString(result);
        } catch (ServiceException error) {
            return "无法生成：" + error.getMessage();
        } catch (Exception error) {
            return "无法生成：" + StrUtil.blankToDefault(error.getMessage(), error.getClass().getSimpleName());
        }
    }

    /** 读工具：执行并记一条 read 调用留痕 */
    private String call(String tool, Map<String, String> input, ToolBody body) {
        LocalDateTime start = LocalDateTime.now();
        String status = "succeeded";
        String output;
        try {
            Object result = body.run();
            output = result instanceof String text ? text : JsonUtils.toJsonString(result);
        } catch (ServiceException error) {
            status = "failed";
            output = "查询失败：" + error.getMessage();
        } catch (Exception error) {
            status = "failed";
            output = "查询失败：" + StrUtil.blankToDefault(error.getMessage(), error.getClass().getSimpleName());
        }
        try {
            AiToolCallDO record = new AiToolCallDO();
            record.setAiRunId(runId);
            record.setSequenceNo(++sequence);
            record.setToolCode(tool);
            record.setOperation("read");
            record.setInputSnapshot(JsonUtils.toJsonString(input));
            record.setOutputSnapshot(JsonUtils.toJsonString(Map.of("summary", StrUtil.maxLength(output, 1000))));
            record.setStatus(status);
            record.setStartedTime(start);
            record.setEndedTime(LocalDateTime.now());
            record.setRequestKey(UUID.randomUUID().toString());
            agent.aiToolCallMapper.insert(record);
        } catch (Exception ignored) {
            // 留痕失败不影响对话
        }
        return StrUtil.maxLength(output, 6000);
    }

    @FunctionalInterface
    interface ToolBody {
        Object run() throws Exception;
    }
}
