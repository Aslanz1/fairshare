package com.amirmahdi.fairshare;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * How one expense is divided between people.
 *
 * <p>A sealed interface: the compiler knows these are the only three kinds of split,
 * so a {@code switch} over them can be checked for completeness.
 *
 * <p>Every strategy guarantees that the shares add up to exactly the total, to the kuruş.
 */
public sealed interface SplitStrategy permits SplitStrategy.Equal, SplitStrategy.Exact, SplitStrategy.Percent {

    Map<String, Money> split(Money total);

    /** Same share for everyone. Leftover kuruş go one each to the first people, so nothing is lost. */
    record Equal(List<String> people) implements SplitStrategy {
        public Equal {
            if (people.isEmpty()) {
                throw new IllegalArgumentException("Split between at least one person");
            }
            people = List.copyOf(people);
        }

        @Override
        public Map<String, Money> split(Money total) {
            long base = total.kurus() / people.size();
            long remainder = total.kurus() % people.size();
            Map<String, Money> shares = new LinkedHashMap<>();
            for (int i = 0; i < people.size(); i++) {
                shares.put(people.get(i), new Money(base + (i < remainder ? 1 : 0)));
            }
            return shares;
        }
    }

    /** Each person's amount is given directly, e.g. Ali=100, Sara=200. Must add up to the total. */
    record Exact(Map<String, Money> amounts) implements SplitStrategy {
        public Exact {
            amounts = new LinkedHashMap<>(amounts); // keeps the order the user typed
        }

        @Override
        public Map<String, Money> split(Money total) {
            Money sum = amounts.values().stream().reduce(Money.ZERO, Money::plus);
            if (!sum.equals(total)) {
                throw new IllegalArgumentException("Exact shares add up to " + sum + ", but the expense is " + total);
            }
            return new LinkedHashMap<>(amounts);
        }
    }

    /**
     * Percentages that must sum to 100, e.g. Ali=30, Sara=70.
     * Uses the largest-remainder method so rounding is fair and the total is preserved.
     */
    record Percent(Map<String, Integer> percents) implements SplitStrategy {
        public Percent {
            int sum = percents.values().stream().mapToInt(Integer::intValue).sum();
            if (sum != 100) {
                throw new IllegalArgumentException("Percentages must add up to 100, got " + sum);
            }
            percents = new LinkedHashMap<>(percents);
        }

        @Override
        public Map<String, Money> split(Money total) {
            record Part(String person, long floor, long remainder) { }
            List<Part> parts = new ArrayList<>();
            long assigned = 0;
            for (Map.Entry<String, Integer> e : percents.entrySet()) {
                long exact = Math.multiplyExact(total.kurus(), e.getValue()); // in hundredths of a kuruş
                parts.add(new Part(e.getKey(), exact / 100, exact % 100));
                assigned += exact / 100;
            }
            long leftover = total.kurus() - assigned;
            // Give the leftover kuruş to whoever lost the most in rounding.
            List<Part> byRemainder = new ArrayList<>(parts);
            byRemainder.sort(Comparator.comparingLong(Part::remainder).reversed());
            Map<String, Money> shares = new LinkedHashMap<>();
            for (Part p : parts) {
                shares.put(p.person(), new Money(p.floor()));
            }
            for (int i = 0; i < leftover; i++) {
                String person = byRemainder.get(i).person();
                shares.put(person, shares.get(person).plus(new Money(1)));
            }
            return shares;
        }
    }
}
