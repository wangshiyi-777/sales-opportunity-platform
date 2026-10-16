package com.company.sales.module.channel.service.state;

import com.company.sales.framework.common.util.json.JsonUtils;
import com.company.sales.module.channel.controller.admin.state.vo.StateAtRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 按日期回看：基于 {@code channel_event} 的 before/after 快照，重建某个日期各阶段商机数量与合同额。
 *
 * <p>商机阶段取每个商机「该日期之前最后一条 create / change_stage 事件」的 after_state.stage；
 * 合同额因事件快照不含金额，改为取当前合同表中签署日在该日期及以前的已签本方合同有效金额（回退口径）。
 */
@Service
public class ChannelStateAtService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public StateAtRespVO stateAt(LocalDate date) {
        businessGuard.requirePermission("channel:state-at:query");
        Long tenant = ChannelTenantContext.tenantId();
        LocalDate target = date == null ? LocalDate.now() : date;

        Map<String, Integer> stageCounts = new LinkedHashMap<>();
        int total = 0;
        int fallback = 0;
        String sql = "SELECT op.id, op.stage, op.create_time,"
                + " (SELECT e.after_state FROM channel_event e WHERE e.opportunity_id=op.id AND e.tenant_id=op.tenant_id"
                + "   AND e.deleted=0 AND e.target_type='opportunity' AND e.action IN ('create','change_stage')"
                + "   AND e.occurred_time<=? ORDER BY e.occurred_time DESC, e.id DESC LIMIT 1) AS stage_state"
                + " FROM channel_opportunity op WHERE op.tenant_id=? AND op.deleted=0";
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql, java.sql.Timestamp.valueOf(target.atTime(23, 59, 59)), tenant)) {
            String stage = parseStage(row.get("stage_state"));
            if (stage == null) {
                // 无事件快照时回退到当前数据：创建时间早于回看日期的按当前阶段计，晚于的不计
                LocalDateTime created = toLocalDateTime(row.get("create_time"));
                if (created == null || created.isAfter(target.atTime(23, 59, 59))) {
                    continue;
                }
                stage = (String) row.get("stage");
                fallback++;
            }
            stageCounts.merge(stage, 1, Integer::sum);
            total++;
        }

        BigDecimal contract = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(c.amount + COALESCE((SELECT SUM(adj.amount_delta)"
                + " FROM channel_contract_adjustment adj WHERE adj.contract_id=c.id AND adj.tenant_id=c.tenant_id"
                + " AND adj.deleted=0 AND adj.status='confirmed'),0)),0) FROM channel_contract c"
                + " WHERE c.tenant_id=? AND c.deleted=0 AND c.kind='own' AND c.status IN ('signed','terminated')"
                + " AND c.signed_date IS NOT NULL AND c.signed_date<=?", BigDecimal.class, tenant, Date.valueOf(target));

        StateAtRespVO vo = new StateAtRespVO();
        vo.setDate(target.toString());
        vo.setStageCounts(stageCounts);
        vo.setTotalCount(total);
        vo.setContractAmount(contract == null ? BigDecimal.ZERO : contract);
        vo.setNote("商机阶段按事件快照重建（" + fallback + " 个商机因无事件快照回退为当前阶段）；"
                + "合同额取当前合同表中签署日不晚于该日期的已签本方合同，未包含该日期之后发生的终止/调整。");
        return vo;
    }

    private static String parseStage(Object state) {
        if (state == null) {
            return null;
        }
        String json = state instanceof byte[] bytes ? new String(bytes, java.nio.charset.StandardCharsets.UTF_8) : state.toString();
        try {
            Map<?, ?> map = JsonUtils.parseObject(json, Map.class);
            Object stage = map == null ? null : map.get("stage");
            return stage == null ? null : stage.toString();
        } catch (Exception error) {
            return null;
        }
    }

    private static LocalDateTime toLocalDateTime(Object value) {
        if (value instanceof LocalDateTime local) {
            return local;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        return null;
    }
}
