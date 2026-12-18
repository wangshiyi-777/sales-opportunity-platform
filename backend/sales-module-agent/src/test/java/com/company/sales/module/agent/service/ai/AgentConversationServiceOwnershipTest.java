package com.company.sales.module.agent.service.ai;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.company.sales.module.agent.entity.ai.AgentConversation;
import com.company.sales.module.agent.mapper.ai.AgentConversationMapper;
import com.company.sales.module.agent.mapper.ai.AgentRunMapper;
import com.company.sales.module.agent.service.ai.agentscope.runtime.AgentRuntimeSchedulers;
import com.company.sales.module.agent.service.ai.agentscope.state.AgentStateCleanupPolicyService;
import com.company.sales.module.agent.service.ai.agentscope.state.AgentStatePreflight;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * R9-09：AgentConversationService 归属校验边界。
 *
 * conversationId 暴露给浏览器，返回消息/历史的读取必须走 {@code getOwnedByConversationId}：
 * 它用<b>带条件的 selectOne</b>（user_id + deleted=0）查，而不是无作用域的
 * {@code selectByConversationIdForUpdate}——否则任何拿到他人 conversationId 的人都能读到别人的对话。
 * 这里锁死「历史读取走 scoped 查询、绝不走无作用域查询」这条契约。
 */
class AgentConversationServiceOwnershipTest {

    @BeforeAll
    static void initMybatisPlusTableInfo() {
        // LambdaQueryWrapper 的 getSqlSegment() 依赖 MyBatis-Plus 的列缓存，
        // 需先为实体注册 TableInfo，否则会抛 "can not find lambda cache for this entity"。
        MapperBuilderAssistant assistant =
                new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, AgentConversation.class);
    }

    private AgentConversationService service(AgentConversationMapper conversationMapper) {
        return new AgentConversationService(
                conversationMapper,
                mock(AgentStatePreflight.class),
                mock(AgentStateCleanupPolicyService.class),
                mock(AgentRunMapper.class),
                mock(AgentRuntimeSchedulers.class));
    }

    @Test
    void getOwnedByConversationId_查询条件必须带user_id与deleted() {
        AgentConversationMapper mapper = mock(AgentConversationMapper.class);
        AgentConversation row = new AgentConversation();
        row.setConversationId("conv-1");
        row.setUserId(42L);
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(row);

        AgentConversation got = service(mapper).getOwnedByConversationId("conv-1", 42L);

        assertEquals(row, got, "应原样透传带条件查询的结果");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Wrapper<AgentConversation>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(mapper).selectOne(captor.capture());
        String segment = captor.getValue().getSqlSegment();
        assertNotNull(segment);
        // 归属校验核心：必须按 user_id 过滤，且排除软删行
        assertTrue(segment.contains("user_id"), "必须按 user_id 过滤，禁止越权读他人对话: " + segment);
        assertTrue(segment.contains("deleted"), "必须过滤软删行: " + segment);
        assertTrue(segment.contains("conversation_id"), "应按 conversationId 查询: " + segment);
        // 绝不能走无作用域的 for update 查询（那是给写路径用的）
        verify(mapper, never()).selectByConversationIdForUpdate(any());
    }

    @Test
    void getOwnedByConversationId_查不到时返回null不抛异常() {
        AgentConversationMapper mapper = mock(AgentConversationMapper.class);
        when(mapper.selectOne(any(Wrapper.class))).thenReturn(null);

        AgentConversation got = service(mapper).getOwnedByConversationId("conv-x", 99L);

        assertNull(got, "非归属用户查不到即为 null，交由上层当作无权限处理");
    }
}
