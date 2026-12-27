# DeynBook

An offline-first Android app for small shops to record customers' debts (*deyn*), payments and cash sales.

**Status:** in development. All data in screenshots and tests is made up.

## Done
- Customers: add, search by name or phone, and see each balance
- Data saved on the phone with Room, so it works without internet
- Unit tests for money handling and form validation

## Planned
- Record sales, debts and payments, with full customer history
- Background sync to a small API when the network returns
- PIN and fingerprint lock

## Built with
Kotlin, Jetpack Compose, ViewModel, Coroutines and Flow, Room

## Design decisions
- **Balances are calculated, not stored.** A balance is debts minus payments, so it always matches the history.
- **Money is saved as whole cents.** This avoids decimal rounding errors.
- **The phone creates each entry's ID.** The same entry can be sent twice without being saved twice.

## Run it
Open the folder in Android Studio, let Gradle sync, then run the `app` configuration on a phone or emulator with Android 7.0 or later.

Run the unit tests with `./gradlew testDebugUnitTest` (on Windows, `gradlew.bat testDebugUnitTest`).
