package com.amirmahdi.fairshare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MoneyAndSplitTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "150    | 15000",
            "150.5  | 15050",
            "150,50 | 15050",
            "0.01   | 1",
            "-20    | -2000"
    })
    void parsesAmounts(String input, long kurus) {
        assertEquals(new Money(kurus), Money.parse(input));
    }

    @Test
    void isExactWhereDoubleIsNot() {
        assertEquals(Money.parse("0.3"), Money.parse("0.1").plus(Money.parse("0.2")));
    }

    @Test
    void rejectsTooManyDecimalsAndGarbage() {
        assertThrows(IllegalArgumentException.class, () -> Money.parse("1.005"));
        assertThrows(IllegalArgumentException.class, () -> Money.parse("ten"));
    }

    @Test
    void formatsAsLira() {
        assertEquals("1234.50 TL", new Money(123450).toString());
    }

    @Test
    void equalSplitNeverLosesAKurus() {
        Map<String, Money> shares = new SplitStrategy.Equal(List.of("Ali", "Sara", "Reza")).split(Money.parse("100"));
        assertEquals(new Money(3334), shares.get("Ali"));
        assertEquals(new Money(3333), shares.get("Sara"));
        assertEquals(new Money(3333), shares.get("Reza"));
        assertEquals(Money.parse("100"), sum(shares));
    }

    @Test
    void percentSplitUsesLargestRemainder() {
        Map<String, Integer> percents = new LinkedHashMap<>();
        percents.put("Ali", 33);
        percents.put("Sara", 33);
        percents.put("Reza", 34);
        Map<String, Money> shares = new SplitStrategy.Percent(percents).split(new Money(1001));
        assertEquals(new Money(1001), sum(shares));
        // Exact shares: 330.33, 330.33, 340.34 kuruş. Reza's .34 is the largest remainder, so he gets the spare kuruş.
        assertEquals(new Money(330), shares.get("Ali"));
        assertEquals(new Money(330), shares.get("Sara"));
        assertEquals(new Money(341), shares.get("Reza"));
    }

    @Test
    void percentMustAddUpTo100() {
        assertThrows(IllegalArgumentException.class, () -> new SplitStrategy.Percent(Map.of("Ali", 50, "Sara", 40)));
    }

    @Test
    void exactSharesMustMatchTotal() {
        SplitStrategy exact = new SplitStrategy.Exact(Map.of("Ali", Money.parse("100"), "Sara", Money.parse("150")));
        assertThrows(IllegalArgumentException.class, () -> exact.split(Money.parse("300")));
    }

    private static Money sum(Map<String, Money> shares) {
        return shares.values().stream().reduce(Money.ZERO, Money::plus);
    }
}
