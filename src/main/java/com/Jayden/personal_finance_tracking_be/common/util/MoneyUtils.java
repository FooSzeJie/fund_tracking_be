package com.Jayden.personal_finance_tracking_be.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public final class MoneyUtils {

    public static final int DISPLAY_SCALE = 2;
    public static final int STORAGE_SCALE = 4;
    public static final int RATE_SCALE = 8;
    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private MoneyUtils() {
    }

    public static BigDecimal toDisplayScale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
        }
        return value.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal toStorageScale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO.setScale(STORAGE_SCALE, RoundingMode.HALF_UP);
        }
        return value.setScale(STORAGE_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal toRateScale(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ONE.setScale(RATE_SCALE, RoundingMode.HALF_UP);
        }
        return value.setScale(RATE_SCALE, RoundingMode.HALF_UP);
    }

    public static BigDecimal percentage(BigDecimal part, BigDecimal total) {
        if (part == null || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(DISPLAY_SCALE, RoundingMode.HALF_UP);
        }
        return part.multiply(HUNDRED).divide(total, DISPLAY_SCALE, RoundingMode.HALF_UP);
    }

    public static String normalizeCurrency(String currency) {
        return currency == null ? null : currency.trim().toUpperCase(Locale.ROOT);
    }
}
