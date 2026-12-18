package com.company.sales.module.channel.service.dev;

import com.company.sales.module.channel.dal.dataobject.dev.DevRunLogDO;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * R9-09：{@link ChannelDevRunLogService} 的 {@code fillNames} 列表补全逻辑（仓库名 / 操作人名 / 子记录数）。
 *
 * 关键契约：
 *   - 操作人为 0/NULL 表示系统任务，昵称固定显示「系统」，不查用户名；
 *   - 子记录数在一次 GROUP BY 里取（R3-09），不逐行 COUNT；
 *   - 仓库 / 操作人名字来自 JdbcTemplate 查询并按 id 回填。
 * fillNames 为私有方法，这里用反射直测其产出，避开 page() 的权限与分页噪声。
 *
 * 注意 JdbcTemplate 有两个查询重载：仓库名/子记录数走 queryForList(sql, args)（带租户），
 * 用户名走 queryForList(sql)（不带租户），两者都要打桩。
 */
class ChannelDevRunLogServiceFillNamesTest {

    private void invokeFillNames(ChannelDevRunLogService service, List<DevRunLogDO> rows)
            throws NoSuchMethodException, InvocationTargetException, IllegalAccessException {
        Method m = ChannelDevRunLogService.class.getDeclaredMethod("fillNames", List.class);
        m.setAccessible(true);
        m.invoke(service, rows);
    }

    private ChannelDevRunLogService withJdbc(JdbcTemplate jdbc) throws Exception {
        ChannelDevRunLogService service = new ChannelDevRunLogService();
        java.lang.reflect.Field f = ChannelDevRunLogService.class.getDeclaredField("jdbcTemplate");
        f.setAccessible(true);
        f.set(service, jdbc);
        return service;
    }

    /** 按 SQL 内容分派返回，覆盖带租户与不带租户两个重载 */
    private Object dispatch(InvocationOnMock inv) {
        String sql = inv.getArgument(0);
        if (sql.contains("FROM channel_dev_repository")) {
            return new ArrayList<>(List.of(Map.of("id", 100L, "name", "前端仓库")));
        }
        if (sql.contains("FROM system_users")) {
            return new ArrayList<>(List.of(Map.of("id", 42L, "nickname", "张三")));
        }
        if (sql.contains("GROUP BY parent_id")) {
            return new ArrayList<>(List.of(Map.of("parent_id", 1L, "c", 3L)));
        }
        return new ArrayList<>();
    }

    @Test
    void 补仓库名_操作人名_子记录数_系统任务显示系统() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        // 带租户重载：仓库名 / 子记录数
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(this::dispatch);
        // 不带租户重载：操作人昵称
        when(jdbc.queryForList(anyString())).thenAnswer(this::dispatch);

        ChannelDevRunLogService service = withJdbc(jdbc);

        DevRunLogDO op = DevRunLogDO.builder().id(1L).repositoryId(100L).operator(42L).build();
        DevRunLogDO sys = DevRunLogDO.builder().id(2L).repositoryId(100L).operator(0L).build();
        List<DevRunLogDO> rows = new ArrayList<>(List.of(op, sys));

        invokeFillNames(service, rows);

        assertEquals("前端仓库", op.getRepositoryName());
        assertEquals("张三", op.getOperatorName());
        assertEquals(3L, op.getChildCount());

        assertEquals("前端仓库", sys.getRepositoryName());
        assertEquals("系统", sys.getOperatorName(), "operator=0 表示系统任务，昵称应为「系统」");
        assertEquals(0L, sys.getChildCount(), "无子记录时默认 0");
    }

    @Test
    void 空列表直接返回不抛异常() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ChannelDevRunLogService service = withJdbc(jdbc);
        invokeFillNames(service, new ArrayList<>());
        verify(jdbc, never()).queryForList(anyString(), any(Object[].class));
        verify(jdbc, never()).queryForList(anyString());
    }

    @Test
    void 无仓库无操作人时全部回退为系统() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenAnswer(inv -> new ArrayList<>());
        when(jdbc.queryForList(anyString())).thenAnswer(inv -> new ArrayList<>());
        ChannelDevRunLogService service = withJdbc(jdbc);

        DevRunLogDO row = DevRunLogDO.builder().id(9L).operator(7L).build();
        List<DevRunLogDO> rows = new ArrayList<>(List.of(row));
        invokeFillNames(service, rows);

        assertNull(row.getRepositoryName(), "无仓库编号则仓库名为空");
        assertEquals("用户 7", row.getOperatorName(), "查不到昵称时回退「用户 {id}」");
    }
}
