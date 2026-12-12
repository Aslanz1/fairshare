package com.amirmahdi.fairshare;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupAndSettlementTest {

    private Group flat() {
        Group g = new Group();
        g.addMember("Ali");
        g.addMember("Sara");
        g.addMember("Reza");
        return g;
    }

    @Test
    void balancesAlwaysSumToZero() {
        Group g = flat();
        g.addExpense("Rent", "Ali", Money.parse("15000"), new SplitStrategy.Equal(List.of("Ali", "Sara", "Reza")));
        g.addExpense("Internet", "Sara", Money.parse("400"), new SplitStrategy.Equal(List.of("Ali", "Sara", "Reza")));
        Map<String, Money> b = g.balances();
        assertEquals(Money.ZERO, b.values().stream().reduce(Money.ZERO, Money::plus));
        // Ali paid 15000 and owes 5000 rent + 133.34 internet (400 / 3, he gets the spare kuruş).
        assertEquals(Money.parse("9866.66"), b.get("Ali"));
    }

    @Test
    void onlyMembersCanPayOrOwe() {
        Group g = flat();
        assertThrows(IllegalArgumentException.class,
                () -> g.addExpense("Pizza", "Mehmet", Money.parse("100"), new SplitStrategy.Equal(List.of("Ali"))));
        assertThrows(IllegalArgumentException.class,
                () -> g.addExpense("Pizza", "Ali", Money.parse("100"), new SplitStrategy.Equal(List.of("Mehmet"))));
    }

    @Test
    void undoReversesLastChange() {
        Group g = flat();
        g.addExpense("Taxi", "Ali", Money.parse("90"), new SplitStrategy.Equal(List.of("Ali", "Sara")));
        assertTrue(g.undo());
        assertTrue(g.expenses().isEmpty());
        assertTrue(g.undo()); // removes Reza
        assertFalse(g.hasMember("Reza"));
    }

    @Test
    void settlesAChainWithOneTransfer() {
        // Sara owes Ali 50 and Reza owes Sara 50: really Reza just pays Ali.
        Map<String, Money> balances = new LinkedHashMap<>();
        balances.put("Ali", Money.parse("50"));
        balances.put("Sara", Money.ZERO);
        balances.put("Reza", Money.parse("-50"));
        List<SettlementPlanner.Transfer> t = SettlementPlanner.settle(balances);
        assertEquals(List.of(new SettlementPlanner.Transfer("Reza", "Ali", Money.parse("50"))), t);
    }

    /** Property test: for many random groups, transfers settle everyone, and there are at most n - 1 of them. */
    @Test
    void randomBalancesAreFullySettledInAtMostNMinusOneTransfers() {
        Random random = new Random(42);
        for (int round = 0; round < 500; round++) {
            int n = 2 + random.nextInt(12);
            Map<String, Money> balances = new LinkedHashMap<>();
            long sum = 0;
            for (int i = 0; i < n - 1; i++) {
                long v = random.nextInt(200_001) - 100_000;
                balances.put("P" + i, new Money(v));
                sum += v;
            }
            balances.put("P" + (n - 1), new Money(-sum));

            List<SettlementPlanner.Transfer> transfers = SettlementPlanner.settle(balances);
            assertTrue(transfers.size() <= n - 1, "too many transfers: " + transfers.size());

            Map<String, Long> after = new HashMap<>();
            balances.forEach((p, m) -> after.put(p, m.kurus()));
            for (SettlementPlanner.Transfer t : transfers) {
                assertTrue(t.amount().isPositive());
                after.merge(t.from(), t.amount().kurus(), Long::sum);
                after.merge(t.to(), -t.amount().kurus(), Long::sum);
            }
            after.values().forEach(v -> assertEquals(0L, v));
        }
    }

    @Test
    void csvRoundTripKeepsEverything(@TempDir Path dir) throws IOException {
        Group g = new Group();
        g.addMember("Ayşe");
        g.addMember("Çağrı");
        g.addExpense("Rent, \"December\"", "Ayşe", Money.parse("1000.01"),
                new SplitStrategy.Equal(List.of("Ayşe", "Çağrı")));
        Path file = dir.resolve("flat.csv");
        CsvStore.save(g, file);

        Group loaded = CsvStore.load(file);
        assertEquals(g.members(), loaded.members());
        assertEquals(g.expenses(), loaded.expenses());
        assertEquals(g.balances(), loaded.balances());
        assertFalse(loaded.undo(), "loading should not create undo history");
    }

    @Test
    void csvParserHandlesQuotes() {
        assertEquals(List.of("a", "b,c", "say \"hi\"", ""), CsvStore.parseRow("a,\"b,c\",\"say \"\"hi\"\"\","));
    }

    @Test
    void shellRunsAWholeSessionAndSurvivesErrors() throws IOException {
        String script = """
                member Ali Sara Reza
                expense "Rent" 15000 Ali
                expense "Dinner at Kızılay" 900 Sara split Sara,Reza
                expense "Taxi" 300 Ali exact Ali=100,Sara=200
                expense "Oops" 50 Mehmet
                expense "Unclosed 10 Ali
                settle
                """;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new Shell(new PrintStream(buffer, true, StandardCharsets.UTF_8))
                .run(new BufferedReader(new StringReader(script)), false);
        String output = buffer.toString(StandardCharsets.UTF_8);

        assertTrue(output.contains("Error: Mehmet is not in the group"), output);
        assertTrue(output.contains("Error: Missing closing quote"), output);
        assertTrue(output.contains("To settle up (2 transfers):"), output);
        assertTrue(output.contains("Reza pays Ali 5450.00 TL"), output);
        assertTrue(output.contains("Sara pays Ali 4750.00 TL"), output);
    }

    @Test
    void tokenizerKeepsQuotedTextTogether() {
        assertEquals(List.of("expense", "Rent for May", "100", "Ali"),
                Shell.tokenize("expense \"Rent for May\"   100 Ali"));
    }
}
