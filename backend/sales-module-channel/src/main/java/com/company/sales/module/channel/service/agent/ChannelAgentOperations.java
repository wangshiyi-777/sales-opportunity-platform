package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO.Field;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentToolCardVO.Option;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartySaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.followup.FollowUpService;
import com.company.sales.module.channel.service.invoice.ChannelInvoiceService;
import com.company.sales.module.channel.service.opportunity.ChannelOpportunityAssociationService;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import com.company.sales.module.channel.service.party.PartyService;
import com.company.sales.module.channel.service.receipt.ReceiptService;
import com.company.sales.module.channel.service.reminder.ChannelReminderService;
import com.company.sales.module.channel.service.requirement.RequirementService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 业务助手写操作：预览为可编辑卡片、确认后按正式业务接口执行。
 *
 * <p>预览只读不写：校验功能权限与商机可见性，解析主体名称，给出卡片字段与提示。
 * 执行时调用正式 Service，重新校验功能权限、商机写权限、状态与金额规则，与手工操作一致。
 */
@Service
public class ChannelAgentOperations {

    public static final String CREATE_OPPORTUNITY = "opportunity.create";
    public static final String RECORD_FOLLOW_UP = "follow_up.create";
    public static final String CREATE_REQUIREMENT = "requirement.create";
    public static final String CHANGE_STAGE = "opportunity.change_stage";
    public static final String REGISTER_RECEIPT = "receipt.create";
    public static final String REGISTER_INVOICE = "invoice.create";
    public static final String COMPLETE_TASK = "task.complete";
    public static final String UPDATE_PRICES = "opportunity.prices";
    public static final String DEBT_REPAYMENT = "debt.repayment";
    public static final String COLLECTION_FEE = "debt.collection_fee";
    public static final String RETAINED_ENTRY = "debt.retained";
    public static final String PRICE_EVIDENCE = "evidence.create";
    public static final String DEBT_STATEMENT = "debt.statement";

    static final List<Option> METHODS = List.of(Option.of("phone", "电话"), Option.of("chat", "即时消息"),
            Option.of("meeting", "会议/拜访"), Option.of("email", "邮件"), Option.of("other", "其他"));
    static final List<Option> STAGES = List.of(Option.of("new", "新建"), Option.of("discovery", "需求沟通"),
            Option.of("proposal", "方案"), Option.of("quotation", "报价"), Option.of("negotiation", "招标/谈判"),
            Option.of("won", "赢单"), Option.of("lost", "丢单"));
    static final List<Option> REQUIREMENT_KINDS = List.of(Option.of("requirement", "需求"), Option.of("question", "待确认问题"));
    static final List<Option> PRICE_TYPES = List.of(Option.of("agreed", "约定价"), Option.of("cost", "成本价"), Option.of("contract", "合同价"));
    static final List<Option> EVIDENCE_TYPES = List.of(Option.of("chat", "聊天记录"), Option.of("email", "邮件"),
            Option.of("document", "文件"), Option.of("minutes", "会议纪要"), Option.of("verbal", "口头"));
    static final List<Option> YES_NO = List.of(Option.of("yes", "是"), Option.of("no", "否"));
    static final List<Option> RETAINED_DIRECTIONS = List.of(Option.of("out", "支出（如商务费）"), Option.of("in", "补记留存"));
    static final List<Option> DEDUCT_MODES = List.of(Option.of("contract", "签约时扣（合同价因此变低）"),
            Option.of("receipt", "回款时扣（实收少于应收）"));
    static final List<Option> INVOICE_TYPES = List.of(Option.of("normal", "增值税普通发票"), Option.of("special", "增值税专用发票"));

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private OpportunityService opportunityService;
    @Resource private ChannelOpportunityAssociationService associationService;
    @Resource private PartyService partyService;
    @Resource private FollowUpService followUpService;
    @Resource private RequirementService requirementService;
    @Resource private ReceiptService receiptService;
    @Resource private ChannelInvoiceService invoiceService;
    @Resource private ChannelReminderService reminderService;
    @Resource private com.company.sales.module.channel.service.debt.ChannelDebtService debtService;
    @Resource private com.company.sales.module.channel.service.evidence.ChannelPriceEvidenceService evidenceService;
    @Resource private com.company.sales.module.channel.service.statement.ChannelStatementService statementService;

    // ============================== 预览（卡片） ==============================

    private void requireFinancialPermission(String type) {
        switch (type) {
            case UPDATE_PRICES, DEBT_REPAYMENT, COLLECTION_FEE, RETAINED_ENTRY, PRICE_EVIDENCE, DEBT_STATEMENT ->
                    businessGuard.requirePermission("channel:finance:secret");
            case REGISTER_RECEIPT, REGISTER_INVOICE -> businessGuard.requirePermission("channel:finance:contract");
            default -> { }
        }
    }

    public AgentToolCardVO preview(String type, Map<String, Object> v) {
        requireFinancialPermission(type);
        AgentToolCardVO card = new AgentToolCardVO();
        card.setActionType(type);
        List<String> notes = card.getNotes();
        List<Field> fields = card.getFields();
        switch (type) {
            case CREATE_OPPORTUNITY -> {
                businessGuard.requirePermission("channel:opportunity:create");
                card.setTitle("新增商机");
                partyNote(notes, "最终客户", str(v, "customerName"));
                partyNote(notes, "渠道", str(v, "channelName"));
                partyNote(notes, "介绍人", str(v, "introducerName"));
                notes.add("负责人为你本人，阶段为「新建」；情况说明会记为首条跟进。");
                fields.add(Field.of("name", "商机名称", "text", str(v, "name"), true));
                fields.add(Field.of("customerName", "最终客户", "text", str(v, "customerName"), false));
                fields.add(Field.of("channelName", "渠道", "text", str(v, "channelName"), false));
                fields.add(Field.of("introducerName", "介绍人", "text", str(v, "introducerName"), false));
                fields.add(Field.of("customerBudget", "客户预算（元）", "number", str(v, "customerBudget"), false));
                fields.add(Field.of("costPrice", "成本价（元）", "number", str(v, "costPrice"), false));
                fields.add(Field.of("agreedPrice", "约定价（元）", "number", str(v, "agreedPrice"), false));
                fields.add(Field.of("expectedSignDate", "预计签约/招标", "date", str(v, "expectedSignDate"), false));
                fields.add(Field.of("source", "来源", "text", str(v, "source"), false));
                fields.add(Field.of("summary", "情况说明（记为跟进）", "textarea", str(v, "summary"), false));
                fields.add(Field.of("nextAction", "下一步", "text", str(v, "nextAction"), false));
                fields.add(Field.of("nextFollowUpDate", "下次跟进", "date", str(v, "nextFollowUpDate"), false));
            }
            case RECORD_FOLLOW_UP -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:follow-up:create");
                card.setTitle("记录跟进");
                opportunityFields(fields, id);
                fields.add(Field.of("method", "方式", "select", StrUtil.blankToDefault(str(v, "method"), "other"), true).options(METHODS));
                fields.add(Field.of("content", "沟通内容", "textarea", str(v, "content"), true));
                fields.add(Field.of("nextAction", "下一步", "text", str(v, "nextAction"), false));
                fields.add(Field.of("nextFollowUpDate", "下次跟进", "date", str(v, "nextFollowUpDate"), false));
            }
            case CREATE_REQUIREMENT -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:requirement:create");
                card.setTitle("登记需求/问题");
                opportunityFields(fields, id);
                fields.add(Field.of("kind", "类型", "select", "question".equals(str(v, "kind")) ? "question" : "requirement", true)
                        .options(REQUIREMENT_KINDS));
                fields.add(Field.of("title", "标题", "text", str(v, "title"), true));
                fields.add(Field.of("content", "内容", "textarea", str(v, "content"), false));
            }
            case CHANGE_STAGE -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:opportunity:change-stage");
                card.setTitle("变更商机阶段");
                opportunityFields(fields, id);
                captureVersion(fields, "opportunityVersion", opportunityVersion(id));
                fields.add(Field.of("currentStage", "当前阶段", "readonly", stageLabel(opportunityStage(id)), false));
                fields.add(Field.of("stage", "目标阶段", "select", str(v, "stage"), true).options(STAGES));
                fields.add(Field.of("reason", "原因/说明", "textarea", str(v, "reason"), false));
                notes.add("回退、跳阶段、赢单、丢单、重新打开需要填写原因。");
            }
            case REGISTER_RECEIPT -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:receipt:create");
                card.setTitle("登记到账（待核验）");
                partyNote(notes, "付款方", str(v, "payerName"));
                notes.add("登记后为「待核验」，需财务在「到账流水」中核验后才能核销。");
                opportunityFields(fields, id);
                fields.add(Field.of("amount", "到账金额（元）", "number", str(v, "amount"), true));
                fields.add(Field.of("payerName", "付款方", "text", str(v, "payerName"), true));
                fields.add(Field.of("receivedDate", "到账日期", "date",
                        StrUtil.blankToDefault(str(v, "receivedDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("bankReference", "银行流水号", "text", str(v, "bankReference"), false));
            }
            case REGISTER_INVOICE -> {
                businessGuard.requirePermission("channel:invoice:create");
                Long planId = longValue(v, "receivablePlanId");
                List<Map<String, Object>> plans = jdbcTemplate.queryForList("SELECT p.name, p.amount, c.opportunity_id, c.name AS contract_name"
                        + " FROM channel_receivable_plan p JOIN channel_contract c ON c.id=p.contract_id AND c.tenant_id=p.tenant_id"
                        + " WHERE p.id=? AND p.tenant_id=? AND p.deleted=0", planId, tenant());
                if (plans.isEmpty()) {
                    throw exception(INVALID_REFERENCE);
                }
                Map<String, Object> plan = plans.get(0);
                businessGuard.requireOpportunity(((Number) plan.get("opportunity_id")).longValue(), true);
                card.setTitle("登记待开票");
                notes.add("开具后请在「开票管理」中登记发票号码，状态才会变为已开票。");
                fields.add(Field.of("receivablePlanId", "应收计划", "hidden", planId, true));
                fields.add(Field.of("planName", "应收期次", "readonly",
                        plan.get("contract_name") + " · " + plan.get("name") + "（计划 " + plan.get("amount") + " 元）", false));
                fields.add(Field.of("amount", "开票金额（元）", "number", str(v, "amount"), true));
                fields.add(Field.of("invoiceType", "发票类型", "select", "special".equals(str(v, "invoiceType")) ? "special" : "normal", true)
                        .options(INVOICE_TYPES));
                fields.add(Field.of("remark", "备注（抬头、开票内容）", "text", str(v, "remark"), false));
            }
            case COMPLETE_TASK -> {
                businessGuard.requirePermission("channel:task:update");
                Long taskId = longValue(v, "taskId");
                List<Map<String, Object>> tasks = jdbcTemplate.queryForList("SELECT title, opportunity_id, lock_version FROM channel_task"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", taskId, tenant());
                if (tasks.isEmpty()) {
                    throw exception(INVALID_REFERENCE);
                }
                businessGuard.requireOpportunity(((Number) tasks.get(0).get("opportunity_id")).longValue(), false);
                card.setTitle("完成待办");
                fields.add(Field.of("taskId", "待办", "hidden", taskId, true));
                // F-15：记下确认时待办的锁版本，执行时比对，避免静默覆盖别人改过的待办
                captureVersion(fields, "taskVersion", tasks.get(0).get("lock_version"));
                fields.add(Field.of("title", "待办", "readonly", tasks.get(0).get("title"), false));
                fields.add(Field.of("result", "处理结果", "textarea", str(v, "result"), true));
            }
            case UPDATE_PRICES -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:opportunity:update");
                Map<String, Object> current = jdbcTemplate.queryForMap("SELECT cost_price, agreed_price, lock_version FROM channel_opportunity"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", id, tenant());
                card.setTitle("修改成本价/约定价");
                notes.add("开发成本差额 = 成本价 − 约定价；实际收款差额 = 约定价 − 合同价。留空的价格保持原值。");
                opportunityFields(fields, id);
                // F-15：价格最容易被人工改；记下确认时的锁版本，执行时比对
                captureVersion(fields, "opportunityVersion", current.get("lock_version"));
                fields.add(Field.of("costPrice", "成本价（元）", "number",
                        v.containsKey("costPrice") ? str(v, "costPrice") : plain(current.get("cost_price")), false));
                fields.add(Field.of("agreedPrice", "约定价（元）", "number",
                        v.containsKey("agreedPrice") ? str(v, "agreedPrice") : plain(current.get("agreed_price")), false));
            }
            case DEBT_REPAYMENT -> {
                businessGuard.requirePermission("channel:debt:create");
                card.setTitle("登记电信还款");
                notes.add("还款冲减该渠道的欠款总额，不分摊到具体项目；不填渠道只计入总额。");
                String channelName = str(v, "channelName");
                if (channelName != null) {
                    Map<String, Object> channel = resolveParty(channelName);
                    notes.add(channel == null ? "渠道「" + channelName + "」系统中不存在，请改成已有渠道名称"
                            : "记到渠道「" + channel.get("name") + "」名下");
                }
                fields.add(Field.of("channelName", "还款渠道", "text", channelName, false));
                fields.add(Field.of("amount", "还款金额（元）", "number", str(v, "amount"), true));
                fields.add(Field.of("repaidDate", "还款日期", "date",
                        StrUtil.blankToDefault(str(v, "repaidDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("remark", "说明", "text", str(v, "remark"), false));
            }
            case COLLECTION_FEE -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:debt:create");
                Map<String, Object> current = jdbcTemplate.queryForMap("SELECT op.collection_party_id, p.name AS collection_name"
                        + " FROM channel_opportunity op LEFT JOIN channel_party p ON p.id=op.collection_party_id AND p.tenant_id=op.tenant_id"
                        + " WHERE op.id=? AND op.tenant_id=? AND op.deleted=0", id, tenant());
                card.setTitle("登记回款通道费");
                notes.add("通道费是经季总等回款时被扣的钱，单独留存，不算任何人欠我们的。签约时扣的从实际收款差额里扣除，回款时扣的从未收里扣除。");
                notes.add("填费率（如 6 表示 6 个点）不填金额时，按约定价自动算。");
                String collection = StrUtil.blankToDefault(str(v, "collectionName"), (String) current.get("collection_name"));
                if (collection == null) {
                    notes.add("该项目还没有设置回款通道，请填写回款通道（如季总）。");
                } else if (resolveParty(collection) == null) {
                    notes.add("回款通道「" + collection + "」系统中不存在，请改成已有主体名称");
                }
                opportunityFields(fields, id);
                fields.add(Field.of("collectionName", "回款通道", "text", collection, true));
                fields.add(Field.of("deductMode", "扣法", "select", "receipt".equals(str(v, "deductMode")) ? "receipt" : "contract", true)
                        .options(DEDUCT_MODES));
                fields.add(Field.of("rate", "费率（个点）", "number", str(v, "rate"), false));
                fields.add(Field.of("amount", "通道费金额（元）", "number", str(v, "amount"), false));
                fields.add(Field.of("occurredDate", "日期", "date",
                        StrUtil.blankToDefault(str(v, "occurredDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("source", "原话/依据", "text", str(v, "source"), false));
                fields.add(Field.of("remark", "说明", "text", str(v, "remark"), false));
            }
            case PRICE_EVIDENCE -> {
                Long id = visibleOpportunity(v, true);
                businessGuard.requirePermission("channel:debt:create");
                String priceType = List.of("cost", "contract").contains(str(v, "priceType")) ? str(v, "priceType") : "agreed";
                Map<String, Object> current = jdbcTemplate.queryForMap("SELECT cost_price, agreed_price, lock_version FROM channel_opportunity"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", id, tenant());
                Object now = "cost".equals(priceType) ? current.get("cost_price") : "agreed".equals(priceType) ? current.get("agreed_price") : null;
                card.setTitle("登记价格凭证");
                notes.add("凭证用来证明价格是怎么谈定的，对账时会显示。保存后原文不能再改。");
                if (now != null && str(v, "amount") != null && new BigDecimal(plain(now)).compareTo(optionalDecimal(v, "amount")) != 0) {
                    notes.add("商机上现在的价格是 " + money((BigDecimal) now) + "，和凭证里的不一致；选「同时更新价格」会改成凭证里的价格。");
                }
                opportunityFields(fields, id);
                // F-15：选「同时更新价格」等价于改价格，记下确认时的版本供执行时比对
                captureVersion(fields, "opportunityVersion", current.get("lock_version"));
                fields.add(Field.of("priceType", "价格类型", "select", priceType, true).options(PRICE_TYPES));
                fields.add(Field.of("amount", "价格（元）", "number", str(v, "amount"), true));
                fields.add(Field.of("evidenceType", "凭证类型", "select",
                        EVIDENCE_TYPES.stream().anyMatch(option -> option.getValue().equals(str(v, "evidenceType"))) ? str(v, "evidenceType") : "chat", true)
                        .options(EVIDENCE_TYPES));
                fields.add(Field.of("occurredDate", "谈定日期", "date",
                        StrUtil.blankToDefault(str(v, "occurredDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("counterpart", "对方经办人", "text", str(v, "counterpart"), false));
                fields.add(Field.of("content", "原文", "textarea", str(v, "content"), false));
                fields.add(Field.of("updatePrice", "同时更新价格", "select",
                        "contract".equals(priceType) || "no".equals(str(v, "updatePrice")) ? "no" : "yes", true).options(YES_NO));
            }
            case DEBT_STATEMENT -> {
                businessGuard.requirePermission("channel:debt:create");
                card.setTitle("生成对账单");
                notes.add("按当前数据生成并冻结，之后改价格、登记还款不影响这份对账单。生成后在「电信欠款 → 对账记录」打印或另存为 PDF。");
                String channelName = str(v, "channelName");
                if (channelName != null && resolveParty(channelName) == null) {
                    notes.add("渠道「" + channelName + "」系统中不存在，请改成已有渠道名称；不填表示全部渠道");
                }
                fields.add(Field.of("channelName", "对账渠道", "text", channelName, false));
                fields.add(Field.of("asOfDate", "截至日期", "date", StrUtil.blankToDefault(str(v, "asOfDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("ourName", "我方名称（抬头）", "text", str(v, "ourName"), false));
            }
            case RETAINED_ENTRY -> {
                businessGuard.requirePermission("channel:debt:create");
                card.setTitle("登记留存利润" + ("in".equals(str(v, "direction")) ? "补记" : "支出"));
                notes.add("留存利润是电信多给我们、存在我们公司的钱，单独记账，不抵扣欠款。");
                Long opportunityId = v != null && v.get("opportunityId") != null ? longValue(v, "opportunityId") : null;
                if (opportunityId != null) {
                    businessGuard.requireOpportunity(opportunityId, true);
                    opportunityFields(fields, opportunityId);
                }
                String channelName = str(v, "channelName");
                if (channelName != null && resolveParty(channelName) == null) {
                    notes.add("渠道「" + channelName + "」系统中不存在，请改成已有渠道名称");
                }
                fields.add(Field.of("direction", "类型", "select", "in".equals(str(v, "direction")) ? "in" : "out", true)
                        .options(RETAINED_DIRECTIONS));
                fields.add(Field.of("channelName", "渠道", "text", channelName, false));
                fields.add(Field.of("amount", "金额（元）", "number", str(v, "amount"), true));
                fields.add(Field.of("purpose", "用途", "text", str(v, "purpose"), false));
                fields.add(Field.of("occurredDate", "日期", "date",
                        StrUtil.blankToDefault(str(v, "occurredDate"), LocalDate.now().toString()), true));
                fields.add(Field.of("source", "原话/依据", "text", str(v, "source"), false));
            }
            default -> throw exception(AI_ACTION_INVALID);
        }
        return card;
    }

    // ============================== 执行 ==============================

    /**
     * @param requestKey 幂等键（同一工具调用固定），为空时随机生成
     */
    public Map<String, Object> execute(String type, Map<String, Object> v, String requestKey) {
        requireFinancialPermission(type);
        String key = StrUtil.isBlank(requestKey) ? "agent-" + UUID.randomUUID() : requestKey;
        return switch (type) {
            case CREATE_OPPORTUNITY -> createOpportunity(v);
            case RECORD_FOLLOW_UP -> {
                Long opportunityId = longValue(v, "opportunityId");
                Long id = followUp(opportunityId, str(v, "method"), required(v, "content", "沟通内容"), str(v, "nextAction"),
                        date(v, "nextFollowUpDate"));
                yield result("已记录跟进，商机的最后跟进时间已更新。", opportunityId, "followUpId", id);
            }
            case CREATE_REQUIREMENT -> {
                Long opportunityId = longValue(v, "opportunityId");
                RequirementSaveReqVO req = new RequirementSaveReqVO();
                req.setOpportunityId(opportunityId);
                req.setKind("question".equals(str(v, "kind")) ? "question" : "requirement");
                req.setTitle(StrUtil.sub(required(v, "title", "标题"), 0, 200));
                req.setContent(str(v, "content"));
                req.setStatus("pending");
                req.setOwnerUserId(businessGuard.actor());
                Long id = requirementService.createRequirement(req);
                yield result("已登记" + ("question".equals(req.getKind()) ? "待确认问题" : "需求") + "，状态为待客户确认。",
                        opportunityId, "requirementId", id);
            }
            case CHANGE_STAGE -> {
                Long opportunityId = longValue(v, "opportunityId");
                // F-15：不能用执行时现读的版本（那等于无条件覆盖别人确认后的修改）。
                // 确认卡片生成时把当时的 lock_version 记进 override_fields（key = opportunityVersion），
                // 执行时比对：不一致就拒绝并提示「数据已被他人修改，请重新确认」；没记过则按现读版本，
                // 由下游 changeStage 的乐观锁兜底（期间被改会版本冲突失败，不会静默覆盖）。
                Integer currentVersion = jdbcTemplate.queryForObject("SELECT lock_version FROM channel_opportunity"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", Integer.class, opportunityId, tenant());
                Integer lockVersion = confirmedVersion(v, "opportunityVersion", currentVersion, "商机");
                ChannelStatusReqVO req = new ChannelStatusReqVO();
                req.setId(opportunityId);
                req.setLockVersion(lockVersion);
                req.setStatus(required(v, "stage", "目标阶段"));
                req.setReason(str(v, "reason"));
                opportunityService.changeStage(req);
                yield result("商机阶段已更新为「" + stageLabel(req.getStatus()) + "」。", opportunityId, "stage", req.getStatus());
            }
            case REGISTER_RECEIPT -> {
                Long opportunityId = longValue(v, "opportunityId");
                Long payerId = partyId(required(v, "payerName", "付款方"));
                ReceiptSaveReqVO req = new ReceiptSaveReqVO();
                req.setOpportunityId(opportunityId);
                req.setCode("RCV" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + RandomUtil.randomNumbers(3));
                req.setRequestKey(key);
                req.setPayerPartyId(payerId);
                req.setAmount(decimal(v, "amount", "到账金额"));
                req.setCurrency("CNY");
                LocalDate received = date(v, "receivedDate");
                req.setReceivedTime((received == null ? LocalDate.now() : received).atStartOfDay());
                req.setBankReference(str(v, "bankReference"));
                req.setStatus("draft");
                Long id = receiptService.createReceipt(req);
                yield result("已登记待核验到账 " + req.getAmount().toPlainString() + " 元，请财务在「到账流水」中核验后再核销。",
                        opportunityId, "receiptId", id);
            }
            case REGISTER_INVOICE -> {
                InvoiceSaveReqVO req = new InvoiceSaveReqVO();
                req.setReceivablePlanId(longValue(v, "receivablePlanId"));
                req.setRequestKey(key);
                req.setInvoiceType("special".equals(str(v, "invoiceType")) ? "special" : "normal");
                req.setAmount(decimal(v, "amount", "开票金额"));
                req.setOwnerUserId(businessGuard.actor());
                req.setRemark(str(v, "remark"));
                Long id = invoiceService.saveDraft(req);
                Long opportunityId = jdbcTemplate.queryForObject("SELECT opportunity_id FROM channel_invoice WHERE id=?", Long.class, id);
                yield result("已登记待开票 " + req.getAmount().toPlainString() + " 元，开具后请在「开票管理」中登记发票号码。",
                        opportunityId, "invoiceId", id);
            }
            case COMPLETE_TASK -> {
                Long taskId = longValue(v, "taskId");
                Map<String, Object> task = jdbcTemplate.queryForMap("SELECT opportunity_id, lock_version FROM channel_task"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", taskId, tenant());
                ChannelStatusReqVO req = new ChannelStatusReqVO();
                req.setId(taskId);
                // 四期（B-5）：不能用执行时现读的 lock_version，那会覆盖用户确认后被别人改过的待办；
                // 卡片生成时记下的版本优先，没记下就要求「自确认以来没变」，变了就让用户重新确认。
                req.setLockVersion(confirmedVersion(v, "taskVersion", task.get("lock_version"), "待办"));
                req.setStatus("completed");
                req.setReason(required(v, "result", "处理结果"));
                reminderService.changeTaskStatus(req);
                yield result("待办已完成。", ((Number) task.get("opportunity_id")).longValue(), "taskId", taskId);
            }
            case UPDATE_PRICES -> {
                Long opportunityId = longValue(v, "opportunityId");
                Map<String, Object> current = jdbcTemplate.queryForMap("SELECT lock_version, cost_price, agreed_price FROM channel_opportunity"
                        + " WHERE id=? AND tenant_id=? AND deleted=0", opportunityId, tenant());
                var req = new com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityPriceReqVO();
                req.setId(opportunityId);
                // 四期（B-5）：价格是最容易被人工改动的字段。执行时带「确认卡片生成时」的版本：
                // 用户在卡片上填过的价格可能是基于旧价格算的，别人这期间改过价格就必须让他重新确认，
                // 不能拿现读的版本静默覆盖。
                req.setLockVersion(confirmedVersion(v, "opportunityVersion", current.get("lock_version"), "商机"));
                // 没提到的价格保持原值
                req.setCostPrice(str(v, "costPrice") != null ? optionalDecimal(v, "costPrice") : (BigDecimal) current.get("cost_price"));
                req.setAgreedPrice(str(v, "agreedPrice") != null ? optionalDecimal(v, "agreedPrice") : (BigDecimal) current.get("agreed_price"));
                opportunityService.updatePrices(req);
                yield result("已更新成本价 " + money(req.getCostPrice()) + "、约定价 " + money(req.getAgreedPrice()) + "。",
                        opportunityId, "costPrice", req.getCostPrice());
            }
            case DEBT_REPAYMENT -> {
                var req = new com.company.sales.module.channel.controller.admin.debt.vo.DebtRepaymentSaveReqVO();
                req.setAmount(decimal(v, "amount", "还款金额"));
                req.setRepaidDate(date(v, "repaidDate"));
                req.setRemark(str(v, "remark"));
                req.setRequestKey(key);
                String channelName = str(v, "channelName");
                if (channelName != null) {
                    Map<String, Object> channel = resolveParty(channelName);
                    if (channel == null) {
                        throw new ServiceException(INVALID_REFERENCE.getCode(), "找不到渠道「" + channelName + "」");
                    }
                    req.setChannelPartyId(((Number) channel.get("id")).longValue());
                }
                Long id = debtService.createRepayment(req);
                Map<String, Object> output = new LinkedHashMap<>();
                output.put("reply", "已登记电信还款 " + req.getAmount().toPlainString() + " 元，冲减欠款总额。");
                output.put("repaymentId", id);
                yield output;
            }
            case COLLECTION_FEE -> {
                Long opportunityId = longValue(v, "opportunityId");
                var req = new com.company.sales.module.channel.controller.admin.debt.vo.CollectionFeeSaveReqVO();
                req.setOpportunityId(opportunityId);
                String collection = str(v, "collectionName");
                if (collection != null) {
                    Map<String, Object> party = resolveParty(collection);
                    if (party == null) {
                        throw new ServiceException(INVALID_REFERENCE.getCode(), "找不到回款通道「" + collection + "」");
                    }
                    req.setCollectionPartyId(((Number) party.get("id")).longValue());
                }
                req.setDeductMode("receipt".equals(str(v, "deductMode")) ? "receipt" : "contract");
                req.setRate(optionalDecimal(v, "rate"));
                req.setAmount(optionalDecimal(v, "amount"));
                req.setOccurredDate(date(v, "occurredDate"));
                req.setSource(str(v, "source"));
                req.setRemark(str(v, "remark"));
                req.setRequestKey(key);
                Long id = debtService.createFee(req);
                BigDecimal amount = jdbcTemplate.queryForObject("SELECT amount FROM channel_collection_fee WHERE id=?", BigDecimal.class, id);
                yield result("已登记回款通道费 " + money(amount) + "，单独留存，不计入欠款。", opportunityId, "feeId", id);
            }
            case PRICE_EVIDENCE -> {
                Long opportunityId = longValue(v, "opportunityId");
                var req = new com.company.sales.module.channel.controller.admin.evidence.vo.PriceEvidenceSaveReqVO();
                req.setOpportunityId(opportunityId);
                req.setPriceType(StrUtil.blankToDefault(str(v, "priceType"), "agreed"));
                req.setAmount(decimal(v, "amount", "价格"));
                req.setEvidenceType(StrUtil.blankToDefault(str(v, "evidenceType"), "chat"));
                req.setOccurredDate(date(v, "occurredDate"));
                req.setCounterpart(str(v, "counterpart"));
                req.setContent(str(v, "content"));
                req.setUpdatePrice("yes".equals(str(v, "updatePrice")));
                req.setRequestKey(key);
                // F-15：选了「同时更新价格」，等价于改商机价格，必须比对确认时的版本；
                // 否则会在 evidenceService 里按现读版本静默覆盖别人对价格的修改。
                if (Boolean.TRUE.equals(req.getUpdatePrice()) && !"contract".equals(req.getPriceType())) {
                    Integer currentVersion = jdbcTemplate.queryForObject("SELECT lock_version FROM channel_opportunity"
                            + " WHERE id=? AND tenant_id=? AND deleted=0", Integer.class, opportunityId, tenant());
                    confirmedVersion(v, "opportunityVersion", currentVersion, "商机");
                }
                Long id = evidenceService.create(req);
                yield result("已登记价格凭证" + (Boolean.TRUE.equals(req.getUpdatePrice()) && !"contract".equals(req.getPriceType())
                        ? "，并把商机的价格改为 " + money(req.getAmount()) : "") + "。", opportunityId, "evidenceId", id);
            }
            case DEBT_STATEMENT -> {
                var req = new com.company.sales.module.channel.controller.admin.statement.vo.StatementCreateReqVO();
                String channelName = str(v, "channelName");
                if (channelName != null) {
                    Map<String, Object> channel = resolveParty(channelName);
                    if (channel == null) {
                        throw new ServiceException(INVALID_REFERENCE.getCode(), "找不到渠道「" + channelName + "」");
                    }
                    req.setChannelPartyId(((Number) channel.get("id")).longValue());
                }
                req.setAsOfDate(date(v, "asOfDate"));
                req.setOurName(str(v, "ourName"));
                req.setRequestKey(key);
                Long id = statementService.create(req);
                var statement = statementService.get(id);
                Map<String, Object> output = new LinkedHashMap<>();
                output.put("reply", "已生成对账单 " + statement.getStatementNo() + "（" + statement.getChannelName() + "，还欠 "
                        + money(statement.getTotalOwed()) + "），在「电信欠款 → 对账记录」可打印或另存为 PDF。");
                output.put("statementId", id);
                yield output;
            }
            case RETAINED_ENTRY -> {
                var req = new com.company.sales.module.channel.controller.admin.debt.vo.RetainedEntrySaveReqVO();
                req.setDirection("in".equals(str(v, "direction")) ? "in" : "out");
                req.setAmount(decimal(v, "amount", "金额"));
                req.setPurpose(str(v, "purpose"));
                req.setSource(str(v, "source"));
                req.setOccurredDate(date(v, "occurredDate"));
                req.setRequestKey(key);
                if (v != null && v.get("opportunityId") != null) {
                    req.setOpportunityId(longValue(v, "opportunityId"));
                }
                String channelName = str(v, "channelName");
                if (channelName != null) {
                    Map<String, Object> channel = resolveParty(channelName);
                    if (channel == null) {
                        throw new ServiceException(INVALID_REFERENCE.getCode(), "找不到渠道「" + channelName + "」");
                    }
                    req.setChannelPartyId(((Number) channel.get("id")).longValue());
                }
                Long id = debtService.createRetained(req);
                Map<String, Object> output = new LinkedHashMap<>();
                output.put("reply", "已登记留存利润" + ("in".equals(req.getDirection()) ? "补记 " : "支出 ") + money(req.getAmount()) + "，不影响欠款。");
                output.put("opportunityId", req.getOpportunityId());
                output.put("retainedId", id);
                yield output;
            }
            default -> throw exception(AI_ACTION_INVALID);
        };
    }

    private Map<String, Object> createOpportunity(Map<String, Object> v) {
        businessGuard.requirePermission("channel:opportunity:create");
        String name = StrUtil.sub(required(v, "name", "商机名称"), 0, 200);
        Long channelId = StrUtil.isBlank(str(v, "channelName")) ? null : partyId(str(v, "channelName"));
        OpportunitySaveReqVO req = new OpportunitySaveReqVO();
        req.setCode("OPP" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + RandomUtil.randomNumbers(4));
        req.setName(name);
        req.setOwnerUserId(businessGuard.actor());
        req.setCurrency("CNY");
        req.setSource(StrUtil.sub(str(v, "source"), 0, 100));
        req.setPrimaryChannelPartyId(channelId);
        req.setCustomerBudget(optionalDecimal(v, "customerBudget"));
        req.setCostPrice(optionalDecimal(v, "costPrice"));
        req.setAgreedPrice(optionalDecimal(v, "agreedPrice"));
        req.setExpectedSignDate(date(v, "expectedSignDate"));
        req.setRemark(str(v, "remark"));
        Long opportunityId = opportunityService.createOpportunity(req);
        linkParty(opportunityId, str(v, "customerName"), "end_customer");
        linkParty(opportunityId, str(v, "introducerName"), "introducer");
        String summary = str(v, "summary");
        if (StrUtil.isNotBlank(summary) || StrUtil.isNotBlank(str(v, "nextAction"))) {
            followUp(opportunityId, "other", StrUtil.blankToDefault(summary, "新建商机"), str(v, "nextAction"), date(v, "nextFollowUpDate"));
        }
        return result("已创建商机【" + name + "】，负责人是你。", opportunityId, "name", name);
    }

    private void linkParty(Long opportunityId, String name, String role) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        Integer lockVersion = jdbcTemplate.queryForObject("SELECT lock_version FROM channel_opportunity WHERE id=? AND tenant_id=?",
                Integer.class, opportunityId, tenant());
        OpportunityPartySaveReqVO link = new OpportunityPartySaveReqVO();
        link.setOpportunityId(opportunityId);
        link.setPartyId(partyId(name));
        link.setRole(role);
        link.setLockVersion(lockVersion);
        associationService.linkParty(link);
    }

    private Long followUp(Long opportunityId, String method, String content, String nextAction, LocalDate nextDate) {
        FollowUpSaveReqVO req = new FollowUpSaveReqVO();
        req.setOpportunityId(opportunityId);
        req.setMethod(METHODS.stream().anyMatch(option -> option.getValue().equals(method)) ? method : "other");
        req.setContent(content);
        req.setNextAction(StrUtil.isBlank(nextAction) ? null : StrUtil.sub(nextAction, 0, 500));
        req.setOccurredTime(LocalDateTime.now());
        req.setNextFollowUpTime(nextDate == null ? null : nextDate.atTime(9, 0));
        return followUpService.createFollowUp(req);
    }

    // ============================== 主体解析 ==============================

    /** 参与方名称解析：精确匹配优先，其次唯一的模糊匹配；返回 null 表示需要新建 */
    public Map<String, Object> resolveParty(String name) {
        if (StrUtil.isBlank(name)) {
            return null;
        }
        List<Map<String, Object>> exact = jdbcTemplate.queryForList("SELECT id, name FROM channel_party WHERE tenant_id=? AND deleted=0"
                + " AND name=? LIMIT 2", tenant(), name.trim());
        if (exact.size() == 1) {
            return exact.get(0);
        }
        List<Map<String, Object>> fuzzy = jdbcTemplate.queryForList("SELECT id, name FROM channel_party WHERE tenant_id=? AND deleted=0"
                + " AND name LIKE ? LIMIT 2", tenant(), "%" + name.trim() + "%");
        return fuzzy.size() == 1 ? fuzzy.get(0) : null;
    }

    private void partyNote(List<String> notes, String label, String name) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        Map<String, Object> party = resolveParty(name);
        notes.add(party == null ? label + "「" + name.trim() + "」系统中不存在，确认后将新建为组织主体"
                : label + "将关联已有主体「" + party.get("name") + "」");
    }

    /** 名称解析为主体编号，不存在则新建组织主体（需要主体新增权限） */
    private Long partyId(String name) {
        Map<String, Object> party = resolveParty(name);
        if (party != null) {
            return ((Number) party.get("id")).longValue();
        }
        businessGuard.requirePermission("channel:party:create");
        PartySaveReqVO req = new PartySaveReqVO();
        req.setCode("PTY" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + RandomUtil.randomNumbers(4));
        req.setName(StrUtil.sub(name.trim(), 0, 200));
        req.setKind("organization");
        req.setOwnerUserId(businessGuard.actor());
        req.setStatus(0);
        req.setRemark("由业务助手创建");
        return partyService.createParty(req);
    }

    // ============================== 内部 ==============================

    /**
     * 四期（B-5）：AI 写操作执行时应当使用的乐观锁版本。
     *
     * <p>现状：确认卡片与挂起的工具调用都**没有保存「卡片生成时的 lock_version」**——卡片是只读预览，
     * 挂起状态只在 AG 模块内存里，台账 override_fields 也只记用户改过的业务字段。确认到执行之间还可能
     * 隔很久，所以按任务要求取最保守的做法（不新增数据库字段、不往模型输入里塞新键，免得模型把版本
     * 当成业务字段自己编）：
     *
     * <ol>
     *   <li>如果台账 override_fields 里确实记了版本（{@code versionKey}，留给确认方/运维补记），
     *       它必须与执行时的版本一致，否则拒绝并提示「数据已变更，请重新确认」；</li>
     *   <li>没记版本时用执行时读到的版本，这等价于「该单据自挂起以来 lock_version 没变才执行」：
     *       用户确认时看到的就是这个版本，期间被人改过就会在下游乐观锁上失败，期间有人正在改会等行锁
     *       后失败；任何失败都抛出可读的版本冲突，不会静默覆盖别人的修改。</li>
     * </ol>
     *
     * <p>这里返回现读版本并不是「无条件覆盖」——真正防止覆盖的是下游 Service 的乐观锁校验。
     *
     * @param input        合并用户修改后的执行参数
     * @param versionKey   覆盖字段里记录卡片版本时使用的 key
     * @param currentValue 执行时读到的 lock_version
     * @param label        单据名称，用于可读的错误提示
     */
    private Integer confirmedVersion(Map<String, Object> input, String versionKey, Object currentValue, String label) {
        Integer current = ((Number) currentValue).intValue();
        Object recorded = input == null ? null : input.get(versionKey);
        Integer snapshot = parseVersion(recorded);
        if (snapshot == null) {
            return current;
        }
        if (!snapshot.equals(current)) {
            throw new ServiceException(VERSION_CONFLICT.getCode(),
                    label + "在你确认之后已被改动，数据已变更，请重新确认后再执行");
        }
        return snapshot;
    }

    /**
     * F-15：解析覆盖字段里记录的版本号，与确认接口 {@code ChannelAgentConfirmService.isNumeric} 口径统一——
     * 只接受 int 范围内的非负整数（Number 或纯数字字符串）；负数、非数字、超出 int 范围（超长数字）一律返回 null，
     * 交由调用方回退到服务端版本，避免 {@code Integer.valueOf} 溢出抛 500。
     */
    private static Integer parseVersion(Object recorded) {
        if (recorded == null) {
            return null;
        }
        long value;
        if (recorded instanceof Integer || recorded instanceof Long || recorded instanceof Short
                || recorded instanceof Byte) {
            value = ((Number) recorded).longValue();
        } else if (recorded instanceof Number number) {
            double d = number.doubleValue();
            if (!Double.isFinite(d) || d != Math.rint(d) || d < 0 || d > Integer.MAX_VALUE) {
                return null;
            }
            return (int) d;
        } else {
            String text = String.valueOf(recorded).trim();
            if (!text.matches("\\d+")) {
                return null;
            }
            try {
                value = Long.parseLong(text);
            } catch (NumberFormatException overflow) {
                return null;
            }
        }
        return value >= 0 && value <= Integer.MAX_VALUE ? (int) value : null;
    }

    private Long visibleOpportunity(Map<String, Object> v, boolean write) {
        Long id = longValue(v, "opportunityId");
        businessGuard.requireOpportunity(id, write);
        return id;
    }

    private void opportunityFields(List<Field> fields, Long opportunityId) {
        fields.add(Field.of("opportunityId", "商机", "hidden", opportunityId, true));
        // 卡片上要让人看见这单真正叫什么、在哪个阶段：「改价格」「登记凭证」都是按商机编号定位的，
        // 只写编号的话，让助手「给二期这个单改成本价」时，人没法判断它认错了没有。
        String stage = opportunityStage(opportunityId);
        String label = opportunityName(opportunityId);
        if (stage != null) {
            label += "（" + stageLabel(stage) + "）";
        }
        fields.add(Field.of("opportunityName", "商机", "readonly", label, false));
    }


    public String opportunityName(Long id) {
        List<String> names = jdbcTemplate.queryForList("SELECT name FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                String.class, id, tenant());
        return names.isEmpty() ? String.valueOf(id) : names.get(0);
    }

    private String opportunityStage(Long id) {
        List<String> stages = jdbcTemplate.queryForList("SELECT stage FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                String.class, id, tenant());
        return stages.isEmpty() ? null : stages.get(0);
    }

    /** F-15：卡片生成时读一次商机的锁版本，作为确认时落台账的「版本快照」 */
    private Integer opportunityVersion(Long id) {
        List<Integer> versions = jdbcTemplate.queryForList("SELECT lock_version FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", Integer.class, id, tenant());
        return versions.isEmpty() ? null : versions.get(0);
    }

    private static String stageLabel(String stage) {
        return STAGES.stream().filter(option -> option.getValue().equals(stage)).map(Option::getLabel).findFirst()
                .orElse(StrUtil.nullToDefault(stage, "-"));
    }

    private static Map<String, Object> result(String reply, Long opportunityId, String key, Object value) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("reply", reply);
        output.put("opportunityId", opportunityId);
        output.put(key, value);
        return output;
    }

    private static String plain(Object value) {
        return value instanceof BigDecimal decimal ? decimal.stripTrailingZeros().toPlainString() : value == null ? null : value.toString();
    }

    private static String money(BigDecimal value) {
        return value == null ? "未填" : value.stripTrailingZeros().toPlainString() + " 元";
    }

    static String str(Map<String, Object> v, String key) {
        Object value = v == null ? null : v.get(key);
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    private static String required(Map<String, Object> v, String key, String label) {
        String value = str(v, key);
        if (value == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), label + "不能为空");
        }
        return value;
    }

    static Long longValue(Map<String, Object> v, String key) {
        Object value = v == null ? null : v.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null && String.valueOf(value).trim().matches("\\d+")) {
            return Long.valueOf(String.valueOf(value).trim());
        }
        throw new ServiceException(INVALID_REFERENCE.getCode(), "缺少或无效的编号：" + key);
    }

    private static BigDecimal optionalDecimal(Map<String, Object> v, String key) {
        String value = str(v, key);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value.replace(",", ""));
        } catch (NumberFormatException error) {
            throw exception(INVALID_AMOUNT);
        }
    }

    private static BigDecimal decimal(Map<String, Object> v, String key, String label) {
        BigDecimal value = optionalDecimal(v, key);
        if (value == null) {
            throw new ServiceException(INVALID_AMOUNT.getCode(), label + "不能为空");
        }
        return value;
    }

    static LocalDate date(Map<String, Object> v, String key) {
        String value = str(v, key);
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value.length() > 10 ? value.substring(0, 10) : value);
        } catch (Exception error) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "日期格式应为 yyyy-MM-dd：" + value);
        }
    }

    private Long tenant() {
        return ChannelTenantContext.tenantId();
    }

    /**
     * F-15：把「卡片生成时看到的锁版本」记成 hidden 字段，随 override_fields 落台账。
     *
     * <p>hidden 字段不可在卡片上改（{@link AgentToolCardVO.Field#editable()} 为 {@code !hidden && !readonly}，
     * 此字段为 hidden 时 editable() 为 false），因此它<b>不在</b> {@link #editableKeys} 返回的「业务可编辑字段」里；
     * 它由 {@link #channelVersionFields} 单独收集（key 以 Version 结尾的 hidden 字段），确认接口把它连同用户改的
     * 业务字段一起写进 override_fields。执行时 {@link #confirmedVersion} 用它和现读版本比对——这样整个回环闭环：
     * 「用户确认那一刻看到的是哪一版」就是执行时必须匹配的版本，期间被人改动就拒绝，不再静默覆盖。
     */
    private static void captureVersion(List<Field> fields, String key, Object version) {
        if (version != null) {
            fields.add(Field.of(key, "数据版本", "hidden", version, false));
        }
    }

    /**
     * 卡片上可修改的字段 key（仅 text/textarea/number/date/select 等，取 {@code editable()=!hidden && !readonly}）。
     * 隐藏的数据版本字段不在此列，由 {@link #channelVersionFields} 单独收集。
     */
    public static List<String> editableKeys(AgentToolCardVO card) {
        List<String> keys = new ArrayList<>();
        card.getFields().stream().filter(Field::editable).forEach(field -> keys.add(field.getKey()));
        return keys;
    }

    /**
     * F-15：卡片上复刻进 override_fields 的版本快照字段（key 以 Version 结尾的 hidden 字段）。
     * 由确认接口在重新预览卡片后取出来落台账，避免执行时用「现读版本」静默覆盖他人改动。
     */
    public static Map<String, Object> channelVersionFields(AgentToolCardVO card) {
        Map<String, Object> versions = new LinkedHashMap<>();
        card.getFields().stream()
                .filter(field -> "hidden".equals(field.getType()))
                .filter(field -> field.getKey() != null && field.getKey().endsWith("Version"))
                .filter(field -> field.getValue() != null)
                .forEach(field -> versions.put(field.getKey(), field.getValue()));
        return versions;
    }
}
