package com.annixammu.sparksfullyrpg;

import java.math.BigDecimal;

final class AdSessionReport {
    static final int DISPLAY_LIMIT = 99_999;
    static final long USD_LIMIT_MICROS = 99_999_900_000L;

    private final int[] impressions = new int[2];
    private final long[] revenue = new long[2];

    void impression(boolean fallback) {
        int unit = fallback ? 1 : 0;
        if (impressions[unit] < DISPLAY_LIMIT) impressions[unit]++;
    }

    void paid(boolean fallback, String currency, long micros) {
        if (!"USD".equals(currency) || micros <= 0) return;
        int unit = fallback ? 1 : 0;
        revenue[unit] += Math.min(micros, USD_LIMIT_MICROS - revenue[unit]);
    }

    void clear() { java.util.Arrays.fill(impressions, 0); java.util.Arrays.fill(revenue, 0L); }

    String summary() {
        return "Primary: " + impressions[0] + " impressions, " + usd(revenue[0]) +
            "\nFallback: " + impressions[1] + " impressions, " + usd(revenue[1]) +
            "\nTotal USD revenue: " + usd(Math.min(USD_LIMIT_MICROS, revenue[0] + revenue[1]));
    }

    private static String usd(long micros) {
        return "$" + BigDecimal.valueOf(micros, 6).stripTrailingZeros().toPlainString();
    }
}
