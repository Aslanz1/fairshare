# FairShare 💸

[![CI](https://github.com/Aslanz1/fairshare/actions/workflows/ci.yml/badge.svg)](https://github.com/Aslanz1/fairshare/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17%2B-orange)
![Dependencies](https://img.shields.io/badge/runtime%20dependencies-0-brightgreen)

**Split shared expenses fairly, then settle up with the fewest possible transfers.**

You share a flat, go on a trip, or run a student club. People pay for different things, and at the end of the month nobody knows who owes whom. FairShare records every expense and tells you exactly who should pay whom, using as few transfers as possible.

![FairShare demo](docs/demo.png)

## Why I built it

I'm a 2nd-year Computer Engineering student at Ankara Medipol University, and I live with flatmates. Splitting rent, bills and groceries by hand in a group chat always ends with someone confused and a few lira lost to rounding. I wanted a tool that is **exact to the kuruş** and produces the **shortest possible list of payments**.

## Features

- **Three ways to split:** equally (between everyone or some people), exact amounts, or percentages.
- **Exact money:** amounts are stored as whole kuruş in a `long`, never as `double`, so `0.1 + 0.2` is exactly `0.3` and no rounding is lost.
- **Fair rounding:** 100 TL split three ways is 33.34 + 33.33 + 33.33, not 99.99.
- **Minimal settle-up:** for *n* people, at most *n − 1* transfers.
- **Undo** for the last action.
- **Save and load as CSV**, so the file also opens in Excel or Google Sheets.
- **Typo-safe shell:** a bad command shows a clear error and never crashes the session.
- **21 automated tests**, including a randomised property test over 500 generated groups, run by GitHub Actions on Java 17 and 21.

## Run it

Requires Java 17+ and Maven.

```bash
mvn package
java -jar target/fairshare.jar               # interactive mode
java -jar target/fairshare.jar example.txt   # run the example month
```

### Commands

| Command | What it does |
|---|---|
| `member Ali Sara Reza` | Add people to the group |
| `expense "Rent" 15000 Ali` | Ali paid; split equally between everyone |
| `expense "Dinner" 900 Sara split Ali,Sara` | Split equally between some people |
| `expense "Taxi" 300 Ali exact Ali=100,Sara=200` | Exact amounts per person |
| `expense "Groceries" 1000 Sara percent Ali=30,Sara=70` | Percentages (must total 100) |
| `balances` | Who owes and who gets money back |
| `settle` | Fewest transfers to settle everyone |
| `history`, `undo`, `save f.csv`, `load f.csv`, `exit` | |

Amounts accept both `150.50` and the Turkish style `150,50`.

## How it works

### 1. Money without floating-point errors

`double` cannot represent 0.1 exactly, so adding prices produces values like `30.000000000000004`. `Money` is a Java `record` that wraps a `long` number of kuruş. Arithmetic uses `Math.addExact` and similar methods, which throw on overflow instead of silently wrapping around.

### 2. Splitting without losing a kuruş

Every split strategy guarantees **the shares add up to exactly the total**, and `Expense` checks this invariant when it is created.

- **Equal:** divide, then hand out the leftover kuruş one at a time.
- **Percent:** the **largest-remainder method**, the same idea used to allocate parliamentary seats. Each person gets the rounded-down share, and the spare kuruş go to whoever lost the most in rounding.

`SplitStrategy` is a **sealed interface** with three `record` implementations, so the compiler knows every possible kind of split.

### 3. Settling up in at most n − 1 transfers

First, each person's **net balance** is computed: what they paid minus what they owe. Balances always sum to zero. Then a greedy algorithm repeats one step:

> Match the person who is **owed the most** with the person who **owes the most**, and transfer the smaller of the two amounts.

Each step brings at least one person to zero, so there are never more than *n − 1* transfers. Two **priority queues** (max-heaps) make each step O(log n).

| | Naive (everyone pays back per expense) | FairShare |
|---|---|---|
| Transfers for *n* people | up to n(n−1)/2 | **at most n − 1** |
| Time | | **O(n log n)** |

*Why not the exact minimum?* Finding the true minimum number of transfers is **NP-hard**, because it contains the subset-sum problem. The greedy approach is fast, provably bounded, and optimal in most real cases.

### 4. Undo with the Command pattern

Every change pushes its own "reverse" action onto a stack, and `undo` pops and runs it.

## Project structure

```
src/main/java/com/amirmahdi/fairshare/
├── Main.java               Entry point (interactive or script file)
├── Shell.java              Command parsing and output; reads from any Reader, so it is testable
├── Group.java              Members, expenses, balances, undo stack
├── Expense.java            Immutable record that enforces "shares == amount"
├── Money.java              Exact money in kuruş
├── SplitStrategy.java      Sealed interface: Equal, Exact, Percent
├── SettlementPlanner.java  Greedy settle-up with two heaps
└── CsvStore.java           RFC 4180 CSV save/load (handles commas and quotes in descriptions)
```

## Testing

```bash
mvn test
```

- **Unit tests** for money parsing, every split type, and rounding edge cases.
- **Property-based test:** 500 random groups of 2 to 13 people. For each one it checks that the transfers settle everyone to exactly zero, in at most *n − 1* transfers.
- **Round-trip test:** save, then load, gives an identical group, including Turkish names (Ayşe, Çağrı) and descriptions containing commas and quotes.
- **End-to-end shell test:** runs a full session, including invalid commands, and checks the output.

## Roadmap

- Multiple currencies with exchange rates (TRY / EUR / USD)
- A REST API and a small web UI
- Recurring expenses (monthly rent and bills)

---

Made by **Amirmahdi Zareei**, Computer Engineering, Ankara Medipol University.
