package com.amirmahdi.fairshare;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Saves a group to a CSV file and loads it back. The file opens in Excel or Google Sheets.
 *
 * <pre>
 * type,date,description,payer,amount_kurus,shares
 * member,,Ali,,,
 * expense,2026-12-01,"Rent, December",Ali,1500000,Ali:500000;Sara:500000;Reza:500000
 * </pre>
 *
 * Fields containing commas or quotes are quoted following RFC 4180.
 */
public final class CsvStore {

    private static final String HEADER = "type,date,description,payer,amount_kurus,shares";

    private CsvStore() { }

    public static void save(Group group, Path file) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (String member : group.members()) {
            lines.add(row("member", "", member, "", "", ""));
        }
        for (Expense e : group.expenses()) {
            StringBuilder shares = new StringBuilder();
            e.shares().forEach((person, money) -> {
                if (shares.length() > 0) {
                    shares.append(';');
                }
                shares.append(person).append(':').append(money.kurus());
            });
            lines.add(row("expense", e.date().toString(), e.description(), e.payer(),
                    Long.toString(e.amount().kurus()), shares.toString()));
        }
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    public static Group load(Path file) throws IOException {
        Group group = new Group();
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) { // skip header
            if (lines.get(i).isBlank()) {
                continue;
            }
            List<String> f = parseRow(lines.get(i));
            if (f.size() != 6) {
                throw new IOException("Line " + (i + 1) + ": expected 6 fields, got " + f.size());
            }
            switch (f.get(0)) {
                case "member" -> group.addMember(f.get(2));
                case "expense" -> {
                    Map<String, Money> shares = new LinkedHashMap<>();
                    for (String part : f.get(5).split(";")) {
                        int colon = part.lastIndexOf(':');
                        shares.put(part.substring(0, colon), new Money(Long.parseLong(part.substring(colon + 1))));
                    }
                    group.addExpense(LocalDate.parse(f.get(1)), f.get(2), f.get(3),
                            new Money(Long.parseLong(f.get(4))), new SplitStrategy.Exact(shares));
                }
                default -> throw new IOException("Line " + (i + 1) + ": unknown row type " + f.get(0));
            }
        }
        group.clearUndoHistory();
        return group;
    }

    private static String row(String... fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(fields[i]));
        }
        return sb.toString();
    }

    static String escape(String field) {
        if (field.contains(",") || field.contains("\"") || field.contains("\n")) {
            return '"' + field.replace("\"", "\"\"") + '"';
        }
        return field;
    }

    /** Splits one CSV line, honouring quoted fields and doubled quotes inside them. */
    static List<String> parseRow(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    inQuotes = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields.add(current.toString());
        return fields;
    }
}
