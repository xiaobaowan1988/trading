package com.exchange.common.redis;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Redis balance key format and fixed-point scaling utilities.
 *
 * Balances are stored as long integers scaled by SCALE (10^6 = 6 decimal places)
 * to avoid floating-point issues and enable exact INCRBY arithmetic.
 *
 * Example: 1000000.500000 USD → stored as 1000000500000L
 */
public final class BalanceKeyUtil {

    private BalanceKeyUtil() {}

    /** 6 decimal places precision. */
    public static final long SCALE = 1_000_000L;

    /** Key for spendable balance. */
    public static String availableKey(long userId, String assetCode) {
        return "bal:" + userId + ":" + assetCode + ":avail";
    }

    /** Key for frozen balance (locked by open orders). */
    public static String frozenKey(long userId, String assetCode) {
        return "bal:" + userId + ":" + assetCode + ":frozen";
    }

    /** Convert BigDecimal → scaled long for Redis storage. */
    public static long toScaled(BigDecimal amount) {
        return amount.multiply(BigDecimal.valueOf(SCALE))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
    }

    /** Convert scaled long from Redis → BigDecimal. */
    public static BigDecimal fromScaled(long scaled) {
        return BigDecimal.valueOf(scaled, 6); // scale = 6 decimal places
    }

    public static BigDecimal fromScaledString(String s) {
        if (s == null) return BigDecimal.ZERO;
        return fromScaled(Long.parseLong(s));
    }
}
