package com.company.sales.module.channel.service.dev;

import com.company.sales.module.channel.dal.dataobject.dev.DevRepositoryDO;
import com.company.sales.module.channel.dal.mysql.dev.DevRepositoryMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * R9-09：{@link ChannelDevRepositoryService#upsert} 的同步去重与软删复活语义。
 *
 * 这是同步目录最容易出事故的一处：
 *   - 同一 codeup 仓库重复出现时不能插第二条（撞唯一索引 uk_dev_repository 会让整批同步失败）；
 *   - 之前被软删（deleted=b'1'）的仓库要「复活」而不是新插，否则必撞唯一索引；
 *   - 已存在的活仓库走更新，不走重复插入。
 * upsert 为私有方法，这里用反射直测三条主路径。
 */
class ChannelDevRepositoryServiceUpsertTest {

    private static DevRepositoryMapper mapper;
    private static JdbcTemplate jdbc;
    private static ChannelDevBrowseService browse;

    private ChannelDevRepositoryService newService() throws Exception {
        mapper = mock(DevRepositoryMapper.class);
        jdbc = mock(JdbcTemplate.class);
        browse = mock(ChannelDevBrowseService.class);
        ChannelDevRepositoryService s = new ChannelDevRepositoryService();
        set(s, "repositoryMapper", mapper);
        set(s, "jdbcTemplate", jdbc);
        set(s, "browseService", browse);
        return s;
    }

    private static void set(Object target, String name, Object value) throws Exception {
        Field f = ChannelDevRepositoryService.class.getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static boolean invokeUpsert(ChannelDevRepositoryService s, CodeupClient.Repository remote)
            throws Exception {
        Method m = ChannelDevRepositoryService.class.getDeclaredMethod("upsert", CodeupClient.Repository.class);
        m.setAccessible(true);
        return (boolean) m.invoke(s, remote);
    }

    private static CodeupClient.Repository remote(Long id) {
        return new CodeupClient.Repository(id, "repo-" + id, "group/repo-" + id, "desc",
                "https://codeup/repo", "master", "private", false, LocalDateTime.now());
    }

    @Test
    void 全新仓库走insert并返回true() throws Exception {
        ChannelDevRepositoryService s = newService();
        when(mapper.selectByCodeupId(1L)).thenReturn(null);
        // findSoftDeletedRow: 无软删行
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(new ArrayList<>());
        when(mapper.insert(any(DevRepositoryDO.class))).thenReturn(1);

        boolean created = invokeUpsert(s, remote(1L));

        assertTrue(created, "全新仓库应返回 true 表示新增");
        verify(mapper).insert(any(DevRepositoryDO.class));
        verify(mapper, never()).updateById(any(DevRepositoryDO.class));
    }

    @Test
    void 软删行存在时复活不新插() throws Exception {
        ChannelDevRepositoryService s = newService();
        when(mapper.selectByCodeupId(2L)).thenReturn(null);
        // findSoftDeletedRow: 命中一条软删行
        List<Map<String, Object>> soft = new ArrayList<>();
        soft.add(Map.of("id", 55L, "tenant_id", 0L));
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(soft);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        boolean created = invokeUpsert(s, remote(2L));

        assertFalse(created, "复活软删行不算新增");
        verify(mapper, never()).insert(any(DevRepositoryDO.class));
        // 复活走 UPDATE ... SET deleted=b'0'
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().contains("deleted = b'0'"), "复活 SQL 应把 deleted 置回 0：" + sql.getValue());
    }

    @Test
    void 已存在活仓库走更新() throws Exception {
        ChannelDevRepositoryService s = newService();
        DevRepositoryDO existing = new DevRepositoryDO();
        existing.setId(77L);
        when(mapper.selectByCodeupId(3L)).thenReturn(existing);
        when(mapper.updateById(any(DevRepositoryDO.class))).thenReturn(1);

        boolean created = invokeUpsert(s, remote(3L));

        assertFalse(created, "更新已有仓库不算新增");
        verify(mapper, never()).insert(any(DevRepositoryDO.class));
        ArgumentCaptor<DevRepositoryDO> cap = ArgumentCaptor.forClass(DevRepositoryDO.class);
        verify(mapper).updateById(cap.capture());
        assertEquals(77L, cap.getValue().getId(), "更新必须用已有记录 id，禁止插入新行撞唯一索引");
    }
}
