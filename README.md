# DeynBook

An offline-first Android app for small shops to record customers' debts (*deyn*), payments and cash sales.

**Status:** in development. All data in screenshots and tests is made up.

## Done
- Customers: add, search by name or phone, sort by name, highest debt or oldest debt
- Entries: record a debt, a payment or a cash sale, with an optional due date on a debt
- Per-customer ledger with the full history and a running balance
- Corrections: an entry can be deleted for one minute, and only voided after that. A
  voided line stays in the history, marked, and stops counting
- Home screen: total owed, total held in credit, overdue money, today's takings and
  recent activity
- Reports: sales, payments collected, new debt and cash in over today, 7 days, 30 days
  or this month, with the largest debts listed
- Debt risk: a credit limit per customer, a warning before going past it, and overdue
  marks worked out from due dates
- A receipt a shopkeeper can send over any messaging app
- Unit tests for every money rule, including voiding, oldest-first aging, the undo
  window and period boundaries

## Planned
- Background sync to a small API when the network returns
- PIN and fingerprint lock

## Built with
Kotlin, Jetpack Compose, ViewModel, Coroutines and Flow, Room

## Design decisions
- **Balances are calculated, not stored.** A balance is debts minus payments, so it always matches the history.
- **Money is saved as whole cents.** This avoids decimal rounding errors.
- **The phone creates each entry's ID.** The same entry can be sent twice without being saved twice.
- **History is never rewritten.** After one minute an entry can only be voided, and the
  voided line stays visible, so the shopkeeper and the customer always see the same events.
- **Payments are not tied to particular debts.** The age of a debt is worked out by
  spending payments against debts oldest first, which needs no extra table.

## Run it
Open the folder in Android Studio, let Gradle sync, then run the `app` configuration on a phone or emulator with Android 7.0 or later.

Run the unit tests with `./gradlew testDebugUnitTest` (on Windows, `gradlew.bat testDebugUnitTest`).
