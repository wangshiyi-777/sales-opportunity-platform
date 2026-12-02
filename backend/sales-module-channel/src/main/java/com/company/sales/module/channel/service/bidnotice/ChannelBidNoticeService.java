package com.company.sales.module.channel.service.bidnotice;

import com.company.sales.module.channel.util.ChannelJdbc;
import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.controller.admin.bidnotice.vo.BidNoticeCreateReqVO;
import com.company.sales.module.channel.controller.admin.bidnotice.vo.BidNoticeRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;

/**
 * 中标公告（第 47 条）。
 *
 * <p><b>限制说明</b>：服务器默认不允许访问外网，暂不实现自动检索；本服务仅提供手工登记与列表。
 * 定时任务 {@code ChannelBidNoticeJob} 默认停用，执行时只记录「未开启外网检索」。
 */
@Service
public class ChannelBidNoticeService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<BidNoticeRespVO> list() {
        businessGuard.requirePermission("channel:debt:query");
        return jdbcTemplate.query("SELECT n.*, op.name AS opportunity_name FROM channel_bid_notice n"
                        + " LEFT JOIN channel_opportunity op ON op.id=n.opportunity_id AND op.tenant_id=n.tenant_id"
                        + " WHERE n.tenant_id=? AND n.deleted=0 ORDER BY n.found_date DESC, n.id DESC",
                (rs, index) -> {
                    BidNoticeRespVO vo = new BidNoticeRespVO();
                    vo.setId(rs.getLong("id"));
                    vo.setOpportunityId(rs.getObject("opportunity_id") == null ? null : rs.getLong("opportunity_id"));
                    vo.setOpportunityName(rs.getString("opportunity_name"));
                    vo.setTitle(rs.getString("title"));
                    vo.setUrl(rs.getString("url"));
                    vo.setSource(rs.getString("source"));
                    Date found = rs.getDate("found_date");
                    vo.setFoundDate(found == null ? null : found.toLocalDate());
                    vo.setRemark(rs.getString("remark"));
                    vo.setCreator(rs.getString("creator"));
                    Timestamp created = rs.getTimestamp("create_time");
                    vo.setCreateTime(created == null ? null : created.toLocalDateTime());
                    return vo;
                }, ChannelTenantContext.tenantId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Long create(BidNoticeCreateReqVO request) {
        businessGuard.requirePermission("channel:opportunity:update");
        if (request.getOpportunityId() != null) {
            businessGuard.requireOpportunity(request.getOpportunityId(), true);
        }
        String actor = businessGuard.actor().toString();
        Long id = ChannelJdbc.insertReturningId(jdbcTemplate, "INSERT INTO channel_bid_notice(opportunity_id,title,url,source,found_date,remark,creator,updater,tenant_id)"
                        + " VALUES(?,?,?,?,?,?,?,?,?)",
                request.getOpportunityId(), StrUtil.maxLength(request.getTitle().trim(), 490),
                // 四期安全修复：公告链接会直接渲染成 href，必须挡住 javascript: / data: 等协议
                StrUtil.maxLength(com.company.sales.module.channel.util.ChannelUrls.requireSafe(
                        request.getUrl(), "公告链接"), 990),
                StrUtil.maxLength(StrUtil.trimToNull(request.getSource()), 90),
                Date.valueOf(request.getFoundDate() == null ? LocalDate.now() : request.getFoundDate()),
                StrUtil.trimToNull(request.getRemark()), actor, actor, ChannelTenantContext.tenantId());
        return id;
    }
}
