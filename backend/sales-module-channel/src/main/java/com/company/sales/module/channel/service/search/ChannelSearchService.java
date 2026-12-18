package com.company.sales.module.channel.service.search;

import cn.hutool.core.util.StrUtil;
import com.company.sales.module.channel.framework.tenant.ChannelTenantContext;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 全局搜索（Ctrl+K）：商机、客户/渠道、合同、交付项目一处搜。
 *
 * <p>只返回够定位的一行信息（名称 + 一句上下文），点进去落到对应列表页并按名称筛选。
 * 不做全文检索，就是四个 LIKE，单机单人用足够了。
 */
@Slf4j
@Service
public class ChannelSearchService {

    /** 每类最多返回几条（前端按类型分组展示） */
    private static final int PER_TYPE_LIMIT = 5;

    // 菜单是「/channel/<分组>/<页面>」的完整路径，落地路由要写全，否则前端匹配不到路由、内容区是空的。
    // 分组在 channel-business-upgrade-20261105.sql 里重组过（商机 / 合同与交付 / 关系 …）。
    /** 商机（新版里就是「项目」）直接打开那一单的项目详情 */
    private static final String ROUTE_PROJECT_DETAIL = "/channel/project/detail?id=";
    private static final String ROUTE_PARTY = "/channel/relation?tab=party";
    private static final String ROUTE_CONTRACT = "/channel/ledger-detail/contract-delivery/contract";
    private static final String ROUTE_PROJECT = "/channel/ledger-detail/contract-delivery/project";

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelBusinessGuard businessGuard;

    public List<Map<String, Object>> search(String keyword) {
        businessGuard.requirePermission("channel:opportunity:query");
        List<Map<String, Object>> result = new ArrayList<>();
        String trimmed = StrUtil.trimToNull(keyword);
        if (trimmed == null) {
            return result;
        }
        String like = "%" + escapeLike(trimmed) + "%";
        Long tenant = ChannelTenantContext.tenantId();

        // 商机：副标题给「客户 · 渠道」，和列表页第一列保持一致
        result.addAll(rows("opportunity", "商机", row -> ROUTE_PROJECT_DETAIL + row.get("id"),
                jdbcTemplate.queryForList("SELECT o.id, o.name, o.code, o.stage,"
                        + " cp.name AS customer_name, ch.name AS channel_name FROM channel_opportunity o"
                        + " LEFT JOIN channel_party cp ON cp.id = o.collection_party_id AND cp.tenant_id = o.tenant_id"
                        + " LEFT JOIN channel_party ch ON ch.id = o.primary_channel_party_id AND ch.tenant_id = o.tenant_id"
                        + " WHERE o.tenant_id=? AND o.deleted=0 AND (o.name LIKE ? OR o.code LIKE ?)"
                        // 原生 SQL 自帯可见性：搜商机只认真能打开的，点进去 403 的搜索结果等于没有
                        + " AND " + businessGuard.visibility("o", false)
                        + " ORDER BY o.id DESC LIMIT ?", tenant, like, like, PER_TYPE_LIMIT),
                row -> StrUtil.join(" · ", nonBlank(row.get("customer_name"), row.get("channel_name")))));

        // 客户 / 渠道
        result.addAll(rows("party", "客户与渠道", row -> ROUTE_PARTY,
                jdbcTemplate.queryForList("SELECT id, name, code, kind FROM channel_party"
                        + " WHERE tenant_id=? AND deleted=0 AND (name LIKE ? OR code LIKE ?)"
                        + " ORDER BY id DESC LIMIT ?", tenant, like, like, PER_TYPE_LIMIT),
                row -> "organization".equals(String.valueOf(row.get("kind"))) ? "组织" : "个人"));

        // 合同
        result.addAll(rows("contract", "合同", row -> projectRouteOr(row, ROUTE_CONTRACT),
                jdbcTemplate.queryForList("SELECT c.id, c.name, c.code, c.external_no, c.status, op.id AS opportunity_id"
                        + " FROM channel_contract c"
                        + " LEFT JOIN channel_opportunity op ON op.id=c.opportunity_id AND op.tenant_id=c.tenant_id AND op.deleted=0"
                        + " WHERE c.tenant_id=? AND c.deleted=0 AND (c.name LIKE ? OR c.code LIKE ? OR c.external_no LIKE ?)"
                        // 合同按所属商机可见性过滤，不能让人搜到别人单子上的合同
                        + " AND (op.id IS NULL OR " + businessGuard.visibility("op", false) + ")"
                        + " ORDER BY c.id DESC LIMIT ?", tenant, like, like, like, PER_TYPE_LIMIT),
                row -> StrUtil.isBlank(String.valueOf(row.get("external_no")))
                        ? null : "对方编号 " + row.get("external_no")));

        // 交付项目
        result.addAll(rows("project", "交付项目", row -> projectRouteOr(row, ROUTE_PROJECT),
                jdbcTemplate.queryForList("SELECT p.id, p.name, p.code, p.status, op.id AS opportunity_id FROM channel_project p"
                        + " LEFT JOIN channel_opportunity op ON op.id=p.opportunity_id AND op.tenant_id=p.tenant_id AND op.deleted=0"
                        + " WHERE p.tenant_id=? AND p.deleted=0 AND (p.name LIKE ? OR p.code LIKE ?)"
                        // 内部项目（没有商机）人人可搜；外部项目按所属商机可见性过滤
                        + " AND (op.id IS NULL OR " + businessGuard.visibility("op", false) + ")"
                        + " ORDER BY p.id DESC LIMIT ?", tenant, like, like, PER_TYPE_LIMIT),
                row -> null));

        return result;
    }

    /** 挂在商机上的合同 / 交付项目直接进那一单的项目详情；没有商机的（内部项目等）退回台账列表 */
    private static String projectRouteOr(Map<String, Object> row, String fallback) {
        Object opportunityId = row.get("opportunity_id");
        return opportunityId == null ? fallback : ROUTE_PROJECT_DETAIL + opportunityId;
    }

    private List<Map<String, Object>> rows(String type, String typeLabel,
                                           java.util.function.Function<Map<String, Object>, String> route,
                                           List<Map<String, Object>> found,
                                           java.util.function.Function<Map<String, Object>, String> subtitle) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> row : found) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("type", type);
            item.put("typeLabel", typeLabel);
            item.put("id", ((Number) row.get("id")).longValue());
            item.put("title", row.get("name"));
            item.put("subtitle", subtitle.apply(row));
            item.put("route", route.apply(row));
            list.add(item);
        }
        return list;
    }

    private static List<String> nonBlank(Object... values) {
        List<String> list = new ArrayList<>();
        for (Object value : values) {
            if (value != null && StrUtil.isNotBlank(String.valueOf(value))) {
                list.add(String.valueOf(value));
            }
        }
        return list;
    }

    /** LIKE 里的 % 和 _ 要转义，否则用户输入 % 会匹配全部 */
    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
