package com.company.sales.module.channel.util;

import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;

/**
 * 四期（B-15）：插入并取回自增主键。
 *
 * <p>原来不少地方是「INSERT 之后用 {@code WHERE creator=? ORDER BY id DESC LIMIT 1} 找回」，
 * 同一个人连续提交 / 并发提交时会拿错行（甚至拿到别人刚插的那条）。
 * 这里用 {@link GeneratedKeyHolder} 在同一连接上取回主键，结果一定对应这次插入。
 */
public final class ChannelJdbc {

    private ChannelJdbc() {
    }

    /**
     * 执行 INSERT 并返回自增主键。
     *
     * @param jdbcTemplate 数据源
     * @param sql          INSERT 语句（必须是自己拼好的完整 SQL，参数用 {@code ?}）
     * @param args         参数（顺序对应 {@code ?}）
     * @return 自增主键
     */
    public static Long insertReturningId(JdbcTemplate jdbcTemplate, String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int index = 0; index < args.length; index++) {
                ps.setObject(index + 1, args[index]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("插入后没有拿到主键：" + sql);
        }
        return key.longValue();
    }
}
