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
    @Resource
    private ChannelInboxAdoptExtraHandler extraHandler;

    @Transactional(rollbackFor = Exception.class)
    public int adopt(AdoptRequest request) {
        businessGuard.requirePermission("channel:inbox:adopt");
        businessGuard.lock("channel_inbox_item", request.id());

        Map<String, Object> item = jdbcTemplate.queryForList(
                        "SELECT status, raw_text, file_ids, parsed_payload FROM channel_inbox_item"
                                + " WHERE id=? AND tenant_id=? AND deleted=0", request.id(), ChannelTenantContext.tenantId())
                .stream().findFirst().orElseThrow(() -> exception(INVALID_REFERENCE));
        if (!"pending_confirm".equals(item.get("status"))) {
            // 重复点「确认入库」或别人已处理：说清楚是已经处理过，不是系统出错
            throw new com.company.sales.framework.common.exception.ServiceException(INVALID_STATE.getCode(),
                    "ignored".equals(item.get("status")) ? "这条已经被忽略了，刷新看看" : "这条已经入库过了，刷新看看");
        }
        List<Card> cards = request.cards() == null ? List.of() : request.cards();
        if (cards.isEmpty()) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "至少勾选一件");
        }

        // 认领商机（用户选定的）与新建商机严格分开：
        // 财务指令与还款承诺只能挂已认领商机（那条商机才有主渠道、本方合同）；
        // 新建商机只承接跟进与交付修改项，避免把债务挂到刚建出来、无主渠道的新商机上整批回滚。
        List<Map<String, Object>> adopted = new ArrayList<>();
        Long claimedOpportunityId = request.opportunityId();
        Card lead = cards.stream().filter(ChannelInboxAdoptExtraHandler::isNewOpportunity).findFirst().orElse(null);
        boolean needsFinance = cards.stream().anyMatch(ChannelInboxAdoptService::isFinanceCard);
        boolean needsDebtPromise = cards.stream().anyMatch(ChannelInboxAdoptExtraHandler::isDebtPromise);
        if ((needsFinance || needsDebtPromise) && claimedOpportunityId == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(),
                    needsDebtPromise ? "还款承诺要挂在已有项目上" : "开票与查账要挂在已有项目上");
        }

        // 本批是否只往已认领商机上写（无新线索），用于「只要有一类没权限就整批拒绝」的鉴权。
        // 认领商机存在时一律按卡片类型校验本单关系；纯新线索批次由 createOpportunity 自身鉴权。
        if (claimedOpportunityId != null) {
            if (needsFinance) {
                businessGuard.requireOpportunity(claimedOpportunityId, true);
            } else {
                businessGuard.requireOpportunityOrAssignee(claimedOpportunityId);
            }
        }

        Long createdOpportunityId = null;
        if (lead != null) {
            createdOpportunityId = extraHandler.createOpportunity(lead, request.id());
            Map<String, Object> created = new LinkedHashMap<>();
            created.put("kind", "new_opportunity");
            created.put("id", createdOpportunityId);
            adopted.add(created);
        }
        // 跟进 / 交付类挂在「本批归属商机」：有新建商机就挂新的，否则挂已认领的
        Long contentOpportunityId = createdOpportunityId != null ? createdOpportunityId : claimedOpportunityId;
        AdoptRequest resolved = new AdoptRequest(request.id(), contentOpportunityId, cards);

        // 财务指令需要已签本方合同：只认已认领商机
        Long ownContractId = needsFinance ? firstSignedOwnContract(claimedOpportunityId) : null;
        String fileIds = (String) item.get("file_ids");
        for (int index = 0; index < cards.size(); index++) {
            Card card = cards.get(index);
            switch (StrUtil.blankToDefault(card.kind(), "follow_up")) {
                case "new_opportunity" -> {
                    // 已在上面建好，这里不重复处理
                }
                case "follow_up" -> adoptFollowUp(resolved, card, fileIds, adopted);
                case "finance_check", "finance_invoice"
                        -> adoptInstruction(request.id(), claimedOpportunityId, card, ownContractId, index, adopted);
                case "debt_promise"
                        -> extraHandler.createDebtPromise(claimedOpportunityId, request.id(), index, card, adopted);
                case "delivery_item", "bug", "minor_tweak", "new_feature", "impl_task"
                        -> adoptDeliveryItem(resolved, card, adopted);
                default -> throw new ServiceException(INVALID_CONFIGURATION.getCode(), "不认识的卡片类型：" + card.kind());
            }
        }

        // 收件行归属：优先记新建商机（这是本件的主要产出），没有新建就记已认领商机
        Long ownerOpportunityId = createdOpportunityId != null ? createdOpportunityId : claimedOpportunityId;
        jdbcTemplate.update("UPDATE channel_inbox_item SET status='adopted', matched_opportunity_id=?, adopted_summary=?,"
                        + " updater=?, update_time=NOW() WHERE id=? AND tenant_id=? AND deleted=0",
                ownerOpportunityId, new JSONArray(adopted).toString(),
                String.valueOf(businessGuard.actor()), request.id(), ChannelTenantContext.tenantId());
        businessGuard.record(ownerOpportunityId, "inbox_item", request.id(), "adopt",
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

    private void adoptInstruction(Long inboxId, Long opportunityId, Card card, Long contractId, int cardIndex,
                                  List<Map<String, Object>> adopted) {
        if (contractId == null) {
            throw exception(INVALID_REFERENCE, "该项目还没有已签的本方合同，不能发起开票或查账");
        }
        String type = "finance_invoice".equals(card.kind()) ? "issue_invoice" : "check_receipt";
        BigDecimal amount = card.amount() == null ? null : card.amount();
        if (amount == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "财务指令必须填写金额");
        }
        // 幂等键按「收件 + 卡片序号」固定：重复点入库不会生成两条财务指令
        String requestKey = "inbox-" + inboxId + "-" + cardIndex;
        Long id = financeInstructionService.create(new ChannelFinanceInstructionService.Request(
                type, opportunityId, contractId, null, amount, null, null, null,
                StrUtil.maxLength(card.title(), 490), null, requestKey));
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
    public record Card(String kind, String title, String content, BigDecimal amount, java.time.LocalDate dueDate) {
        String rawKind() {
            return kind == null ? "follow_up" : kind;
        }
    }
}
