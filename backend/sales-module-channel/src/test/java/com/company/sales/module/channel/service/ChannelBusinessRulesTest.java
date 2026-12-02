package com.company.sales.module.channel.service;

import com.company.sales.framework.common.exception.ServiceException;
import com.company.sales.module.channel.util.ChannelUrls;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class ChannelBusinessRulesTest {
    private final ChannelBusinessGuard guard = new ChannelBusinessGuard();

    /**
     * 四期亮点「回款单行一键催办」：话术只能拼装真实事实，不能输出噪音占位。
     */
    @Test
    void chaseDraftOnlySaysRealFacts() {
        var draft = new com.company.sales.module.channel.controller.admin.receivableledger.vo.ReceivableLedgerChaseRespVO();
        draft.setContactName("张经理");
        draft.setOpportunityName("太仓医院信息化");
        draft.setAmount(new BigDecimal("135000"));
        draft.setInstallments(java.util.List.of("首款", "初验款"));
        draft.setOverdueDays(23);
        draft.setInvoiceNos(java.util.List.of("03219988"));
        draft.setLastPromiseDate(java.time.LocalDate.of(2026, 11, 20));
        String text = com.company.sales.module.channel.service.receivableledger.ChannelChaseDraftText.text(draft);
        assertTrue(text.startsWith("张经理，"));
        assertTrue(text.contains("太仓医院信息化"));
        assertTrue(text.contains("13.5 万元"));
        assertTrue(text.contains("首款、初验款"));
        assertTrue(text.contains("已逾期 23 天"));
        assertTrue(text.contains("03219988"));
        assertTrue(text.contains("2026-11-20"));
        // 没有发票号/承诺时不出现空占位
        draft.setInvoiceNos(java.util.List.of());
        draft.setLastPromiseDate(null);
        draft.setOverdueDays(-4);
        String lean = com.company.sales.module.channel.service.receivableledger.ChannelChaseDraftText.text(draft);
        assertTrue(lean.contains("还有 4 天到期"));
        assertFalse(lean.contains("发票号"));
        assertFalse(lean.contains("上次沟通"));
        assertFalse(lean.contains("—"));
        // 小额保留到元
        assertEquals("3200 元", com.company.sales.module.channel.service.receivableledger.ChannelChaseDraftText.wan(new BigDecimal("3200")));
    }

    @Test
    void rejectsMissingVersionInsteadOfSubstitutingLatestVersion() {
        assertEquals(VERSION_REQUIRED.getCode(), assertThrows(ServiceException.class, () -> guard.version(null, 8)).getCode());
    }

    @Test
    void rejectsStaleVersion() {
        assertEquals(VERSION_CONFLICT.getCode(), assertThrows(ServiceException.class, () -> guard.version(7, 8)).getCode());
        assertEquals(8, guard.version(8, 8));
    }

    @Test
    void moneyIsExactAndCannotBeRoundedSilently() {
        assertThrows(ServiceException.class, () -> guard.amount(new BigDecimal("0.001"), true));
        assertThrows(ServiceException.class, () -> guard.amount(new BigDecimal("-0.01"), false));
        assertThrows(ServiceException.class, () -> guard.amount(new BigDecimal("10000000000000000.00"), true));
        assertDoesNotThrow(() -> guard.amount(new BigDecimal("9999999999999999.99"), true));
        assertDoesNotThrow(() -> guard.amount(new BigDecimal("3.000"), true));
    }

    @Test
    void zeroIsValidOnlyForNonPaymentAmounts() {
        assertThrows(ServiceException.class, () -> guard.amount(BigDecimal.ZERO, true));
        assertDoesNotThrow(() -> guard.amount(BigDecimal.ZERO, false));
    }

    @Test
    void firstReleaseAcceptsOnlyCny() {
        assertThrows(ServiceException.class, () -> guard.currency("USD"));
        assertThrows(ServiceException.class, () -> guard.currency(null));
        assertDoesNotThrow(() -> guard.currency("CNY"));
    }

    /**
     * 四期安全修复：公告链接必须是 http/https。
     *
     * <p>公告链接由用户填写、直接渲染成 href，`javascript:` 会被一点即执行，
     * 而令牌存在 localStorage，脚本能直接读走。
     */
    @Test
    void bidNoticeUrlMustBeHttp() {
        assertThrows(ServiceException.class, () -> ChannelUrls.requireSafe("javascript:alert(document.cookie)", "公告链接"));
        assertThrows(ServiceException.class, () -> ChannelUrls.requireSafe("data:text/html,<script>x</script>", "公告链接"));
        assertThrows(ServiceException.class, () -> ChannelUrls.requireSafe("https://a.com/\" onmouseover=\"x", "公告链接"));
        assertEquals("https://example.com/t/1", ChannelUrls.requireSafe("https://example.com/t/1", "公告链接"));
        assertNull(ChannelUrls.requireSafe("  ", "公告链接"));
        // 历史脏数据：渲染前也要拦
        assertFalse(ChannelUrls.isSafe("javascript:alert(1)"));
        assertTrue(ChannelUrls.isSafe("http://example.com"));
    }
}
