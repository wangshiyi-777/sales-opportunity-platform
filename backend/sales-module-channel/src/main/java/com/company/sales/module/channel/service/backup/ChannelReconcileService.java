package com.company.sales.module.channel.service.backup;

import cn.hutool.json.JSONUtil;
import com.company.sales.module.channel.controller.admin.debt.vo.DebtSummaryRespVO;
import com.company.sales.module.channel.service.debt.ChannelDebtService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Excel 迁移对账：拿「最后一次导入时 Excel 侧的合计」和「系统当前合计」比一比。
 *
 * <p>方案里「系统是主账本、Excel 是备份」，所以迁移完成的标准是：
 * 合同额、已收、电信还欠三项，按渠道逐条对上（差额为 0）。
 * Excel 侧的合计在导入时就记在 {@code channel_import_batch.excel_totals} 里，
 * 之后业务怎么变都不影响它，这样才比得出「导入有没有漏」。
 */
@Slf4j
@Service
public class ChannelReconcileService {

    private static final String[] METRICS = {"contract", "received", "owed"};

    /**
     * 对账容差：Excel 的金额列是「万元」且只留 2 位小数，逐行四舍五入累计会有几块到几百块的差
     * （例如 1.29 万 vs 12,916.10 元）。这个量级不当作「没对上」，否则永远对不平。
     */
    private static final BigDecimal TOLERANCE = new BigDecimal("1000");

    @Resource
    private JdbcTemplate jdbcTemplate;
    @Resource
    private ChannelDebtService debtService;

    /** 对比结果：batch 导入批次、excel 系统两侧合计、rows 按渠道逐条对比、balanced 是否对平 */
    public Map<String, Object> compare() {
        Map<String, Object> result = new LinkedHashMap<>();

        // ---- Excel 侧：最近一次成功导入时记下的合计 ----
        Map<String, Object> batch = latestBatch();
        result.put("batch", batch);
        Map<String, Object> excel = batch == null ? null : asMap(batch.get("excelTotals"));
        result.put("excel", excel);

        // ---- 系统侧：当前合计 ----
        Map<String, Object> system = systemTotals();
        result.put("system", system);

        // ---- 按渠道逐条对比 ----
        List<Map<String, Object>> rows = merge(excel, system);
        result.put("rows", rows);
        result.put("balanced", excel != null && !rows.isEmpty()
                && rows.stream().allMatch(row -> Boolean.TRUE.equals(row.get("balanced"))));
        return result;
    }

    /** 最近一次已应用的导入批次（含 Excel 侧合计） */
    private Map<String, Object> latestBatch() {
        // F-22：多租户下不能跨租户取「最近一次批次」，必须限定本租户，否则会把别人的对账批次当成本租户的。
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, file_name, applied_time, excel_totals FROM channel_import_batch"
                        + " WHERE tenant_id=? AND deleted = b'0' AND status = 'applied'"
                        + " ORDER BY applied_time DESC LIMIT 1", tenant());
        if (rows.isEmpty()) {
            return null;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> batch = new LinkedHashMap<>();
        batch.put("id", row.get("id"));
        batch.put("fileName", row.get("file_name"));
        batch.put("appliedTime", row.get("applied_time"));
        batch.put("excelTotals", asMap(row.get("excel_totals")));
        return batch;
    }

    /** 系统当前合计（合同额 / 已收 / 还欠），按渠道分 */
    private Map<String, Object> systemTotals() {
        Map<String, Object> system = new LinkedHashMap<>();
        List<Map<String, Object>> channels = new ArrayList<>();
        try {
            DebtSummaryRespVO total = debtService.summaryAsSystem();
            system.put("contract", total.getContractAmount());
            system.put("received", total.getReceivedAmount());
            system.put("owed", total.getOutstandingAmount());
            for (DebtSummaryRespVO channel : debtService.byChannelAsSystem()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("channel", channel.getChannelName());
                item.put("contract", channel.getContractAmount());
                item.put("received", channel.getReceivedAmount());
                item.put("owed", channel.getOutstandingAmount());
                channels.add(item);
            }
        } catch (RuntimeException error) {
            log.warn("[systemTotals][取系统合计失败：{}]", error.getMessage());
            system.put("error", error.getMessage());
        }
        system.put("byChannel", channels);
        return system;
    }

    /** 两侧按渠道名合并；只有一边有的也列出来，方便看出「漏了哪个渠道」 */
    private List<Map<String, Object>> merge(Map<String, Object> excel, Map<String, Object> system) {
        Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
        for (Map<String, Object> item : channels(excel)) {
            Map<String, Object> row = row(merged, name(item));
            row.put("excel", metrics(item));
        }
        for (Map<String, Object> item : channels(system)) {
            Map<String, Object> row = row(merged, name(item));
            row.put("system", metrics(item));
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        merged.forEach((channel, row) -> {
            // 只有一边有时也要能比（另一边按 0 算，差额会把「漏掉的渠道」露出来）
            Map<String, Object> excelSide = orEmpty(asMap(row.get("excel")));
            Map<String, Object> systemSide = orEmpty(asMap(row.get("system")));
            Map<String, Object> diff = new LinkedHashMap<>();
            boolean balanced = true;
            for (String metric : METRICS) {
                BigDecimal left = decimal(excelSide.get(metric));
                BigDecimal right = decimal(systemSide.get(metric));
                BigDecimal delta = left.subtract(right);
                diff.put(metric, delta);
                if (delta.abs().compareTo(TOLERANCE) > 0) {
                    balanced = false;
                }
            }
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("channel", channel);
            out.put("excel", row.get("excel"));
            out.put("system", row.get("system"));
            out.put("diff", diff);
            out.put("balanced", balanced);
            rows.add(out);
        });
        return rows;
    }

    private Map<String, Object> row(Map<String, Map<String, Object>> merged, String channel) {
        return merged.computeIfAbsent(channel, key -> new LinkedHashMap<>());
    }

    private static String name(Map<String, Object> item) {
        Object channel = item == null ? null : item.get("channel");
        return channel == null || String.valueOf(channel).isBlank() ? "未指定渠道" : String.valueOf(channel);
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> channels(Map<String, Object> totals) {
        Object value = totals == null ? null : totals.get("byChannel");
        return value instanceof List ? (List<Map<String, Object>>) value : List.of();
    }

    private static Map<String, Object> metrics(Map<String, Object> item) {
        Map<String, Object> metrics = new LinkedHashMap<>();
        for (String metric : METRICS) {
            metrics.put(metric, item == null ? null : item.get(metric));
        }
        return metrics;
    }

    private static Map<String, Object> orEmpty(Map<String, Object> value) {
        return value == null ? Map.of() : value;
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException error) {
            return BigDecimal.ZERO;
        }
    }

    /** JSON 列取出来可能是 String，也可能是已经解析好的 Map */
    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map) {
            return (Map<String, Object>) value;
        }
        String text = String.valueOf(value);
        if (text.isBlank() || "null".equals(text)) {
            return null;
        }
        try {
            return JSONUtil.toBean(text, Map.class);
        } catch (RuntimeException error) {
            return null;
        }
    }

    /** 当前租户（与其它原生 SQL 一致）；F-22 用于限定 channel_import_batch 查询范围 */
    private static Long tenant() {
        return com.company.sales.module.channel.framework.tenant.ChannelTenantContext.tenantId();
    }
}
