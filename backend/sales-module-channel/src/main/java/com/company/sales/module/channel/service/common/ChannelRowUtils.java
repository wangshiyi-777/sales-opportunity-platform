package com.company.sales.module.channel.service.common;

import cn.hutool.core.util.StrUtil;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * JdbcTemplate 查询结果转前端友好结构：列名转驼峰，时间转毫秒时间戳，日期转 yyyy-MM-dd。
 */
public final class ChannelRowUtils {

    private ChannelRowUtils() {
    }

    public static List<Map<String, Object>> rows(List<Map<String, Object>> rows) {
        return rows.stream().map(ChannelRowUtils::row).toList();
    }

    public static Map<String, Object> row(Map<String, Object> source) {
        Map<String, Object> target = new LinkedHashMap<>();
        source.forEach((key, value) -> {
            Object converted = value;
            if (value instanceof java.sql.Timestamp timestamp) {
                converted = timestamp.getTime();
            } else if (value instanceof LocalDateTime time) {
                converted = java.sql.Timestamp.valueOf(time).getTime();
            } else if (value instanceof java.sql.Date date) {
                converted = date.toLocalDate().toString();
            } else if (value instanceof LocalDate date) {
                converted = date.toString();
            }
            target.put(StrUtil.toCamelCase(key.toLowerCase()), converted);
        });
        return target;
    }
}
