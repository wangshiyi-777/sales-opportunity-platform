package com.company.sales.module.channel.service.agent;

import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.service.ChannelBusinessGuard;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * R9-09：{@link ChannelAgentOperations} 写操作的财务权限闸门。
 *
 * 这是「业务助手」最容易越权的一层：预览 / 执行财务类卡片前，必须先校验：
 *   - 价格 / 欠款 / 平账类 → channel:finance:secret（老板底账级）；
 *   - 到账登记 / 开票    → channel:finance:contract；
 * 缺权限必须在触碰任何业务 Service 之前就抛错。这里用反射注入 businessGuard，
 * 让 requirePermission 抛错，断言它在正确的位置被以正确的权限码调用。
 */
class ChannelAgentOperationsPermissionTest {

    private static ChannelAgentOperations withGuard(ChannelBusinessGuard guard) throws Exception {
        ChannelAgentOperations ops = new ChannelAgentOperations();
        Field f = ChannelAgentOperations.class.getDeclaredField("businessGuard");
        f.setAccessible(true);
        f.set(ops, guard);
        return ops;
    }

    private static String capturedPermission(ChannelBusinessGuard guard) {
        ArgumentCaptor<String> cap = ArgumentCaptor.forClass(String.class);
        verify(guard, atLeastOnce()).requirePermission(cap.capture());
        return cap.getAllValues().get(0);
    }

    @Test
    void 到账登记执行前要求合同权限() throws Exception {
        ChannelBusinessGuard guard = mock(ChannelBusinessGuard.class);
        doThrow(new ServiceException(403, "denied")).when(guard).requirePermission(anyString());
        ChannelAgentOperations ops = withGuard(guard);

        assertThrows(ServiceException.class,
                () -> ops.execute(ChannelAgentOperations.REGISTER_RECEIPT, new HashMap<>(), "k"));
        assertEquals("channel:finance:contract", capturedPermission(guard));
    }

    @Test
    void 开票执行前要求合同权限() throws Exception {
        ChannelBusinessGuard guard = mock(ChannelBusinessGuard.class);
        doThrow(new ServiceException(403, "denied")).when(guard).requirePermission(anyString());
        ChannelAgentOperations ops = withGuard(guard);

        assertThrows(ServiceException.class,
                () -> ops.execute(ChannelAgentOperations.REGISTER_INVOICE, new HashMap<>(), "k"));
        assertEquals("channel:finance:contract", capturedPermission(guard));
    }

    @Test
    void 改价预览前要求底账权限() throws Exception {
        ChannelBusinessGuard guard = mock(ChannelBusinessGuard.class);
        doThrow(new ServiceException(403, "denied")).when(guard).requirePermission(anyString());
        ChannelAgentOperations ops = withGuard(guard);

        assertThrows(ServiceException.class,
                () -> ops.preview(ChannelAgentOperations.UPDATE_PRICES, new HashMap<>()));
        assertEquals("channel:finance:secret", capturedPermission(guard));
    }

    @Test
    void 欠款还款执行前要求底账权限() throws Exception {
        ChannelBusinessGuard guard = mock(ChannelBusinessGuard.class);
        doThrow(new ServiceException(403, "denied")).when(guard).requirePermission(anyString());
        ChannelAgentOperations ops = withGuard(guard);

        assertThrows(ServiceException.class,
                () -> ops.execute(ChannelAgentOperations.DEBT_REPAYMENT, new HashMap<>(), "k"));
        assertEquals("channel:finance:secret", capturedPermission(guard));
    }

    @Test
    void 平账费用预览前要求底账权限() throws Exception {
        ChannelBusinessGuard guard = mock(ChannelBusinessGuard.class);
        doThrow(new ServiceException(403, "denied")).when(guard).requirePermission(anyString());
        ChannelAgentOperations ops = withGuard(guard);

        assertThrows(ServiceException.class,
                () -> ops.preview(ChannelAgentOperations.COLLECTION_FEE, new HashMap<>()));
        assertEquals("channel:finance:secret", capturedPermission(guard));
    }
}
