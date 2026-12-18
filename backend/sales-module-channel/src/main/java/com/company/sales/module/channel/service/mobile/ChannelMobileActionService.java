package com.company.sales.module.channel.service.mobile;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.common.vo.ChannelStatusReqVO;
import com.company.sales.module.channel.controller.admin.followup.vo.FollowUpSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryService;
import com.company.sales.module.channel.service.followup.FollowUpServiceImpl;
import com.company.sales.module.channel.service.reminder.ChannelRiskSnoozeService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 移动端闭环动作（三期 §4.3）：待办完成/顺延、交付事项流转、现场反馈、验收凭证上传。
 *
 * <p>全部复用既有服务（交付池、交付服务、跟进服务、风险静默），
 * 不在手机端另起一套写账逻辑。
 */
@Service
public class ChannelMobileActionService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDeliveryItemService deliveryItemService;
    @Resource
    private ChannelDeliveryService deliveryService;
    @Resource
    private FollowUpServiceImpl followUpService;
    @Resource
    private ChannelRiskSnoozeService snoozeService;

    /**
     * 手机待办完成。
     *
     * <p>手机上的「待办」来自实时风险清单（不是落库任务），所以完成 = 把这类风险静默到很久以后；
     * 若调用方给了结果说明，同时记一条跟进，留痕。
     */
    @Transactional(rollbackFor = Exception.class)
    public void completeTask(String kind, Long opportunityId, Long channelPartyId, String fingerprint, String result) {
        businessGuard.requirePermission("channel:task:update");
        // 四期（M-1）：渠道级待办（还款承诺、诉讼时效）没有商机编号，只要带渠道编号即可
        if (StrUtil.isBlank(kind) || (opportunityId == null && channelPartyId == null)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "缺少待办类型，或所属商机 / 渠道");
        }
        // 四期安全修复：原来只校验权限码，不校验这单能不能看——
        // 有这个权限的人可以把任意商机的逾期/停滞提醒静默 10 年。
        if (opportunityId != null) {
            // 四期（P-6）：静默会递增 lock_version，必须写权限（或本单交付事项责任人），
            // 不能只凭「看得见」就动。
            businessGuard.requireOpportunityWritableOrAssignee(opportunityId);
        }
        // 静默到 10 年后：等于永久关闭这条风险（到期前不会再冒出来）
        snoozeService.snooze(kind, opportunityId, channelPartyId, fingerprint, LocalDate.now().plusYears(10));
        if (StrUtil.isNotBlank(result)) {
            // 四期（M-2）：原来调 createFollowUp —— 它要求商机写权限，实施/研发/财务完成待办时整笔回滚，
            // 连「静默」都失败了。这里与手机端现场反馈同一做法：直接落一条跟进并刷新最后跟进时间。
            Long actor = businessGuard.actor();
            LocalDateTime now = LocalDateTime.now();
            String content = StrUtil.maxLength(result, 2000);
            if (opportunityId != null) {
                // 商机级待办：记一条跟进（channel_follow_up.opportunity_id 非空）
                jdbcTemplate.update("INSERT INTO channel_follow_up(opportunity_id, method, content, occurred_time, author_user_id,"
                                + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?)",
                        opportunityId, "chat", content, now, actor,
                        String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
                jdbcTemplate.update("UPDATE channel_opportunity SET last_follow_up_time=?, lock_version=lock_version+1, updater=?"
                                + " WHERE id=? AND tenant_id=? AND deleted=0",
                        now, String.valueOf(actor), opportunityId, ChannelTenantContext.tenantId());
            } else if (channelPartyId != null) {
                // 渠道级待办（还款承诺 / 诉讼时效）没有商机，跟进表写不进去：
                // 改为落一条催款日志，既留下现场说法，也不会因为 opportunity_id 非空而整笔回滚。
                jdbcTemplate.update("INSERT INTO channel_collection_log(channel_party_id, log_date, way, result, content,"
                                + " request_key, creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?,?)",
                        channelPartyId, LocalDate.now(), "wechat", "other", content,
                        fingerprintHash(kind, channelPartyId, actor, fingerprint, now),
                        String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
            }
        }
    }

    /** 手机完成渠道级待办时生成催款日志幂等键（同一条待办重复提交不重复写） */
    private static String fingerprintHash(String kind, Long channelPartyId, Long actor, String fingerprint, LocalDateTime now) {
        String seed = StrUtil.isNotBlank(fingerprint)
                ? kind + "|" + channelPartyId + "|" + fingerprint
                : kind + "|" + channelPartyId + "|" + actor + "|" + now;
        return "mobile-task-" + Integer.toHexString(seed.hashCode());
    }

    /** 手机待办顺延：1 天 / 3 天 / 下周一 */
    @Transactional(rollbackFor = Exception.class)
    public void postponeTask(String kind, Long opportunityId, Long channelPartyId, String fingerprint, String preset) {
        businessGuard.requirePermission("channel:task:update");
        // 四期（M-1）：渠道级待办同样允许
        if (StrUtil.isBlank(kind) || (opportunityId == null && channelPartyId == null)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "缺少待办类型，或所属商机 / 渠道");
        }
        // 四期安全修复：同 completeTask，顺延也要写权限
        if (opportunityId != null) {
            businessGuard.requireOpportunityWritableOrAssignee(opportunityId);
        }
        LocalDate today = LocalDate.now();
        LocalDate until = switch (StrUtil.blankToDefault(preset, "1d")) {
            case "3d" -> today.plusDays(3);
            case "next_mon" -> {
                int dow = today.getDayOfWeek().getValue();   // 1=周一 … 7=周日
                yield today.plusDays(dow == 1 ? 7 : (8 - dow));
            }
            default -> today.plusDays(1);
        };
        snoozeService.snooze(kind, opportunityId, channelPartyId, fingerprint, until);
    }

    /** 交付事项流转（手机打勾） */
    public void changeDeliveryStatus(Long id, String status) {
        deliveryItemService.changeStatus(new ChannelDeliveryItemService.StatusRequest(id, status, null));
    }

    /**
     * 记一条客户现场反馈：写进该商机的跟进（来源标为现场），
     * 需要的话可同时落一条交付事项。
     */
    @Transactional(rollbackFor = Exception.class)
    public Long recordOnsiteFeedback(Long opportunityId, String text, Long projectId) {
        businessGuard.requirePermission("channel:inbox:create");
        // 现场实施没有商机写权限：只要是这条商机下被指派的交付事项处理人，就允许记现场反馈
        businessGuard.requireOpportunityOrAssignee(opportunityId);
        if (StrUtil.isBlank(text)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请填写现场反馈内容");
        }
        // 不能走 followUpService.createFollowUp —— 它内部会 lockOpportunity 强校验商机写权限，
        // 实施/研发会被拦。这里直接落一条跟进记录，并用事件留痕。
        Long actor = businessGuard.actor();
        String content = StrUtil.maxLength("【现场反馈】" + text.trim(), 2000);
        // 用 KeyHolder 取主键：拆成两次 JdbcTemplate 调用时 LAST_INSERT_ID() 可能落到另一条连接，
        // 会把上一条跟进当成刚插的，事件与返回编号都挂错。
        Long followUpId = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_follow_up(opportunity_id, method, content, occurred_time, author_user_id,"
                        + " creator, updater, tenant_id) VALUES(?,?,?,?,?,?,?,?)",
                opportunityId, "chat", content, LocalDateTime.now(), actor,
                String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
        // 同步刷新商机的最后跟进时间，让「停滞」提醒自然消失
        jdbcTemplate.update("UPDATE channel_opportunity SET last_follow_up_time=?, lock_version=lock_version+1, updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                LocalDateTime.now(), String.valueOf(actor), opportunityId, ChannelTenantContext.tenantId());
        businessGuard.record(opportunityId, "follow_up", followUpId, "onsite_feedback", null,
                Map.of("content", content), "手机端记录客户现场反馈");
        return followUpId;
    }

    /**
     * 手机上传验收凭证并提交里程碑完成（拍照签字验收单）。
     *
     * @param milestoneId 里程碑编号
     * @param fileIds     验收附件（infra_file 编号 JSON 数组）
     * @param result      验收意见
     */
    public void submitAcceptance(Long milestoneId, String fileIds, String result) {
        businessGuard.requirePermission("channel:acceptance:confirm");
        // 里程碑所属项目的被指派实施 / 研发也允许提交（他们有 confirm 权限但没有商机写权限）
        businessGuard.requireMilestoneOrAssignee(milestoneId);
        if (StrUtil.isBlank(fileIds)) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "请先拍照或选择验收单");
        }
        var request = new com.company.sales.module.channel.controller.admin.acceptance.vo.MilestoneCompleteReqVO();
        request.setId(milestoneId);
        request.setCompletedDate(LocalDate.now());
        request.setResult(StrUtil.maxLength(StrUtil.blankToDefault(result, "现场验收通过（手机上传）"), 2000));
        request.setAttachmentFileIds(fileIds);
        deliveryService.completeMilestone(request);
    }

    /** 手机：我名下未关闭的交付事项 + 临期里程碑 */
    public Map<String, Object> myWork() {
        businessGuard.requirePermission("channel:delivery-item:query");
        Long actor = businessGuard.actor();
        Long tenant = ChannelTenantContext.tenantId();
        Map<String, Object> out = new LinkedHashMap<>();

        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT i.id, i.title, i.item_kind, i.scope_gate_status, i.status, i.due_date, i.project_id,"
                        + " p.name AS project_name, i.opportunity_id"
                        + " FROM channel_delivery_item i"
                        + " LEFT JOIN channel_project p ON p.id=i.project_id AND p.tenant_id=i.tenant_id AND p.deleted=0"
                        + " WHERE i.tenant_id=? AND i.deleted=0 AND i.assignee_user_id=? AND i.status<>'closed'"
                        + " ORDER BY i.due_date IS NULL, i.due_date, i.id",
                tenant, actor)) {
            items.add(row);
        }
        out.put("deliveryItems", items);

        // 临期里程碑：我负责项目里 7 天内计划完成、还没通过的
        out.put("upcomingMilestones", jdbcTemplate.queryForList(
                "SELECT a.id, a.name, a.planned_date, p.id AS project_id, p.name AS project_name"
                        + " FROM channel_acceptance a JOIN channel_project p ON p.id=a.project_id AND p.tenant_id=a.tenant_id"
                        + " WHERE a.tenant_id=? AND a.deleted=0 AND p.deleted=0 AND a.status<>'passed'"
                        + " AND p.owner_user_id=? AND a.planned_date IS NOT NULL"
                        + " AND a.planned_date <= DATE_ADD(CURDATE(), INTERVAL 7 DAY)"
                        + " ORDER BY a.planned_date LIMIT 20", tenant, actor));
        return out;
    }

    /** 手机：给某个商机可下发的财务指令目标（已签本方合同 + 首期） */
    public List<Map<String, Object>> instructionTargets(Long opportunityId) {
        businessGuard.requireOpportunity(opportunityId, false);
        return jdbcTemplate.queryForList(
                "SELECT c.id AS contract_id, c.name AS contract_name, p.id AS plan_id, p.installment_no,"
                        + " p.amount, p.name AS plan_name"
                        + " FROM channel_contract c"
                        + " LEFT JOIN channel_receivable_plan p ON p.contract_id=c.id AND p.tenant_id=c.tenant_id"
                        + "   AND p.deleted=0 AND p.status='active'"
                        + " WHERE c.opportunity_id=? AND c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status='signed'"
                        + " ORDER BY c.id, p.installment_no",
                opportunityId, ChannelTenantContext.tenantId());
    }

    /** 手机：最终客户可拨号联系人（仅 capCustomerContact） */
    public List<Map<String, Object>> customerContacts(Long opportunityId) {
        if (!businessGuard.hasPermission("channel:customer-contact:view")) {
            return List.of();
        }
        // 只要满足「客户联系方式」能力即可（实施/PM 没有售前权限也能看对接人，但看不到渠道商）
        businessGuard.requireOpportunity(opportunityId, false);
        return jdbcTemplate.queryForList(
                // 联系人表只有 phone / position 两列（没有 mobile / title）：旧 SQL 每次都报 bad SQL grammar，手机端看不到客户对接人
                "SELECT pc.name, pc.phone AS mobile, pc.phone, pc.position AS title"
                        + " FROM channel_opportunity_party opp"
                        + " JOIN channel_party_contact pc ON pc.party_id=opp.party_id AND pc.tenant_id=opp.tenant_id AND pc.deleted=0"
                        + " WHERE opp.opportunity_id=? AND opp.tenant_id=? AND opp.deleted=0 AND opp.role='end_customer'"
                        + " ORDER BY pc.id", opportunityId, ChannelTenantContext.tenantId());
    }
}
