package com.company.sales.module.channel.service.inbox;

import cn.hutool.core.util.StrUtil;
import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.controller.admin.debtpromise.vo.DebtPromiseSaveReqVO;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunitySaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtPromiseService;
import com.company.sales.module.channel.service.opportunity.OpportunityService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.INVALID_CONFIGURATION;

/**
 * 收件箱「确认入库」的两类扩展卡片：新线索直接建商机、口头还款承诺登记。
 *
 * <p>这两类都不套「先选商机」的默认门禁：新线索卡片自己造商机，还款承诺挂到商机的主渠道上。
 * 权限各自走正式业务服务的内部判定（新建商机 {@code channel:opportunity:create}、
 * 还款承诺 {@code channel:debt:create} + {@code channel:finance:secret}），不在这里另设口径。
 */
@Component
public class ChannelInboxAdoptExtraHandler {

    @Resource
    private OpportunityService opportunityService;
    @Resource
    private ChannelDebtPromiseService debtPromiseService;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private JdbcTemplate jdbcTemplate;

    static boolean isNewOpportunity(ChannelInboxAdoptService.Card card) {
        return card != null && "new_opportunity".equals(card.rawKind());
    }

    static boolean isDebtPromise(ChannelInboxAdoptService.Card card) {
        return card != null && "debt_promise".equals(card.rawKind());
    }

    /**
     * 从收件直接建一条新商机（阶段 new），返回新商机编号。
     *
     * <p>创建人即负责人：{@code createOpportunity} 内部会校验「新建商机」权限与负责人归属，
     * 外层不再套「负责人或责任人」门禁（此刻商机还不存在，无从判断关系）。
     */
    Long createOpportunity(ChannelInboxAdoptService.Card card, Long inboxId) {
        OpportunitySaveReqVO request = new OpportunitySaveReqVO();
        request.setCode("INBOX-" + inboxId);
        request.setName(StrUtil.maxLength(StrUtil.blankToDefault(card.title(), "新线索"), 200));
        request.setOwnerUserId(businessGuard.actor());
        request.setSource("inbox");
        request.setCurrency("CNY");
        request.setRemark(StrUtil.maxLength(card.content(), 2000));
        return opportunityService.createOpportunity(request);
    }

    /** 登记一条口头还款承诺（到期日取卡片 dueDate），返回承诺编号。 */
    Long createDebtPromise(Long opportunityId, Long inboxId, int cardIndex,
                           ChannelInboxAdoptService.Card card, List<Map<String, Object>> adopted) {
        if (card.dueDate() == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "还款承诺请填约定还款日");
        }
        Long channelPartyId = primaryChannelPartyId(opportunityId);
        if (channelPartyId == null) {
            throw new ServiceException(INVALID_CONFIGURATION.getCode(), "这个商机没有主渠道，登记不了还款承诺");
        }
        DebtPromiseSaveReqVO request = new DebtPromiseSaveReqVO();
        request.setChannelPartyId(channelPartyId);
        request.setAmount(card.amount());
        request.setPromisedDate(card.dueDate());
        request.setMadeDate(LocalDate.now());
        request.setSource(StrUtil.maxLength("收件箱：" + StrUtil.blankToDefault(card.title(), "口头承诺"), 990));
        // 幂等键按「收件 + 卡片序号」固定，重复点入库不会登记出两条承诺
        request.setRequestKey("inbox-" + inboxId + "-" + cardIndex);
        Long id = debtPromiseService.create(request);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("kind", "debt_promise");
        result.put("id", id);
        adopted.add(result);
        return id;
    }

    private Long primaryChannelPartyId(Long opportunityId) {
        List<Long> ids = jdbcTemplate.queryForList("SELECT primary_channel_party_id FROM channel_opportunity"
                + " WHERE id=? AND tenant_id=? AND deleted=0", Long.class, opportunityId, ChannelTenantContext.tenantId());
        return ids.isEmpty() ? null : ids.get(0);
    }
}
