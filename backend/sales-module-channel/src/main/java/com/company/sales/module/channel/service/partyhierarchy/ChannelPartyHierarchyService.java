package com.company.sales.module.channel.service.partyhierarchy;

import com.company.sales.module.channel.controller.admin.partyhierarchy.vo.PartyHierarchyDebtRespVO;
import com.company.sales.module.channel.controller.admin.partyhierarchy.vo.PartyHierarchyNodeRespVO;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtProjectRespVO;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 渠道上级汇总（第 32 条）：channel_party 增加 parent_id 后，渠道可按上级分组，
 * 欠款（项目差额 − 还款）在上级维度汇总，上级自身的欠款一并计入。
 */
@Service
public class ChannelPartyHierarchyService {

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;
    @Resource
    private ChannelDebtService debtService;

    /** 渠道层级树：按 parent_id 组装，返回顶层渠道（含下级） */
    public List<PartyHierarchyNodeRespVO> tree() {
        businessGuard.requirePermission("channel:party-hierarchy:query");
        Long tenant = ChannelTenantContext.tenantId();
        Map<Long, PartyHierarchyNodeRespVO> nodes = new LinkedHashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, name, parent_id, status FROM channel_party WHERE tenant_id=? AND deleted=0 ORDER BY id", tenant)) {
            PartyHierarchyNodeRespVO node = new PartyHierarchyNodeRespVO();
            node.setId(((Number) row.get("id")).longValue());
            node.setName((String) row.get("name"));
            node.setParentId(row.get("parent_id") == null ? null : ((Number) row.get("parent_id")).longValue());
            node.setStatus(row.get("status") == null ? null : ((Number) row.get("status")).intValue());
            nodes.put(node.getId(), node);
        }
        List<PartyHierarchyNodeRespVO> roots = new ArrayList<>();
        for (PartyHierarchyNodeRespVO node : nodes.values()) {
            Long parent = node.getParentId();
            if (parent != null && !parent.equals(node.getId()) && nodes.containsKey(parent)) {
                nodes.get(parent).getChildren().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    /** 欠款按上级汇总：下级欠款汇总到上级，上级自身欠款同时计入 */
    public List<PartyHierarchyDebtRespVO> debt() {
        businessGuard.requirePermission("channel:party-hierarchy:query");
        // R6-14：欠款按上级汇总读取的是 projectsAsSystem() 全量私账口径，与欠款页一致要 finance:secret
        businessGuard.requirePermission("channel:finance:secret");
        Long tenant = ChannelTenantContext.tenantId();

        Map<Long, String> names = new LinkedHashMap<>();
        Map<Long, Long> parents = new HashMap<>();
        for (Map<String, Object> row : jdbcTemplate.queryForList(
                "SELECT id, name, parent_id FROM channel_party WHERE tenant_id=? AND deleted=0", tenant)) {
            Long id = ((Number) row.get("id")).longValue();
            names.put(id, (String) row.get("name"));
            parents.put(id, row.get("parent_id") == null ? null : ((Number) row.get("parent_id")).longValue());
        }

        // 每个渠道键：[累计欠款, 已还款, 项目数]；键 0 表示未指定渠道
        Map<Long, BigDecimal[]> owed = new HashMap<>();
        for (DebtProjectRespVO project : debtService.projectsAsSystem()) {
            Long key = project.getChannelPartyId() == null ? 0L : project.getChannelPartyId();
            BigDecimal[] pair = owed.computeIfAbsent(key, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            pair[0] = pair[0].add(positiveGap(project));
            pair[2] = pair[2].add(BigDecimal.ONE);
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList("SELECT channel_party_id, COALESCE(SUM(amount),0) AS amount"
                + " FROM channel_debt_repayment WHERE tenant_id=? AND deleted=0 GROUP BY channel_party_id", tenant)) {
            Long key = row.get("channel_party_id") == null ? 0L : ((Number) row.get("channel_party_id")).longValue();
            BigDecimal[] pair = owed.computeIfAbsent(key, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            pair[1] = pair[1].add(decimal(row.get("amount")));
        }

        // 分组：有上级的归到上级，没有上级的单独成组
        Map<Long, List<Long>> groups = new LinkedHashMap<>();
        Set<Long> keys = new LinkedHashSet<>(owed.keySet());
        keys.addAll(names.keySet());
        for (Long key : keys) {
            Long parent = key == 0L ? null : parents.get(key);
            Long group = (parent != null && !parent.equals(key) && names.containsKey(parent)) ? parent : key;
            groups.computeIfAbsent(group, k -> new ArrayList<>()).add(key);
        }

        List<PartyHierarchyDebtRespVO> result = new ArrayList<>();
        for (Map.Entry<Long, List<Long>> entry : groups.entrySet()) {
            Long groupId = entry.getKey();
            PartyHierarchyDebtRespVO vo = new PartyHierarchyDebtRespVO();
            vo.setChannelPartyId(groupId == 0L ? null : groupId);
            vo.setChannelName(groupId == 0L ? "未指定渠道" : names.getOrDefault(groupId, "渠道 " + groupId));
            BigDecimal ownOwed = BigDecimal.ZERO;
            BigDecimal ownRepaid = BigDecimal.ZERO;
            BigDecimal childOwed = BigDecimal.ZERO;
            BigDecimal childRepaid = BigDecimal.ZERO;
            int ownCount = 0;
            int childCount = 0;
            for (Long key : entry.getValue()) {
                BigDecimal[] pair = owed.getOrDefault(key, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
                if (key.equals(groupId)) {
                    ownOwed = ownOwed.add(pair[0]);
                    ownRepaid = ownRepaid.add(pair[1]);
                    ownCount += pair[2].intValue();
                } else {
                    childOwed = childOwed.add(pair[0]);
                    childRepaid = childRepaid.add(pair[1]);
                    childCount += pair[2].intValue();
                    PartyHierarchyDebtRespVO.ChildDebt child = new PartyHierarchyDebtRespVO.ChildDebt();
                    child.setChannelPartyId(key == 0L ? null : key);
                    child.setChannelName(key == 0L ? "未指定渠道" : names.getOrDefault(key, "渠道 " + key));
                    child.setOwedAmount(pair[0]);
                    child.setRepaidAmount(pair[1]);
                    child.setOutstandingAmount(pair[0].subtract(pair[1]));
                    child.setProjectCount(pair[2].intValue());
                    vo.getChildren().add(child);
                }
            }
            vo.setOwnOwed(ownOwed);
            vo.setOwnRepaid(ownRepaid);
            vo.setOwnOutstanding(ownOwed.subtract(ownRepaid));
            vo.setChildrenOwed(childOwed);
            vo.setChildrenRepaid(childRepaid);
            vo.setChildrenOutstanding(childOwed.subtract(childRepaid));
            vo.setTotalOwed(ownOwed.add(childOwed));
            vo.setTotalRepaid(ownRepaid.add(childRepaid));
            vo.setTotalOutstanding(ownOwed.add(childOwed).subtract(ownRepaid).subtract(childRepaid));
            vo.setOwnProjectCount(ownCount);
            vo.setChildrenProjectCount(childCount);
            result.add(vo);
        }
        result.sort((a, b) -> b.getTotalOutstanding().compareTo(a.getTotalOutstanding()));
        return result;
    }

    private static BigDecimal positiveGap(DebtProjectRespVO project) {
        BigDecimal gap = BigDecimal.ZERO;
        if (project.getCostGap() != null && project.getCostGap().signum() > 0) {
            gap = gap.add(project.getCostGap());
        }
        if (project.getCollectionGap() != null && project.getCollectionGap().signum() > 0) {
            gap = gap.add(project.getCollectionGap());
        }
        return gap;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }
}
