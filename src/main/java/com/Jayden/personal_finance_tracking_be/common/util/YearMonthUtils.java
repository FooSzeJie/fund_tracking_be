package com.Jayden.personal_finance_tracking_be.common.util;

import com.Jayden.personal_finance_tracking_be.common.exception.BadRequestException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

public final class YearMonthUtils {

    private static final Pattern YEAR_MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");

    private YearMonthUtils() {
    }

    public static YearMonth parseOrThrow(String raw) {
        if (raw == null || !YEAR_MONTH_PATTERN.matcher(raw.trim()).matches()) {
            throw new BadRequestException("Month must be in YYYY-MM format (e.g., 2026-12)");
        }
        try {
            return YearMonth.parse(raw.trim());
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("Month must be in YYYY-MM format (e.g., 2026-12)");
        }
    }
}
