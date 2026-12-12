package com.amirmahdi.fairshare;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * An amount of money stored as whole kuruş (1 TL = 100 kuruş) in a {@code long}.
 *
 * <p>Why not {@code double}? Because 0.1 + 0.2 != 0.3 in binary floating point,
 * and a bill split that "loses" a kuruş every time is a bug. Integers are exact.
 */
public record Money(long kurus) implements Comparable<Money> {

    public static final Money ZERO = new Money(0);

    /** Parses user input like "150", "150.5" or "150,50" (Turkish decimal comma). */
    public static Money parse(String text) {
        String normalized = text.strip().replace(',', '.');
        BigDecimal value;
        try {
            value = new BigDecimal(normalized);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a valid amount: " + text);
        }
        if (value.scale() > 2) {
            throw new IllegalArgumentException("At most 2 decimal places allowed: " + text);
        }
        return new Money(value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact());
    }

    public static Money ofLira(long lira) {
        return new Money(Math.multiplyExact(lira, 100));
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(kurus, other.kurus)); // throws on overflow instead of wrapping
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(kurus, other.kurus));
    }

    public Money negate() {
        return new Money(Math.negateExact(kurus));
    }

    public boolean isPositive() {
        return kurus > 0;
    }

    public boolean isNegative() {
        return kurus < 0;
    }

    public boolean isZero() {
        return kurus == 0;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(kurus, other.kurus);
    }

    /** "1234.50 TL" */
    @Override
    public String toString() {
        return BigDecimal.valueOf(kurus, 2).toPlainString() + " TL";
    }
}
