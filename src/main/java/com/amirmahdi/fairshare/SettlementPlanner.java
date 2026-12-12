package com.amirmahdi.fairshare;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Turns balances into a short list of "X pays Y" transfers that settles everyone.
 *
 * <p>Greedy algorithm: repeatedly match the person who is owed the most with the
 * person who owes the most, and move the smaller of the two amounts. Each step
 * clears at least one person, so for n people there are at most n - 1 transfers,
 * compared with up to n(n-1)/2 if everyone paid everyone back per expense.
 *
 * <p>Finding the true minimum is NP-hard (it contains the subset-sum problem),
 * so a fast greedy with a proven n - 1 bound is the practical choice.
 *
 * <p>Complexity: O(n log n) time with two heaps, O(n) memory.
 */
public final class SettlementPlanner {

    public record Transfer(String from, String to, Money amount) {
        @Override
        public String toString() {
            return from + " pays " + to + " " + amount;
        }
    }

    private record Balance(String person, long kurus) { }

    private SettlementPlanner() { }

    public static List<Transfer> settle(Map<String, Money> balances) {
        long sum = balances.values().stream().mapToLong(Money::kurus).sum();
        if (sum != 0) {
            throw new IllegalArgumentException("Balances must sum to zero, got " + new Money(sum));
        }

        // Max-heaps by amount; ties broken by name so the output is deterministic.
        Comparator<Balance> largestFirst = Comparator.comparingLong(Balance::kurus).reversed()
                .thenComparing(Balance::person);
        PriorityQueue<Balance> creditors = new PriorityQueue<>(largestFirst);
        PriorityQueue<Balance> debtors = new PriorityQueue<>(largestFirst);
        balances.forEach((person, money) -> {
            if (money.isPositive()) {
                creditors.add(new Balance(person, money.kurus()));
            } else if (money.isNegative()) {
                debtors.add(new Balance(person, -money.kurus())); // store what they owe as positive
            }
        });

        List<Transfer> transfers = new ArrayList<>();
        while (!creditors.isEmpty() && !debtors.isEmpty()) {
            Balance creditor = creditors.poll();
            Balance debtor = debtors.poll();
            long amount = Math.min(creditor.kurus(), debtor.kurus());
            transfers.add(new Transfer(debtor.person(), creditor.person(), new Money(amount)));
            if (creditor.kurus() > amount) {
                creditors.add(new Balance(creditor.person(), creditor.kurus() - amount));
            }
            if (debtor.kurus() > amount) {
                debtors.add(new Balance(debtor.person(), debtor.kurus() - amount));
            }
        }
        return transfers;
    }
}
