package com.amirmahdi.fairshare;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive command line. Reads commands from any reader and writes to any stream,
 * which is what makes it possible to test the whole shell without a real terminal.
 */
public final class Shell {

    private Group group = new Group();
    private final PrintStream out;

    public Shell(PrintStream out) {
        this.out = out;
    }

    public void run(BufferedReader in, boolean interactive) throws IOException {
        if (interactive) {
            out.println("FairShare - split shared expenses fairly. Type 'help' for commands.");
        }
        String line;
        while (true) {
            if (interactive) {
                out.print("> ");
                out.flush();
            }
            line = in.readLine();
            if (line == null || line.strip().equals("exit")) {
                break;
            }
            execute(line);
        }
    }

    /** Runs one command. Errors are shown to the user, never thrown, so one typo can't crash the session. */
    public void execute(String line) {
        try {
            List<String> args = tokenize(line);
            if (args.isEmpty() || args.get(0).startsWith("#")) {
                return;
            }
            switch (args.get(0)) {
                case "member" -> addMembers(args);
                case "expense" -> addExpense(args);
                case "balances" -> printBalances();
                case "settle" -> printSettlement();
                case "history" -> printHistory();
                case "undo" -> out.println(group.undo() ? "Undone." : "Nothing to undo.");
                case "save" -> save(args);
                case "load" -> load(args);
                case "help" -> printHelp();
                default -> out.println("Unknown command '" + args.get(0) + "'. Type 'help'.");
            }
        } catch (IllegalArgumentException | IOException e) {
            out.println("Error: " + e.getMessage());
        }
    }

    private void addMembers(List<String> args) {
        require(args.size() >= 2, "Usage: member <name> [name...]");
        for (String name : args.subList(1, args.size())) {
            group.addMember(name);
        }
        out.println("Group: " + String.join(", ", group.members()));
    }

    /**
     * expense "description" amount payer                      (split equally between everyone)
     * expense "description" amount payer split A,B             (equally between A and B)
     * expense "description" amount payer exact A=100,B=50
     * expense "description" amount payer percent A=30,B=70
     */
    private void addExpense(List<String> args) {
        require(args.size() == 4 || args.size() == 6,
                "Usage: expense \"description\" <amount> <payer> [split A,B | exact A=10,B=20 | percent A=30,B=70]");
        String description = args.get(1);
        Money amount = Money.parse(args.get(2));
        String payer = args.get(3);

        SplitStrategy strategy;
        if (args.size() == 4) {
            require(!group.members().isEmpty(), "Add members first");
            strategy = new SplitStrategy.Equal(new ArrayList<>(group.members()));
        } else {
            String spec = args.get(5);
            strategy = switch (args.get(4)) {
                case "split" -> new SplitStrategy.Equal(List.of(spec.split(",")));
                case "exact" -> {
                    Map<String, Money> amounts = new LinkedHashMap<>();
                    parsePairs(spec).forEach((k, v) -> amounts.put(k, Money.parse(v)));
                    yield new SplitStrategy.Exact(amounts);
                }
                case "percent" -> {
                    Map<String, Integer> percents = new LinkedHashMap<>();
                    parsePairs(spec).forEach((k, v) -> percents.put(k, parseInt(v)));
                    yield new SplitStrategy.Percent(percents);
                }
                default -> throw new IllegalArgumentException("Split type must be split, exact or percent");
            };
        }
        Expense e = group.addExpense(description, payer, amount, strategy);
        out.println("Added: " + e.description() + ", " + e.amount() + " paid by " + e.payer());
    }

    private void printBalances() {
        out.println("Total spent: " + group.totalSpent());
        group.balances().forEach((person, money) -> {
            String status = money.isPositive() ? "gets back " + money
                    : money.isNegative() ? "owes " + money.negate()
                    : "is settled";
            out.println("  " + person + " " + status);
        });
    }

    private void printSettlement() {
        List<SettlementPlanner.Transfer> transfers = SettlementPlanner.settle(group.balances());
        if (transfers.isEmpty()) {
            out.println("Everyone is settled up.");
            return;
        }
        out.println("To settle up (" + transfers.size() + (transfers.size() == 1 ? " transfer" : " transfers") + "):");
        transfers.forEach(t -> out.println("  " + t));
    }

    private void printHistory() {
        if (group.expenses().isEmpty()) {
            out.println("No expenses yet.");
            return;
        }
        for (Expense e : group.expenses()) {
            out.println("  " + e.date() + "  " + e.description() + "  " + e.amount() + "  paid by " + e.payer());
        }
    }

    private void save(List<String> args) throws IOException {
        require(args.size() == 2, "Usage: save <file.csv>");
        CsvStore.save(group, Path.of(args.get(1)));
        out.println("Saved to " + args.get(1));
    }

    private void load(List<String> args) throws IOException {
        require(args.size() == 2, "Usage: load <file.csv>");
        group = CsvStore.load(Path.of(args.get(1)));
        out.println("Loaded " + group.members().size() + " members and " + group.expenses().size() + " expenses.");
    }

    private void printHelp() {
        out.println("""
                Commands:
                  member Ali Sara Reza                         add people to the group
                  expense "Rent" 15000 Ali                     Ali paid, split equally between everyone
                  expense "Dinner" 900 Sara split Ali,Sara     split equally between some people
                  expense "Taxi" 300 Ali exact Ali=100,Sara=200
                  expense "Groceries" 1000 Sara percent Ali=30,Sara=70
                  balances                                     who owes and who gets back
                  settle                                       fewest transfers to settle everyone
                  history | undo | save file.csv | load file.csv | exit""");
    }

    private static Map<String, String> parsePairs(String spec) {
        Map<String, String> pairs = new LinkedHashMap<>();
        for (String part : spec.split(",")) {
            int eq = part.indexOf('=');
            require(eq > 0, "Expected name=value, got '" + part + "'");
            pairs.put(part.substring(0, eq).strip(), part.substring(eq + 1).strip());
        }
        return pairs;
    }

    private static int parseInt(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Not a whole number: " + text);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    /** Splits a command line on spaces, keeping "quoted text" together. */
    static List<String> tokenize(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean hasToken = false;
        for (char c : line.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
                hasToken = true;
            } else if (Character.isWhitespace(c) && !inQuotes) {
                if (hasToken) {
                    tokens.add(current.toString());
                    current.setLength(0);
                    hasToken = false;
                }
            } else {
                current.append(c);
                hasToken = true;
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("Missing closing quote");
        }
        if (hasToken) {
            tokens.add(current.toString());
        }
        return tokens;
    }
}
