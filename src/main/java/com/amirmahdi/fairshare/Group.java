package com.amirmahdi.fairshare;

import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A group of people sharing costs: flatmates, a trip, a project team.
 * Holds the members and the expense history, and knows everyone's balance.
 */
public final class Group {

    private final Set<String> members = new LinkedHashSet<>();
    private final List<Expense> expenses = new ArrayList<>();
    /** Undo stack: each entry reverses one change. A small use of the Command pattern. */
    private final Deque<Runnable> undoStack = new ArrayDeque<>();

    public void addMember(String name) {
        String clean = name.strip();
        if (clean.isEmpty()) {
            throw new IllegalArgumentException("Name is required");
        }
        if (clean.matches(".*[,;:=\"].*")) {
            throw new IllegalArgumentException("Names cannot contain , ; : = or quotes");
        }
        if (!members.add(clean)) {
            throw new IllegalArgumentException(clean + " is already in the group");
        }
        undoStack.push(() -> members.remove(clean));
    }

    public Expense addExpense(String description, String payer, Money amount, SplitStrategy strategy) {
        return addExpense(LocalDate.now(), description, payer, amount, strategy);
    }

    public Expense addExpense(LocalDate date, String description, String payer, Money amount, SplitStrategy strategy) {
        requireMember(payer);
        Map<String, Money> shares = strategy.split(amount);
        shares.keySet().forEach(this::requireMember);
        Expense expense = new Expense(date, description, payer, amount, shares);
        expenses.add(expense);
        undoStack.push(() -> expenses.remove(expenses.size() - 1));
        return expense;
    }

    /** Reverses the last change. Returns false if there is nothing to undo. */
    public boolean undo() {
        if (undoStack.isEmpty()) {
            return false;
        }
        undoStack.pop().run();
        return true;
    }

    /**
     * Net balance per person: what they paid minus what they owe.
     * Positive = the group owes them; negative = they owe the group. Always sums to zero.
     */
    public Map<String, Money> balances() {
        Map<String, Money> result = new LinkedHashMap<>();
        members.forEach(m -> result.put(m, Money.ZERO));
        for (Expense e : expenses) {
            result.merge(e.payer(), e.amount(), Money::plus);
            e.shares().forEach((person, share) -> result.merge(person, share.negate(), Money::plus));
        }
        return result;
    }

    public Money totalSpent() {
        return expenses.stream().map(Expense::amount).reduce(Money.ZERO, Money::plus);
    }

    public Set<String> members() {
        return Collections.unmodifiableSet(members);
    }

    public List<Expense> expenses() {
        return Collections.unmodifiableList(expenses);
    }

    public boolean hasMember(String name) {
        return members.contains(name);
    }

    private void requireMember(String name) {
        if (!members.contains(name)) {
            throw new IllegalArgumentException(name + " is not in the group. Add them first with: member " + name);
        }
    }

    /** Used when loading from a file, so loading does not fill the undo history. */
    void clearUndoHistory() {
        undoStack.clear();
    }
}
