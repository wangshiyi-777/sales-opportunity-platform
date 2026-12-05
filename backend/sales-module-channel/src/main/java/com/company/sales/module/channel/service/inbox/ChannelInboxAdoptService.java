package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.delivery.ChannelDeliveryItemService;
import com.company.sales.module.channel.service.finance.ChannelFinanceInstructionService;
import com.company.sales.module.channel.service.followup.FollowUpServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

/**
 * 收件箱「确认入库」（二期 §2.1）。
 *
 * <p>只在这里调各业务的正式服务写账，且整批一个事务：任一条失败整批回滚，
 * 不会出现「跟进记上了、开票指令没发出去」的半截状态。
 *
 * <p>本期支持的卡片类型：{@code follow_up}（记跟进）、{@code finance_check} / {@code finance_invoice}
 * （转成财务指令）。{@code delivery_item} 等修改类卡片写进交付修改池（二期 Batch B），
 * 自动套范围门禁。
 */
@Service
public class ChannelInboxAdoptService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelFinanceInstructionService financeInstructionService;
    @Resource
    private ChannelDeliveryItemService deliveryItemService;

    @Transactional(rollbackFor = Exception.class)
    public int adopt(AdoptRequest request) {
        businessGuard.requirePermission("channel:inbox:adopt");
        businessGuard.lock("channel_inbox_item", request.id());

        Map<String, Object> item = jdbcTemplate.queryForList(
                        "SELECT status, raw_text, file_ids, parsed_payload FROM channel_inbox_item"
                                + " WHERE id=? AND tenant_id=? AND deleted=0", request.id(), ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
        if (!"pending_confirm".equals(item.get("status"))) {
            throw exception(INVALID_STATE);
        }
        List<Card> cards = request.cards() == null ? List.of() : request.cards();
        if (cards.isEmpty()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "至少勾选一件");
        }

        // 四期修复：原来一上来就要求「商机写权限」，现场实施 / 研发采纳自己项目的
        // 「现场反馈 / 交付待办」会被直接 403；而财务类卡片又完全没校验商机关系。
        // 改为按卡片类型分别鉴权，一批里只要有一类没权限就整批拒绝（避免半批入库）。
        boolean needsCommercial = cards.stream().anyMatch(ChannelInboxAdoptService::isFinanceCard);
        if (needsCommercial) {
            // 财务指令：必须对本单有商务写权限（与手工发起开票/查账同口径）
            businessGuard.requireOpportunity(request.opportunityId(), true);
        } else {
            // 跟进 / 交付类：商机负责人、交付负责人、事项责任人 都可以
            businessGuard.requireOpportunityOrAssignee(request.opportunityId());
        }

        // 本期财务指令需要已签本方合同：先取一个
        Long ownContractId = cards.stream().anyMatch(ChannelInboxAdoptService::isFinanceCard)
                ? firstSignedOwnContract(request.opportunityId())
                : null;
        List<Map<String, Object>> adopted = new ArrayList<>();
        for (Card card : cards) {
            switch (StrUtil.blankToDefault(card.kind(), "follow_up")) {
                case "follow_up" -> adoptFollowUp(request, card, (String) item.get("file_ids"), adopted);
                case "finance_check", "finance_invoice" -> adoptInstruction(request, card, ownContractId, adopted);
                case "delivery_item", "bug", "minor_tweak", "new_feature", "impl_task"
                        -> adoptDeliveryItem(request, card, adopted);
                default -> throw new ServiceException(INVALID_CONFIGURATION.getCode(), "不认识的卡片类型：" + card.kind());
            }
        }

        jdbcTemplate.update("UPDATE channel_inbox_item SET status='adopted', matched_opportunity_id=?, adopted_summary=?,"
                        + " updater=?, update_time=NOW() WHERE id=? AND tenant_id=? AND deleted=0",
                request.opportunityId(), new JSONArray(adopted).toString(),
                String.valueOf(businessGuard.actor()), request.id(), ChannelTenantContext.tenantId());
        businessGuard.record(request.opportunityId(), "inbox_item", request.id(), "adopt",
                null, Map.of("count", adopted.size()), "收件箱采纳入库 " + adopted.size() + " 件");
        return adopted.size();
    }

    /** 财务类卡片（开票 / 查账）：需要商务写权限 */
    private static boolean isFinanceCard(Card card) {
        String kind = StrUtil.blankToDefault(card.kind(), "follow_up");
        return "finance_check".equals(kind) || "finance_invoice".equals(kind);
    }

    /**
     * 采纳「记一笔」。
     *
     * <p>四期修复：原来调 {@code followUpService.createFollowUp}，它内部强校验
     * {@code channel:follow-up:create} 并 {@code lockOpportunity}——
     * 现场实施 / 研发没有跟进创建权限码，也没有商机商务写权限，点入库照样 403。
     *
     * <p>外层已经验过 {@code channel:inbox:adopt} + 本单关系（{@code requireOpportunityOrAssignee}），
     * 这里直接落一条跟进记录，与手机端「现场反馈」同一做法，并同步刷新商机的最后跟进时间。
     */
    private void adoptFollowUp(AdoptRequest request, Card card, String fileIds, List<Map<String, Object>> adopted) {
        Long actor = businessGuard.actor();
        LocalDateTime now = LocalDateTime.now();
        String content = StrUtil.maxLength(
                StrUtil.blankToDefault(card.content(), card.title()), 2000);
        // 用 KeyHolder 取主键：LAST_INSERT_ID() 只在同一条连接上有效，拆成两次 JdbcTemplate 调用
        // 可能落到不同连接上，取回来就是错的（会把上一笔跟进当成刚插的，业务事件也挂错编号）。
        Long followUpId = com.company.sales.module.channel.util.ChannelJdbc.insertReturningId(jdbcTemplate,
                "INSERT INTO channel_follow_up(opportunity_id, method, content, next_action,"
                        + " attachment_file_ids, occurred_time, author_user_id, creator, updater, tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?,?)",
                request.opportunityId(), "chat", content,
                StrUtil.maxLength(card.title(), 200), fileIds, now, actor,
                String.valueOf(actor), String.valueOf(actor), ChannelTenantContext.tenantId());
        // 同步刷新最后跟进时间，让「停滞」提醒自然消失
        jdbcTemplate.update("UPDATE channel_opportunity SET last_follow_up_time=?, lock_version=lock_version+1, updater=?"
                        + " WHERE id=? AND tenant_id=? AND deleted=0",
                now, String.valueOf(actor), request.opportunityId(), ChannelTenantContext.tenantId());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "follow_up");
        result.put("id", followUpId);
        adopted.add(result);
    }

    private void adoptInstruction(AdoptRequest request, Card card, Long contractId, List<Map<String, Object>> adopted) {
        if (contractId == null) {
            throw exception(INVALID_REFERENCE, "该项目还没有已签的本方合同，不能发起开票或查账");
        }
        String type = "finance_invoice".equals(card.kind()) ? "issue_invoice" : "check_receipt";
        BigDecimal amount = card.amount() == null ? null : card.amount();
        if (amount == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "财务指令必须填写金额");
        }
        Long id = financeInstructionService.create(new ChannelFinanceInstructionService.Request(
                type, request.opportunityId(), contractId, null, amount, null, null, null,
                StrUtil.maxLength(card.title(), 490), null, null));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", card.kind());
        result.put("id", id);
        adopted.add(result);
    }

    /**
     * 交付修改项：写进交付池。
     *
     * <p>走 {@code createFromInbox}（收件采纳专用）：照常套范围门禁
     * （新增功能 / 超阈值微调会锁成待拍板），但不校验派单权限——现场实施 / 研发没有派单权。
     */
    private void adoptDeliveryItem(AdoptRequest request, Card card, List<Map<String, Object>> adopted) {
        List<Long> projects = jdbcTemplate.queryForList(
                "SELECT id FROM channel_project WHERE opportunity_id=? AND tenant_id=? AND deleted=0 ORDER BY id LIMIT 1",
                Long.class, request.opportunityId(), ChannelTenantContext.tenantId());
        if (projects.isEmpty()) {
            throw new ServiceException(INVALID_REFERENCE.getCode(), "这个商机还没有交付项目，建好项目后再采纳修改项");
        }
        // AI 拆出的 delivery_item 不带细分类型：默认按「沟通微调」入池，PM 可再改；
        // 想直接定性为新增功能，请在交付池里改类型（会自动触发范围门禁）
        String kind = "minor_tweak";
        BigDecimal manDays = card.amount() == null ? new BigDecimal("0.50") : card.amount();
        // 四期修复：不能调 deliveryItemService.create——它内部校验派单权限
        // （channel:delivery-item:create）和 lockProjectForDelivery，实施/研发会被拦。
        // createFromInbox 只做项目归属校验 + 范围门禁，权限已在本方法外层验过。
        Long itemId = deliveryItemService.createFromInbox(
                projects.get(0), request.opportunityId(), request.id(), kind,
                StrUtil.maxLength(StrUtil.blankToDefault(card.title(), "客户修改"), 290),
                card.content(), manDays);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "delivery_item");
        result.put("id", itemId);
        adopted.add(result);
    }

    private Long firstSignedOwnContract(Long opportunityId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT id FROM channel_contract WHERE opportunity_id=? AND tenant_id=?"
                        + " AND deleted=0 AND kind='own' AND status='signed' ORDER BY id LIMIT 1",
                Long.class, opportunityId, ChannelTenantContext.tenantId());
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** 采纳入参 */
    public record AdoptRequest(Long id, Long opportunityId, List<Card> cards) {
    }

    /** 一张卡片。kind 走原样透传，rawKind 保留原始分类供交付池映射 */
    public record Card(String kind, String title, String content, BigDecimal amount) {
        String rawKind() {
            return kind == null ? "follow_up" : kind;
        }
    }
}
