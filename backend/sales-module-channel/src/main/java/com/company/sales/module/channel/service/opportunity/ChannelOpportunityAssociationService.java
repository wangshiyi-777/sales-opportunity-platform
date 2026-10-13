package com.company.sales.module.channel.service.opportunity;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.controller.admin.opportunity.vo.OpportunityShareReqVO;
import com.company.sales.module.channel.controller.admin.opportunityparty.vo.OpportunityPartySaveReqVO;
import com.company.sales.module.channel.dal.dataobject.opportunity.OpportunityDO;
import com.company.sales.module.channel.dal.mysql.opportunity.OpportunityMapper;
import com.company.sales.module.channel.dal.mysql.partycontact.PartyContactMapper;
import com.company.sales.module.channel.service.ChannelBasicDataGuard;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.company.sales.framework.common.exception.util.ServiceExceptionUtil.exception;
import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;

@Service
public class ChannelOpportunityAssociationService {
    @Resource private OpportunityMapper opportunityMapper;
    @Resource private PartyContactMapper contactMapper;
    @Resource private ChannelBusinessGuard businessGuard;
    @Resource private ChannelBasicDataGuard basicDataGuard;
    @Resource private JdbcTemplate jdbcTemplate;

    @Transactional(rollbackFor = Exception.class)
    public void share(OpportunityShareReqVO request) {
        businessGuard.requirePermission("channel:opportunity:share");
        OpportunityDO opportunity = lock(request.getOpportunityId(), request.getLockVersion());
        businessGuard.assignment(opportunity.getOwnerUserId(), opportunity.getOwnerDeptId());
        basicDataGuard.validateOwner(request.getUserId());
        if (!Set.of("read", "write", "none").contains(request.getAccessLevel())) {
            throw exception(INVALID_CONFIGURATION);
        }
        if ("none".equals(request.getAccessLevel())) {
            jdbcTemplate.update("UPDATE channel_opportunity_member SET deleted=1,updater=? WHERE opportunity_id=? AND user_id=? AND tenant_id=?",
                    actor(), opportunity.getId(), request.getUserId(), tenant());
        } else {
            jdbcTemplate.update("INSERT INTO channel_opportunity_member(opportunity_id,user_id,access_level,granted_by,granted_time,tenant_id,creator,updater)"
                    + " VALUES(?,?,?,?,NOW(),?,?,?) ON DUPLICATE KEY UPDATE access_level=?,granted_by=?,granted_time=NOW(),deleted=0,updater=?",
                    opportunity.getId(), request.getUserId(), request.getAccessLevel(), businessGuard.actor(), tenant(), actor(), actor(),
                    request.getAccessLevel(), businessGuard.actor(), actor());
        }
        advance(opportunity);
        businessGuard.record(opportunity.getId(), "opportunity", opportunity.getId(), "share", null,
                Map.of("userId", request.getUserId(), "accessLevel", request.getAccessLevel()), "设置或撤销协作授权");
    }

    @Transactional(rollbackFor = Exception.class)
    public void linkParty(OpportunityPartySaveReqVO request) {
        businessGuard.requirePermission("channel:opportunity:relate");
        OpportunityDO opportunity = lock(request.getOpportunityId(), request.getLockVersion());
        if (!Set.of("introducer", "channel", "end_customer", "purchaser", "contract_party", "payer").contains(request.getRole())) {
            throw exception(INVALID_CONFIGURATION);
        }
        basicDataGuard.lockParty(request.getPartyId());
        if (request.getContactId() != null) {
            var contact = contactMapper.selectById(request.getContactId());
            if (contact == null || !Objects.equals(contact.getPartyId(), request.getPartyId())) {
                throw exception(INVALID_REFERENCE);
            }
        }
        jdbcTemplate.update("INSERT INTO channel_opportunity_party(opportunity_id,party_id,role,contact_id,remark,tenant_id,creator,updater)"
                + " VALUES(?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE contact_id=?,remark=?,deleted=0,updater=?",
                opportunity.getId(), request.getPartyId(), request.getRole(), request.getContactId(), request.getRemark(), tenant(), actor(), actor(),
                request.getContactId(), request.getRemark(), actor());
        advance(opportunity);
        businessGuard.record(opportunity.getId(), "opportunity", opportunity.getId(), "link_party", null,
                Map.of("partyId", request.getPartyId(), "role", request.getRole()), "维护商机参与方角色");
    }

    private OpportunityDO lock(Long opportunityId, Integer version) {
        businessGuard.lockOpportunity(opportunityId);
        OpportunityDO opportunity = opportunityMapper.selectForUpdate(opportunityId);
        businessGuard.version(version, opportunity.getLockVersion());
        return opportunity;
    }

    private void advance(OpportunityDO opportunity) {
        OpportunityDO update = new OpportunityDO();
        update.setLockVersion(opportunity.getLockVersion() + 1);
        if (opportunityMapper.update(update, new LambdaUpdateWrapper<OpportunityDO>().eq(OpportunityDO::getId, opportunity.getId())
                .eq(OpportunityDO::getLockVersion, opportunity.getLockVersion())) != 1) {
            throw exception(VERSION_CONFLICT);
        }
    }

    private String actor() { return businessGuard.actor().toString(); }
    private Long tenant() { return ChannelTenantContext.tenantId(); }
}
