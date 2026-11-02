package com.company.sales.module.channel.service.reviewnote;

import com.company.sales.module.channel.controller.admin.reviewnote.vo.ReviewNoteRespVO;
import com.company.sales.module.channel.controller.admin.reviewnote.vo.ReviewNoteSaveReqVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.List;
import java.util.Map;

/**
 * 复盘笔记（「你的复盘」里的 做得好的 / 问题 / 下个月要做的）。
 *
 * <p>以前存在浏览器 localStorage 里，换台电脑就没了；现在按「人 + 周期」存服务端。
 */
@Service
public class ChannelReviewNoteService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    /** 读某个人某个周期的复盘笔记，没有返回 null */
    public ReviewNoteRespVO get(String periodType, String periodKey) {
        businessGuard.requirePermission("channel:debt:query");
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM channel_review_note WHERE tenant_id=? AND owner_user_id=? AND period_type=? AND period_key=?"
                        + " AND deleted=0 LIMIT 1",
                ChannelTenantContext.tenantId(), businessGuard.actor(), periodType, periodKey);
        return rows.isEmpty() ? null : toVO(rows.get(0));
    }

    /** 保存（不存在则新建）：同一人同一周期只有一条 */
    @Transactional(rollbackFor = Exception.class)
    public void save(ReviewNoteSaveReqVO request) {
        businessGuard.requirePermission("channel:debt:query");
        Long tenant = ChannelTenantContext.tenantId();
        Long owner = businessGuard.actor();
        String actor = owner.toString();
        int updated = jdbcTemplate.update(
                "UPDATE channel_review_note SET good=?,bad=?,`next`=?,updater=?"
                        + " WHERE tenant_id=? AND owner_user_id=? AND period_type=? AND period_key=? AND deleted=0",
                request.getGood(), request.getBad(), request.getNext(), actor,
                tenant, owner, request.getPeriodType(), request.getPeriodKey());
        if (updated == 0) {
            jdbcTemplate.update(
                    "INSERT INTO channel_review_note(period_type,period_key,good,bad,`next`,owner_user_id,creator,updater,tenant_id)"
                            + " VALUES(?,?,?,?,?,?,?,?,?)",
                    request.getPeriodType(), request.getPeriodKey(), request.getGood(), request.getBad(),
                    request.getNext(), owner, actor, actor, tenant);
        }
    }

    private static ReviewNoteRespVO toVO(Map<String, Object> row) {
        ReviewNoteRespVO vo = new ReviewNoteRespVO();
        vo.setId(((Number) row.get("id")).longValue());
        vo.setPeriodType((String) row.get("period_type"));
        vo.setPeriodKey((String) row.get("period_key"));
        vo.setGood((String) row.get("good"));
        vo.setBad((String) row.get("bad"));
        vo.setNext((String) row.get("next"));
        Object updateTime = row.get("update_time");
        if (updateTime instanceof java.time.LocalDateTime ldt) {
            vo.setUpdateTime(ldt);
        } else if (updateTime instanceof Timestamp ts) {
            vo.setUpdateTime(ts.toLocalDateTime());
        }
        return vo;
    }

}
