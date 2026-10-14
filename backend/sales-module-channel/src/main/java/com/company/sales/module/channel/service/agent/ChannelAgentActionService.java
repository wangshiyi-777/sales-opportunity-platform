package com.company.sales.module.channel.service.agent;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO.Field;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO.Option;
import com.company.sales.module.channel.controller.admin.agent.vo.AgentChatRespVO.PendingCard;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.controller.admin.invoice.vo.InvoiceSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO;
import com.company.sales.module.channel.controller.admin.party.vo.PartySaveReqVO;
import com.company.sales.module.channel.controller.admin.receipt.vo.ReceiptSaveReqVO;
import com.company.sales.module.channel.controller.admin.requirement.vo.RequirementSaveReqVO;
import com.company.sales.module.channel.dal.dataobject.aitoolcall.AiToolCallDO;
import com.company.sales.module.channel.dal.mysql.aitoolcall.AiToolCallMapper;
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
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 助手写操作：生成「可编辑的待确认卡片」，用户确认后按正式业务接口执行。
 *
 * <p>所有写操作都不在对话当下执行：卡片字段落库为 {@code channel_ai_tool_call(status=awaiting_confirmation)}，
 * 确认时只接受该卡片定义过的可编辑字段，再调用正式 Service（重新校验功能权限、商机写权限、状态与金额规则）。
 */
@Slf4j
@Service
public class ChannelAgentActionService {

    public static final String CREATE_OPPORTUNITY = "opportunity.create";
    public static final String RECORD_FOLLOW_UP = "follow_up.create";
    public static final String CREATE_REQUIREMENT = "requirement.create";
    public static final String CHANGE_STAGE = "opportunity.change_stage";
    public static final String REGISTER_RECEIPT = "receipt.create";
    public static final String REGISTER_INVOICE = "invoice.create";
    public static final String COMPLETE_TASK = "task.complete";

    private static final int EXPIRE_MINUTES = 60;

    static final List<Option> METHODS = List.of(Option.of("phone", "电话"), Option.of("chat", "即时消息"),
            Option.of("meeting", "会议/拜访"), Option.of("email", "邮件"), Option.of("other", "其他"));
    static final List<Option> STAGES = List.of(Option.of("new", "新建"), Option.of("discovery", "需求沟通"),
            Option.of("proposal", "方案"), Option.of("quotation", "报价"), Option.of("negotiation", "招标/谈判"),
            Option.of("won", "赢单"), Option.of("lost", "丢单"));

    @Resource private JdbcTemplate jdbcTemplate;
    @Resource private PlatformTransactionManager transactionManager;
    @Resource private AiToolCallMapper aiToolCallMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private OpportunityService opportunityService;
    @Resource private ChannelOpportunityAssociationService associationService;
    @Resource private PartyService partyService;
    @Resource private FollowUpService followUpService;
    @Resource private RequirementService requirementService;
    @Resource private ReceiptService receiptService;
    @Resource private ChannelInvoiceService invoiceService;
    @Resource private ChannelReminderService reminderService;

    // ============================== 生成待确认卡片 ==============================

    /** 落库一条待确认操作并返回卡片。fields 中 hidden/readonly 字段确认时不可修改 */
    public PendingCard createPending(Long runId, int sequenceNo, String actionType, String title,
                                     List<String> notes, List<Field> fields) {
        Map<String, Object> values = new LinkedHashMap<>();
        fields.forEach(field -> values.put(field.getKey(), field.getValue()));
        AiToolCallDO call = new AiToolCallDO();
        call.setAiRunId(runId);
        call.setSequenceNo(sequenceNo);
        call.setToolCode(actionType);
        call.setOperation("write");
        call.setInputSnapshot(JsonUtils.toJsonString(values));
        call.setPreviewSnapshot(JsonUtils.toJsonString(Map.of("title", title, "notes", notes, "fields", fields)));
        call.setStatus("awaiting_confirmation");
        call.setRequestKey(UUID.randomUUID().toString());
        aiToolCallMapper.insert(call);
        PendingCard card = new PendingCard();
        card.setActionId(call.getId());
        card.setActionType(actionType);
        card.setTitle(title);
        card.setNotes(notes);
        card.setFields(fields);
        card.setExpireTime(LocalDateTime.now().plusMinutes(EXPIRE_MINUTES));
        return card;
    }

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

    /** 参与方说明：已存在的关联，不存在的提示将新建 */
    public void partyNote(List<String> notes, String label, String name) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        Map<String, Object> party = resolveParty(name);
        notes.add(party == null ? label + "「" + name.trim() + "」系统中不存在，确认后将新建为组织主体"
                : label + "将关联已有主体「" + party.get("name") + "」");
    }

    // ============================== 确认 / 取消 ==============================

    public Map<String, Object> confirm(Long actionId, boolean accept, Map<String, Object> overrides, String agentCode) {
        Long actor = businessGuard.actor();
        Map<String, Object> action = loadPending(actionId, actor, agentCode);
        Long runId = ((Number) action.get("ai_run_id")).longValue();
        String type = String.valueOf(action.get("tool_code"));
        if (!accept) {
            jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='rejected', ended_time=NOW(), updater=? WHERE id=? AND tenant_id=?"
                    + " AND status='awaiting_confirmation'", actor.toString(), actionId, tenant());
            markRun(runId, actor, "rejected", Map.of("actionId", actionId, "result", "用户取消"));
            return Map.of("reply", "已取消，没有修改任何数据。");
        }
        Map<String, Object> values = merge(action, overrides);
        try {
            return new TransactionTemplate(transactionManager).execute(status -> {
                int claimed = jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='confirmed', confirmed_by=?, confirmed_time=NOW(),"
                        + " started_time=NOW(), input_snapshot=?, updater=? WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'",
                        actor, JsonUtils.toJsonString(values), actor.toString(), actionId, tenant());
                if (claimed != 1) {
                    throw exception(AI_ACTION_INVALID);
                }
                Map<String, Object> output = execute(type, values);
                jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='succeeded', output_snapshot=?, ended_time=NOW(), updater=?"
                        + " WHERE id=? AND tenant_id=?", JsonUtils.toJsonString(output), actor.toString(), actionId, tenant());
                markRun(runId, actor, "accepted", output);
                return output;
            });
        } catch (ServiceException error) {
            if (!Objects.equals(error.getCode(), AI_ACTION_INVALID.getCode())) {
                jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='failed', error_summary=?, ended_time=NOW(), updater=?"
                        + " WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'",
                        StrUtil.maxLength(error.getMessage(), 500), actor.toString(), actionId, tenant());
            }
            throw error;
        }
    }

    private Map<String, Object> loadPending(Long actionId, Long actor, String agentCode) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList("SELECT call_record.ai_run_id, call_record.tool_code,"
                + " call_record.input_snapshot, call_record.preview_snapshot, call_record.create_time FROM channel_ai_tool_call call_record"
                + " JOIN channel_ai_run run ON run.id=call_record.ai_run_id AND run.tenant_id=call_record.tenant_id AND run.deleted=0"
                + " WHERE call_record.id=? AND call_record.tenant_id=? AND call_record.deleted=0 AND call_record.operation='write'"
                + " AND call_record.status='awaiting_confirmation' AND run.actor_user_id=? AND run.agent_code=?",
                actionId, tenant(), actor, agentCode);
        if (rows.isEmpty()) {
            throw exception(AI_ACTION_INVALID);
        }
        Object created = rows.get(0).get("create_time");
        LocalDateTime createTime = created instanceof java.sql.Timestamp timestamp ? timestamp.toLocalDateTime()
                : created instanceof LocalDateTime time ? time : null;
        if (createTime == null || createTime.plusMinutes(EXPIRE_MINUTES).isBefore(LocalDateTime.now())) {
            jdbcTemplate.update("UPDATE channel_ai_tool_call SET status='rejected', error_summary='已过期', ended_time=NOW()"
                    + " WHERE id=? AND tenant_id=? AND status='awaiting_confirmation'", actionId, tenant());
            throw exception(AI_ACTION_INVALID);
        }
        return rows.get(0);
    }

    /** 合并用户在卡片上的修改：只接受卡片定义过、且非 hidden/readonly 的字段 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> merge(Map<String, Object> action, Map<String, Object> overrides) {
        Map<String, Object> values = new LinkedHashMap<>(JsonUtils.parseObject(String.valueOf(action.get("input_snapshot")), Map.class));
        if (overrides == null || overrides.isEmpty()) {
            return values;
        }
        Map<String, Object> preview = JsonUtils.parseObject(String.valueOf(action.get("preview_snapshot")), Map.class);
        Set<String> editable = new HashSet<>();
        for (Object item : (List<Object>) preview.getOrDefault("fields", List.of())) {
            Map<String, Object> field = (Map<String, Object>) item;
            String type = String.valueOf(field.get("type"));
            if (!"hidden".equals(type) && !"readonly".equals(type)) {
                editable.add(String.valueOf(field.get("key")));
            }
        }
        overrides.forEach((key, value) -> {
            if (editable.contains(key)) {
                values.put(key, value);
            }
        });
        return values;
    }

    private void markRun(Long runId, Long actor, String adoption, Object result) {
        jdbcTemplate.update("UPDATE channel_ai_run SET adoption_status=?, adopted_by=?, adopted_time=NOW(), adoption_result=?, updater=?"
                + " WHERE id=? AND tenant_id=? AND adoption_status='pending'", adoption, actor, JsonUtils.toJsonString(result),
                actor.toString(), runId, tenant());
    }

    // ============================== 执行 ==============================

    private Map<String, Object> execute(String type, Map<String, Object> v) {
        return switch (type) {
            case CREATE_OPPORTUNITY -> createOpportunity(v);
            case RECORD_FOLLOW_UP -> {
                Long opportunityId = longValue(v, "opportunityId");
                Long id = followUp(opportunityId, str(v, "method"), required(v, "content", "沟通内容"), str(v, "nextAction"), date(v, "nextFollowUpDate"));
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
                yield result("已登记" + ("question".equals(req.getKind()) ? "待确认问题" : "需求") + "，状态为待客户确认。", opportunityId, "requirementId", id);
            }
            case CHANGE_STAGE -> {
                Long opportunityId = longValue(v, "opportunityId");
                Integer lockVersion = jdbcTemplate.queryForObject("SELECT lock_version FROM channel_opportunity WHERE id=? AND tenant_id=? AND deleted=0",
                        Integer.class, opportunityId, tenant());
                ChannelStatusReqVO req = new ChannelStatusReqVO();
                req.setId(opportunityId);
                req.setLockVersion(lockVersion);
                req.setStatus(required(v, "stage", "目标阶段"));
                req.setReason(str(v, "reason"));
                opportunityService.changeStage(req);
                yield result("商机阶段已更新。", opportunityId, "stage", req.getStatus());
            }
            case REGISTER_RECEIPT -> {
                Long opportunityId = longValue(v, "opportunityId");
                Long payerId = partyId(required(v, "payerName", "付款方"));
                ReceiptSaveReqVO req = new ReceiptSaveReqVO();
                req.setOpportunityId(opportunityId);
                req.setCode("RCV" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + RandomUtil.randomNumbers(3));
                req.setRequestKey("agent-" + UUID.randomUUID());
                req.setPayerPartyId(payerId);
                req.setAmount(decimal(v, "amount", "到账金额"));
                req.setCurrency("CNY");
                LocalDate received = date(v, "receivedDate");
                req.setReceivedTime((received == null ? LocalDate.now() : received).atStartOfDay());
                req.setBankReference(str(v, "bankReference"));
                req.setStatus("draft");
                Long id = receiptService.createReceipt(req);
                yield result("已登记待核验到账，请财务在「到账」中确认后再核销。", opportunityId, "receiptId", id);
            }
            case REGISTER_INVOICE -> {
                InvoiceSaveReqVO req = new InvoiceSaveReqVO();
                req.setReceivablePlanId(longValue(v, "receivablePlanId"));
                req.setRequestKey("agent-" + UUID.randomUUID());
                req.setInvoiceType("special".equals(str(v, "invoiceType")) ? "special" : "normal");
                req.setAmount(decimal(v, "amount", "开票金额"));
                req.setOwnerUserId(businessGuard.actor());
                req.setRemark(str(v, "remark"));
                Long id = invoiceService.saveDraft(req);
                Long opportunityId = jdbcTemplate.queryForObject("SELECT opportunity_id FROM channel_invoice WHERE id=?", Long.class, id);
                yield result("已登记待开票，开具后请在「开票」中登记发票号码。", opportunityId, "invoiceId", id);
            }
            case COMPLETE_TASK -> {
                Long taskId = longValue(v, "taskId");
                Map<String, Object> task = jdbcTemplate.queryForMap("SELECT opportunity_id, lock_version FROM channel_task WHERE id=? AND tenant_id=?",
                        taskId, tenant());
                ChannelStatusReqVO req = new ChannelStatusReqVO();
                req.setId(taskId);
                req.setLockVersion(((Number) task.get("lock_version")).intValue());
                req.setStatus("completed");
                req.setReason(required(v, "result", "处理结果"));
                reminderService.changeTaskStatus(req);
                yield result("待办已完成。", ((Number) task.get("opportunity_id")).longValue(), "taskId", taskId);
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

    // ============================== 取值工具 ==============================

    private static Map<String, Object> result(String reply, Long opportunityId, String key, Object value) {
        Map<String, Object> output = new LinkedHashMap<>();
        output.put("reply", reply);
        output.put("opportunityId", opportunityId);
        output.put(key, value);
        return output;
    }

    static String str(Map<String, Object> v, String key) {
        Object value = v.get(key);
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    private static String required(Map<String, Object> v, String key, String label) {
        String value = str(v, key);
        if (value == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), label + "不能为空");
        }
        return value;
    }

    private static Long longValue(Map<String, Object> v, String key) {
        Object value = v.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value != null && String.valueOf(value).matches("\\d+")) {
            return Long.valueOf(String.valueOf(value));
        }
        throw exception(INVALID_REFERENCE);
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
}
