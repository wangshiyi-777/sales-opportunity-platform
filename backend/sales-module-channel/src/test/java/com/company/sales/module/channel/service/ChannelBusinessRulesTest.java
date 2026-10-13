package com.company.sales.module.channel.service;

import com.company.sales.framework.common.exception.ServiceException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static com.company.sales.module.channel.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;

class ChannelBusinessRulesTest {
    private final ChannelBusinessGuard guard = new ChannelBusinessGuard();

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
}
