# DeynBook money upgrade — design

Date: 2026-12-28

## Problem

DeynBook can add and search customers, but it cannot record money. The `entries`
table exists with no DAO and no screen, so every balance is zero and the app has no
reason to be opened twice. This upgrade makes DeynBook a working debt book: entries,
history, totals, reports and debt-risk warnings.

## Scope

In scope:

1. Recording entries (debt, payment, cash sale) and a per-customer ledger
2. A home screen with shop totals and recent activity
3. Period reports (today, 7 days, 30 days, this month)
4. Payment helpers (pay-full, overpayment to credit, shareable receipt text)
5. Debt-risk tools (credit limit, due dates, overdue list, oldest-first aging)
6. A redesign of the whole interface

Out of scope (stays in the README as planned work): server sync, PIN and
fingerprint lock, multi-currency. Amounts are United States dollars with two
decimals, as today.

## Approach

All money rules are pure Kotlin functions in `domain/`, operating on plain data
classes. Room data access objects return rows; they do not calculate. Compose reads
state; it does not calculate. The one exception is the existing balance query,
which already works and stays in SQL.

This is chosen over putting aggregation in SQL because every money rule then has a
test that runs on the Java virtual machine in seconds, with no emulator and no
Robolectric. Keeping a second copy of each aggregate in SQL was rejected: two
sources of truth for the same number is where money bugs hide.

The cost is that debt aging loads one customer's entries into memory. A shop has
hundreds of entries per customer at most, so this is acceptable.

## Data model

`Entry` gains two nullable columns:

- `dueAt: Long?` — when a debt is expected back. Only a debt may carry one.
- `voidedAt: Long?` — when the entry was cancelled. A voided entry keeps its row
  and stays visible in history, but is excluded from every balance and total.

`Customer` gains one column:

- `creditLimitCents: Long` — the point at which new debt raises a warning.
  Zero means no limit, and is the default.

The database version goes from 1 to 2 with a hand-written migration that adds the
three columns. Destructive migration is not used: losing a shopkeeper's book is
worse than any amount of migration code.

## Corrections: undo, then void

An entry can be deleted outright for 60 seconds after it is written. This covers
the mistyped amount noticed immediately, and is offered as an undo action on a
snackbar.

After 60 seconds the row is permanent and can only be voided. Voiding is confirmed
first, records `voidedAt`, and leaves the line in history marked as void. History
can therefore never be rewritten silently: a shopkeeper and a customer looking at
the same ledger always see the same events.

`UndoWindow.canDelete(createdAt, now)` holds this rule and is tested at its
boundary.

## Balance and aging

A balance stays debts minus payments, over non-voided entries only. Payments are
not linked to the debts they pay.

Age of debt is derived instead of stored. `Ledger.age` walks a customer's debts
oldest first and consumes the total of their payments against them. What remains
unconsumed is the outstanding debt, and the oldest unconsumed debt gives the age.
A debt is overdue when it is still unconsumed and its `dueAt` has passed.

This gives overdue detection and an oldest-first view with no third table and no
partial-allocation edge cases, and it is pure logic, so it is fully testable.

## Screens

Navigation is a three-item bottom bar: Home, Customers, Reports.

**Home** shows total owed to the shop and total held in credit, with the number of
people behind each; today's sales, payments and new debt; and the most recent
entries.

**Customers** keeps the existing search and adds sorting by name, highest debt or
oldest debt. Each row shows name, phone and signed balance.

**Customer ledger** opens from a row. It shows the balance, the credit limit if one
is set, an overdue marker, and the full history newest first with voided lines
struck through. Actions: add entry, pay full, share receipt.

A cash sale belongs to no customer, so it is recorded from Home and stored with a
null `customerId`. Debts and payments always belong to a customer and are recorded
from that customer's ledger. The add-entry sheet therefore offers only the types
that make sense where it was opened.

**Add entry** is a bottom sheet: type, amount, note, and a due date for debts. It
warns, but does not block, when a debt would take the customer past the credit
limit — the shopkeeper decides, not the app.

**Reports** picks a period and shows four totals over non-voided entries in it:
sales, payments collected, new debt, and net cash in, which is sales plus payments
collected. The largest debtors are listed underneath.

## Visual design

The interface is a dense, calm ledger rather than a dashboard of cards. Warm
paper-coloured surfaces, hairline rules instead of card edges, right-aligned
amounts with an explicit sign, and tabular figures so digits line up down a column.
Deliberately not black, purple or teal.

| Role | Light | Dark |
| --- | --- | --- |
| Surface | `#FBF9F6` | `#1F1D1A` |
| Raised surface | `#F2EEE8` | `#2A2724` |
| Rule | `#E0D9CE` | `#3C3833` |
| Ink | `#20242B` | `#EDE9E3` |
| Muted ink | `#5C6069` | `#A9A49C` |
| Brand | `#19467B` | `#9DC0EE` |
| Owed to shop | `#A32015` | `#F2A79C` |
| In credit | `#1F6F43` | `#8FCFA8` |

Red and green carry meaning only. Nothing decorative uses them.

## Units

Each unit does one thing, has no Android dependency unless it draws, and can be
read without reading the others.

| Unit | Does | Depends on |
| --- | --- | --- |
| `Money` | Parses and formats cents | nothing |
| `EntryInput` | Validates the add-entry form | `Money` |
| `UndoWindow` | Decides delete versus void | nothing |
| `Ledger` | Balance, outstanding debt, age, overdue | entry rows |
| `Period` | Date ranges for reports | nothing |
| `Report` | Totals and top debtors for a period | `Ledger`, `Period` |
| `CreditLimit` | Compares new debt against the limit | nothing |
| `Receipt` | Builds shareable receipt text | `Money` |
| `EntryDao` | Reads and writes entry rows | Room |
| `EntryRepository` | One place the screens talk to | daos, domain |

## Error handling

Invalid amounts are rejected by `EntryInput` before anything is written. Going over
a credit limit warns and continues. Voiding asks for confirmation. Deleting a
customer who has history is already refused by the foreign key, and the screen
explains why rather than failing silently.

## Testing

Every money rule is written test-first, as plain JUnit on the Java virtual machine:
`MoneyTest`, `EntryInputTest`, `UndoWindowTest`, `LedgerTest`, `PeriodTest`,
`ReportTest`, `CreditLimitTest`, `ReceiptTest`. View model state is tested with
`kotlinx-coroutines-test`.

Cases that must be covered: voided entries excluded from every balance and total;
overpayment turning a balance into credit; payments consumed oldest debt first;
partial consumption of a debt; the 60-second undo boundary; period boundaries at
midnight; a credit limit of zero meaning no limit.

The suite is run with `gradlew.bat testDebugUnitTest` and its output is reported,
not summarised from memory.
