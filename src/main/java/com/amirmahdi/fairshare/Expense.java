package com.amirmahdi.fairshare;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Something one person paid for, and how much each person owes for it. */
public record Expense(LocalDate date, String description, String payer, Money amount, Map<String, Money> shares) {

    public Expense {
        if (description.isBlank()) {
            throw new IllegalArgumentException("Description is required");
        }
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        Money sum = shares.values().stream().reduce(Money.ZERO, Money::plus);
        if (!sum.equals(amount)) {
            // The invariant the whole app relies on: shares always add up to the amount.
            throw new IllegalArgumentException("Shares add up to " + sum + " but amount is " + amount);
        }
        shares = Collections.unmodifiableMap(new LinkedHashMap<>(shares));
    }
}
