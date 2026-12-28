# DeynBook Money Upgrade Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Turn DeynBook from a customer list into a working debt book: record debts, payments and cash sales, show per-customer history and shop totals, warn about debt risk, and redesign the interface as a dense warm-paper ledger.

**Architecture:** Every money rule is a pure Kotlin function in `com.deynbook.app.domain`, operating on plain data classes with no Android or Room imports, so it can be unit tested on the Java virtual machine. Room data access objects return rows and do not calculate, except the existing balance query which already works. Compose reads state and does not calculate.

**Tech Stack:** Kotlin 2.2.20, Jetpack Compose (BOM 2025.12.01), Material 3, Room 2.8.4 with KSP, Coroutines 1.10.2, JUnit 4, `kotlinx-coroutines-test`, `java.time` through core library desugaring.

## Global Constraints

- Amounts are United States dollars, stored as whole cents in a `Long`. Never a `Double`.
- Money rules live in `domain/` and import nothing from `androidx`, `android` or `com.deynbook.app.data`.
- Colours: never black, purple or teal. Use only the palette in Task 9.
- Red and green carry money meaning only (owed, in credit). Nothing decorative uses them.
- A voided entry keeps its row and stays visible in history, and is excluded from every balance and every total.
- An entry may be deleted outright only within 60000 milliseconds of `createdAt`. After that it can only be voided.
- A credit limit of `0` means no limit.
- Database migrations are hand written. `fallbackToDestructiveMigration` is never used.
- `minSdk` stays 24. Any `java.time` use requires core library desugaring, added in Task 5.
- Every task ends with `gradlew.bat testDebugUnitTest` passing, and a commit whose message is ordinary prose with no tool attribution and no co-author trailer.
- All user-facing text goes in `app/src/main/res/values/strings.xml`. No hardcoded strings in composables.

## File structure

| File | Responsibility |
| --- | --- |
| `domain/Money.kt` | Parse and format cents |
| `domain/LedgerEntry.kt` | The plain shape of one book line, plus `EntryType` |
| `domain/Ledger.kt` | Balance, outstanding debt, age, overdue |
| `domain/EntryInput.kt` | Validate the add-entry sheet |
| `domain/UndoWindow.kt` | Delete versus void |
| `domain/CreditLimit.kt` | Room left before the limit |
| `domain/Period.kt` | Report date ranges |
| `domain/Report.kt` | Period totals |
| `domain/Receipt.kt` | Shareable receipt text |
| `data/Entry.kt` | Room entity, now with `dueAt` and `voidedAt` |
| `data/Customer.kt` | Room entity, now with `creditLimitCents` |
| `data/EntryDao.kt` | Entry reads and writes |
| `data/CustomerDao.kt` | Customer reads and writes, sorting |
| `data/DeynDatabase.kt` | Version 2 and the migration |
| `data/LedgerRepository.kt` | The one place screens talk to |
| `ui/theme/Theme.kt` | Palette and typography |
| `ui/common/MoneyText.kt` | Amount text with tabular figures |
| `ui/common/Ledger.kt` | Shared rows, rules, section headers, empty states |
| `ui/DeynBookApp.kt` | Navigation shell and bottom bar |
| `ui/home/*` | Home screen and its view model |
| `ui/customers/*` | Customer list and its view model |
| `ui/ledger/*` | One customer's ledger, add-entry sheet, void flow |
| `ui/reports/*` | Period report screen and its view model |

---

### Task 1: Signed money formatting

**Files:**
- Modify: `app/src/main/java/com/deynbook/app/domain/Money.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/MoneyTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces: `Money.formatSigned(cents: Long): String` returning `"+$40.00"`, `"-$25.00"` or `"$0.00"`.

- [ ] **Step 1: Write the failing test**

Append inside `MoneyTest`:

```kotlin
    @Test
    fun `signed amounts always show their direction`() {
        assertEquals("+$40.00", Money.formatSigned(4_000))
        assertEquals("-$25.00", Money.formatSigned(-2_500))
        assertEquals("$0.00", Money.formatSigned(0))
        assertEquals("+$1,250.50", Money.formatSigned(125_050))
    }
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.MoneyTest"`
Expected: FAIL, unresolved reference `formatSigned`.

- [ ] **Step 3: Write the smallest implementation**

Add to `Money`:

```kotlin
    /** Like [format], but a positive amount keeps a plus sign: 4000 becomes "+$40.00". */
    fun formatSigned(cents: Long): String =
        if (cents > 0) "+" + format(cents) else format(cents)
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.MoneyTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain/Money.kt app/src/test/java/com/deynbook/app/domain/MoneyTest.kt
git commit -m "Show the direction of an amount when formatting"
```

---

### Task 2: Ledger model, balance and debt aging

The heart of the upgrade. `EntryType` moves out of `data/` into `domain/` so the money
rules own it, and `LedgerEntry` becomes the plain shape every rule reads.

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/LedgerEntry.kt`
- Create: `app/src/main/java/com/deynbook/app/domain/Ledger.kt`
- Modify: `app/src/main/java/com/deynbook/app/data/Entry.kt` (remove the local `EntryType`, import the domain one)
- Test: `app/src/test/java/com/deynbook/app/domain/LedgerTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `enum class EntryType { SALE, DEBT, PAYMENT }` in `com.deynbook.app.domain`
  - `data class LedgerEntry(id: String, type: EntryType, amountCents: Long, createdAt: Long, dueAt: Long? = null, voidedAt: Long? = null)` with `val isVoided: Boolean`
  - `data class OutstandingDebt(entry: LedgerEntry, remainingCents: Long)`
  - `Ledger.balanceCents(entries: List<LedgerEntry>): Long`
  - `Ledger.outstandingDebts(entries: List<LedgerEntry>): List<OutstandingDebt>`
  - `Ledger.oldestUnpaidAt(entries: List<LedgerEntry>): Long?`
  - `Ledger.overdueCents(entries: List<LedgerEntry>, now: Long): Long`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/domain/LedgerTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerTest {

    private var clock = 1_000L

    /** Each call moves the clock on, so entries are created in the order written. */
    private fun entry(
        type: EntryType,
        cents: Long,
        dueAt: Long? = null,
        voidedAt: Long? = null,
    ) = LedgerEntry(
        id = "e" + clock,
        type = type,
        amountCents = cents,
        createdAt = clock++,
        dueAt = dueAt,
        voidedAt = voidedAt,
    )

    @Test
    fun `a balance is debts minus payments`() {
        val entries = listOf(
            entry(EntryType.DEBT, 5_000),
            entry(EntryType.PAYMENT, 2_000),
        )
        assertEquals(3_000L, Ledger.balanceCents(entries))
    }

    @Test
    fun `a cash sale does not change what a customer owes`() {
        assertEquals(0L, Ledger.balanceCents(listOf(entry(EntryType.SALE, 1_250))))
    }

    @Test
    fun `a voided entry is left out of the balance`() {
        val entries = listOf(
            entry(EntryType.DEBT, 5_000),
            entry(EntryType.DEBT, 9_900, voidedAt = 2_000L),
        )
        assertEquals(5_000L, Ledger.balanceCents(entries))
    }

    @Test
    fun `paying more than is owed leaves the customer in credit`() {
        val entries = listOf(
            entry(EntryType.DEBT, 1_000),
            entry(EntryType.PAYMENT, 1_500),
        )
        assertEquals(-500L, Ledger.balanceCents(entries))
    }

    @Test
    fun `payments are counted against the oldest debt first`() {
        val first = entry(EntryType.DEBT, 1_000)
        val second = entry(EntryType.DEBT, 3_000)
        val outstanding = Ledger.outstandingDebts(
            listOf(first, second, entry(EntryType.PAYMENT, 1_000)),
        )
        assertEquals(1, outstanding.size)
        assertEquals(second.id, outstanding.single().entry.id)
        assertEquals(3_000L, outstanding.single().remainingCents)
    }

    @Test
    fun `a payment can cover part of a debt`() {
        val debt = entry(EntryType.DEBT, 3_000)
        val outstanding = Ledger.outstandingDebts(listOf(debt, entry(EntryType.PAYMENT, 1_200)))
        assertEquals(debt.id, outstanding.single().entry.id)
        assertEquals(1_800L, outstanding.single().remainingCents)
    }

    @Test
    fun `nothing is outstanding once every debt is paid`() {
        val entries = listOf(
            entry(EntryType.DEBT, 1_000),
            entry(EntryType.DEBT, 2_000),
            entry(EntryType.PAYMENT, 3_000),
        )
        assertEquals(emptyList<OutstandingDebt>(), Ledger.outstandingDebts(entries))
        assertNull(Ledger.oldestUnpaidAt(entries))
    }

    @Test
    fun `the oldest unpaid debt gives the age of the balance`() {
        val old = entry(EntryType.DEBT, 1_000)
        val entries = listOf(old, entry(EntryType.DEBT, 2_000))
        assertEquals(old.createdAt, Ledger.oldestUnpaidAt(entries))
    }

    @Test
    fun `a debt is overdue only after its due date has passed`() {
        val entries = listOf(entry(EntryType.DEBT, 4_000, dueAt = 10_000L))
        assertEquals(0L, Ledger.overdueCents(entries, now = 9_999L))
        assertEquals(4_000L, Ledger.overdueCents(entries, now = 10_001L))
    }

    @Test
    fun `a debt with no due date is never overdue`() {
        val entries = listOf(entry(EntryType.DEBT, 4_000))
        assertEquals(0L, Ledger.overdueCents(entries, now = Long.MAX_VALUE))
    }

    @Test
    fun `a paid debt stops being overdue`() {
        val entries = listOf(
            entry(EntryType.DEBT, 4_000, dueAt = 10_000L),
            entry(EntryType.PAYMENT, 4_000),
        )
        assertEquals(0L, Ledger.overdueCents(entries, now = 99_999L))
    }

    @Test
    fun `a voided payment stops covering a debt`() {
        val entries = listOf(
            entry(EntryType.DEBT, 4_000),
            entry(EntryType.PAYMENT, 4_000, voidedAt = 50_000L),
        )
        assertEquals(4_000L, Ledger.balanceCents(entries))
        assertEquals(4_000L, Ledger.outstandingDebts(entries).single().remainingCents)
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.LedgerTest"`
Expected: FAIL, unresolved references `LedgerEntry` and `Ledger`.

- [ ] **Step 3: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/LedgerEntry.kt`:

```kotlin
package com.deynbook.app.domain

/** A cash sale, a debt taken on, or a payment made. */
enum class EntryType { SALE, DEBT, PAYMENT }

/**
 * One line of the book as the money rules see it, with no Room or Android types,
 * so every rule can be tested on its own.
 */
data class LedgerEntry(
    val id: String,
    val type: EntryType,
    val amountCents: Long,
    val createdAt: Long,
    val dueAt: Long? = null,
    val voidedAt: Long? = null,
) {
    /** A voided line stays in the history but counts for nothing. */
    val isVoided: Boolean get() = voidedAt != null
}

/** A debt, and the part of it that payments have not covered yet. */
data class OutstandingDebt(
    val entry: LedgerEntry,
    val remainingCents: Long,
)
```

Create `app/src/main/java/com/deynbook/app/domain/Ledger.kt`:

```kotlin
package com.deynbook.app.domain

/**
 * What a customer owes, and how old that debt is.
 *
 * Payments are not tied to the debts they pay. The age of a debt is worked out
 * instead by spending the payments against the debts oldest first, which needs no
 * extra table and keeps the whole rule in one testable place.
 */
object Ledger {

    fun balanceCents(entries: List<LedgerEntry>): Long =
        entries.filterNot { it.isVoided }.sumOf { entry ->
            when (entry.type) {
                EntryType.DEBT -> entry.amountCents
                EntryType.PAYMENT -> -entry.amountCents
                EntryType.SALE -> 0L
            }
        }

    /** The debts still not covered, oldest first. */
    fun outstandingDebts(entries: List<LedgerEntry>): List<OutstandingDebt> {
        val live = entries.filterNot { it.isVoided }
        var paidSoFar = live.filter { it.type == EntryType.PAYMENT }.sumOf { it.amountCents }

        return live.filter { it.type == EntryType.DEBT }
            // The id breaks ties, so two debts in the same millisecond keep a fixed order.
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
            .mapNotNull { debt ->
                val covered = minOf(paidSoFar, debt.amountCents)
                paidSoFar -= covered
                val remaining = debt.amountCents - covered
                if (remaining > 0) OutstandingDebt(debt, remaining) else null
            }
    }

    /** When the oldest debt still owed was taken on, or null when nothing is owed. */
    fun oldestUnpaidAt(entries: List<LedgerEntry>): Long? =
        outstandingDebts(entries).firstOrNull()?.entry?.createdAt

    /** How much is owed past its due date. */
    fun overdueCents(entries: List<LedgerEntry>, now: Long): Long =
        outstandingDebts(entries)
            .filter { outstanding -> outstanding.entry.dueAt?.let { it < now } == true }
            .sumOf { it.remainingCents }
}
```

Then edit `app/src/main/java/com/deynbook/app/data/Entry.kt`: delete its
`enum class EntryType { SALE, DEBT, PAYMENT }` declaration and add
`import com.deynbook.app.domain.EntryType`. Room keeps storing the enum by name, so
the stored values do not change.

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.LedgerTest"`
Expected: PASS, 12 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain app/src/main/java/com/deynbook/app/data/Entry.kt app/src/test/java/com/deynbook/app/domain/LedgerTest.kt
git commit -m "Work out balances and the age of a debt"
```

---

### Task 3: Add-entry validation

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/EntryInput.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/EntryInputTest.kt`

**Interfaces:**
- Consumes: `Money.parseToCents` from Task 1, `EntryType` from Task 2.
- Produces:
  - `enum class EntryInputError { AMOUNT_INVALID, NOTE_TOO_LONG, DUE_DATE_NOT_ALLOWED, DUE_DATE_IN_PAST }`
  - `EntryInput.MAX_NOTE_LENGTH: Int` (80)
  - `EntryInput.validate(type: EntryType, amountText: String, note: String, dueAt: Long?, now: Long): EntryInputError?`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/domain/EntryInputTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryInputTest {

    private val now = 1_000_000L

    @Test
    fun `a good debt is accepted`() {
        assertNull(EntryInput.validate(EntryType.DEBT, "12.50", "Rice", now + 1, now))
    }

    @Test
    fun `an amount is required and must be above zero`() {
        listOf("", "   ", "0", "abc", "-5", "1.234").forEach { text ->
            assertEquals(
                "Should reject '" + text + "'",
                EntryInputError.AMOUNT_INVALID,
                EntryInput.validate(EntryType.PAYMENT, text, "", null, now),
            )
        }
    }

    @Test
    fun `a note is optional but cannot run on`() {
        assertNull(EntryInput.validate(EntryType.SALE, "5", "", null, now))
        assertNull(EntryInput.validate(EntryType.SALE, "5", "x".repeat(80), null, now))
        assertEquals(
            EntryInputError.NOTE_TOO_LONG,
            EntryInput.validate(EntryType.SALE, "5", "x".repeat(81), null, now),
        )
    }

    @Test
    fun `only a debt can have a due date`() {
        assertEquals(
            EntryInputError.DUE_DATE_NOT_ALLOWED,
            EntryInput.validate(EntryType.PAYMENT, "5", "", now + 1, now),
        )
        assertEquals(
            EntryInputError.DUE_DATE_NOT_ALLOWED,
            EntryInput.validate(EntryType.SALE, "5", "", now + 1, now),
        )
    }

    @Test
    fun `a due date cannot already have passed`() {
        assertEquals(
            EntryInputError.DUE_DATE_IN_PAST,
            EntryInput.validate(EntryType.DEBT, "5", "", now - 1, now),
        )
    }

    @Test
    fun `a debt without a due date is fine`() {
        assertNull(EntryInput.validate(EntryType.DEBT, "5", "", null, now))
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.EntryInputTest"`
Expected: FAIL, unresolved reference `EntryInput`.

- [ ] **Step 3: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/EntryInput.kt`:

```kotlin
package com.deynbook.app.domain

enum class EntryInputError { AMOUNT_INVALID, NOTE_TOO_LONG, DUE_DATE_NOT_ALLOWED, DUE_DATE_IN_PAST }

/** Rules for the add-entry sheet, checked before anything is written down. */
object EntryInput {

    const val MAX_NOTE_LENGTH = 80

    fun validate(
        type: EntryType,
        amountText: String,
        note: String,
        dueAt: Long?,
        now: Long,
    ): EntryInputError? = when {
        Money.parseToCents(amountText) == null -> EntryInputError.AMOUNT_INVALID
        note.trim().length > MAX_NOTE_LENGTH -> EntryInputError.NOTE_TOO_LONG
        dueAt != null && type != EntryType.DEBT -> EntryInputError.DUE_DATE_NOT_ALLOWED
        dueAt != null && dueAt < now -> EntryInputError.DUE_DATE_IN_PAST
        else -> null
    }
}
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.EntryInputTest"`
Expected: PASS, 6 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain/EntryInput.kt app/src/test/java/com/deynbook/app/domain/EntryInputTest.kt
git commit -m "Check an entry before it is written down"
```

---

### Task 4: The undo window and the credit limit

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/UndoWindow.kt`
- Create: `app/src/main/java/com/deynbook/app/domain/CreditLimit.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/UndoWindowTest.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/CreditLimitTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `UndoWindow.MILLIS: Long` (60000) and `UndoWindow.canDelete(createdAt: Long, now: Long): Boolean`
  - `CreditLimit.wouldExceed(balanceCents: Long, newDebtCents: Long, limitCents: Long): Boolean`
  - `CreditLimit.remainingCents(balanceCents: Long, limitCents: Long): Long?`, null when there is no limit

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/java/com/deynbook/app/domain/UndoWindowTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UndoWindowTest {

    @Test
    fun `a fresh mistake can be deleted outright`() {
        assertTrue(UndoWindow.canDelete(createdAt = 0, now = 0))
        assertTrue(UndoWindow.canDelete(createdAt = 0, now = 59_999))
    }

    @Test
    fun `after a minute the line is permanent and can only be voided`() {
        assertFalse(UndoWindow.canDelete(createdAt = 0, now = UndoWindow.MILLIS))
        assertFalse(UndoWindow.canDelete(createdAt = 0, now = 60_001))
    }

    @Test
    fun `a clock that has gone backwards does not reopen the window`() {
        assertFalse(UndoWindow.canDelete(createdAt = 10_000, now = 9_000))
    }
}
```

Create `app/src/test/java/com/deynbook/app/domain/CreditLimitTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CreditLimitTest {

    @Test
    fun `a limit of zero means there is no limit`() {
        assertFalse(
            CreditLimit.wouldExceed(balanceCents = 900_000, newDebtCents = 900_000, limitCents = 0),
        )
        assertNull(CreditLimit.remainingCents(balanceCents = 900_000, limitCents = 0))
    }

    @Test
    fun `new debt up to the limit is allowed`() {
        assertFalse(
            CreditLimit.wouldExceed(balanceCents = 4_000, newDebtCents = 1_000, limitCents = 5_000),
        )
    }

    @Test
    fun `new debt past the limit is flagged`() {
        assertTrue(
            CreditLimit.wouldExceed(balanceCents = 4_000, newDebtCents = 1_001, limitCents = 5_000),
        )
    }

    @Test
    fun `credit on the account widens the room left`() {
        assertEquals(6_000L, CreditLimit.remainingCents(balanceCents = -1_000, limitCents = 5_000))
    }

    @Test
    fun `nothing is left once the limit is reached`() {
        assertEquals(0L, CreditLimit.remainingCents(balanceCents = 7_000, limitCents = 5_000))
    }
}
```

- [ ] **Step 2: Run the tests and watch them fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.UndoWindowTest" --tests "com.deynbook.app.domain.CreditLimitTest"`
Expected: FAIL, unresolved references `UndoWindow` and `CreditLimit`.

- [ ] **Step 3: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/UndoWindow.kt`:

```kotlin
package com.deynbook.app.domain

/**
 * How long a freshly written entry can still be taken back.
 *
 * Inside the window a mistyped amount is simply deleted. Outside it the line is
 * permanent and can only be voided, so the history always shows what happened.
 */
object UndoWindow {

    const val MILLIS = 60_000L

    fun canDelete(createdAt: Long, now: Long): Boolean = (now - createdAt) in 0 until MILLIS
}
```

Create `app/src/main/java/com/deynbook/app/domain/CreditLimit.kt`:

```kotlin
package com.deynbook.app.domain

/** How much more a customer may owe. A limit of zero means no limit at all. */
object CreditLimit {

    fun wouldExceed(balanceCents: Long, newDebtCents: Long, limitCents: Long): Boolean =
        limitCents > 0 && balanceCents + newDebtCents > limitCents

    /** The room left before the limit, or null when the customer has no limit. */
    fun remainingCents(balanceCents: Long, limitCents: Long): Long? =
        if (limitCents <= 0) null else (limitCents - balanceCents).coerceAtLeast(0)
}
```

- [ ] **Step 4: Run the tests and watch them pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.UndoWindowTest" --tests "com.deynbook.app.domain.CreditLimitTest"`
Expected: PASS, 8 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain app/src/test/java/com/deynbook/app/domain
git commit -m "Add the undo window and the credit limit rule"
```

---

### Task 5: Report periods

`java.time` is used so date arithmetic is testable with a fixed zone. On `minSdk 24`
that needs core library desugaring, which this task switches on.

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Create: `app/src/main/java/com/deynbook/app/domain/Period.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/PeriodTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - `enum class ReportPeriod { TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_MONTH }`
  - `data class DateRange(startMillis: Long, endMillis: Long)` with `operator fun contains(millis: Long): Boolean`, start included and end excluded
  - `Period.range(period: ReportPeriod, now: Long, zone: ZoneId): DateRange`

- [ ] **Step 1: Switch on core library desugaring**

In `gradle/libs.versions.toml`, add to `[versions]`:

```toml
desugar = "2.1.5"
```

and to `[libraries]`:

```toml
desugar-jdk-libs = { module = "com.android.tools:desugar_jdk_libs", version.ref = "desugar" }
```

In `app/build.gradle.kts`, inside `compileOptions`:

```kotlin
        isCoreLibraryDesugaringEnabled = true
```

and in `dependencies`:

```kotlin
    // java.time on Android 7, which is the lowest version this app supports.
    coreLibraryDesugaring(libs.desugar.jdk.libs)
```

- [ ] **Step 2: Write the failing test**

Create `app/src/test/java/com/deynbook/app/domain/PeriodTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class PeriodTest {

    // A zone with no daylight saving, so the test says what it means.
    private val zone = ZoneId.of("Africa/Mogadishu")

    /** Half past midnight: close enough to the boundary to catch an off-by-one day. */
    private val now = ZonedDateTime.of(2026, 12, 28, 0, 30, 0, 0, zone)
        .toInstant().toEpochMilli()

    private fun dateAt(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    private fun startsAtMidnight(millis: Long) {
        val time = Instant.ofEpochMilli(millis).atZone(zone).toLocalTime()
        assertEquals("Should start at midnight", 0, time.hour)
        assertEquals(0, time.minute)
        assertEquals(0, time.second)
        assertEquals(0, time.nano)
    }

    @Test
    fun `today starts at local midnight and ends at the next one`() {
        val range = Period.range(ReportPeriod.TODAY, now, zone)
        startsAtMidnight(range.startMillis)
        startsAtMidnight(range.endMillis)
        assertEquals(LocalDate.of(2026, 12, 28), dateAt(range.startMillis))
        assertEquals(LocalDate.of(2026, 12, 29), dateAt(range.endMillis))
    }

    @Test
    fun `seven days means today and the six before it`() {
        val range = Period.range(ReportPeriod.LAST_7_DAYS, now, zone)
        assertEquals(LocalDate.of(2026, 12, 22), dateAt(range.startMillis))
        assertEquals(LocalDate.of(2026, 12, 29), dateAt(range.endMillis))
    }

    @Test
    fun `thirty days means today and the twenty nine before it`() {
        val range = Period.range(ReportPeriod.LAST_30_DAYS, now, zone)
        assertEquals(LocalDate.of(2026, 11, 29), dateAt(range.startMillis))
    }

    @Test
    fun `this month starts on the first`() {
        val range = Period.range(ReportPeriod.THIS_MONTH, now, zone)
        assertEquals(LocalDate.of(2026, 12, 1), dateAt(range.startMillis))
        startsAtMidnight(range.startMillis)
    }

    @Test
    fun `a range includes its start and excludes its end`() {
        val range = Period.range(ReportPeriod.TODAY, now, zone)
        assertTrue(range.startMillis in range)
        assertTrue(now in range)
        assertFalse(range.endMillis in range)
        assertFalse(range.startMillis - 1 in range)
    }
}
```

- [ ] **Step 3: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.PeriodTest"`
Expected: FAIL, unresolved reference `Period`.

- [ ] **Step 4: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/Period.kt`:

```kotlin
package com.deynbook.app.domain

import java.time.Instant
import java.time.ZoneId

enum class ReportPeriod { TODAY, LAST_7_DAYS, LAST_30_DAYS, THIS_MONTH }

/** A stretch of time. The start is included and the end is not. */
data class DateRange(val startMillis: Long, val endMillis: Long) {
    operator fun contains(millis: Long): Boolean = millis >= startMillis && millis < endMillis
}

/**
 * Turns a named period into a stretch of time in the shop's own zone, so "today"
 * means the shopkeeper's today and not the one in London.
 */
object Period {

    fun range(period: ReportPeriod, now: Long, zone: ZoneId): DateRange {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val firstDay = when (period) {
            ReportPeriod.TODAY -> today
            ReportPeriod.LAST_7_DAYS -> today.minusDays(6)
            ReportPeriod.LAST_30_DAYS -> today.minusDays(29)
            ReportPeriod.THIS_MONTH -> today.withDayOfMonth(1)
        }
        return DateRange(
            startMillis = firstDay.atStartOfDay(zone).toInstant().toEpochMilli(),
            endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }
}
```

- [ ] **Step 5: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.PeriodTest"`
Expected: PASS, 5 tests.

- [ ] **Step 6: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/deynbook/app/domain/Period.kt app/src/test/java/com/deynbook/app/domain/PeriodTest.kt
git commit -m "Work out the date ranges a report can cover"
```

---

### Task 6: Period totals

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/Report.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/ReportTest.kt`

**Interfaces:**
- Consumes: `LedgerEntry`, `EntryType` from Task 2, `DateRange` from Task 5.
- Produces:
  - `data class PeriodTotals(salesCents: Long, paymentsCents: Long, newDebtCents: Long)` with `val netCashInCents: Long`
  - `Report.totals(entries: List<LedgerEntry>, range: DateRange): PeriodTotals`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/domain/ReportTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportTest {

    private val range = DateRange(startMillis = 100, endMillis = 200)

    private fun entry(type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        LedgerEntry("e" + at + type.name, type, cents, at, null, voidedAt)

    @Test
    fun `each kind of entry is counted on its own line`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 100),
                entry(EntryType.SALE, 500, 150),
                entry(EntryType.PAYMENT, 2_000, 150),
                entry(EntryType.DEBT, 3_000, 199),
            ),
            range,
        )
        assertEquals(1_500L, totals.salesCents)
        assertEquals(2_000L, totals.paymentsCents)
        assertEquals(3_000L, totals.newDebtCents)
    }

    @Test
    fun `cash in is what the shop actually took`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 100),
                entry(EntryType.PAYMENT, 2_000, 100),
                entry(EntryType.DEBT, 9_000, 100),
            ),
            range,
        )
        assertEquals(3_000L, totals.netCashInCents)
    }

    @Test
    fun `entries outside the period are ignored`() {
        val totals = Report.totals(
            listOf(
                entry(EntryType.SALE, 1_000, 99),
                entry(EntryType.SALE, 1_000, 200),
                entry(EntryType.SALE, 700, 100),
            ),
            range,
        )
        assertEquals(700L, totals.salesCents)
    }

    @Test
    fun `voided entries are ignored`() {
        val totals = Report.totals(
            listOf(entry(EntryType.SALE, 1_000, 100, voidedAt = 150)),
            range,
        )
        assertEquals(0L, totals.salesCents)
    }

    @Test
    fun `an empty book reports zero and not an error`() {
        val totals = Report.totals(emptyList(), range)
        assertEquals(0L, totals.salesCents)
        assertEquals(0L, totals.paymentsCents)
        assertEquals(0L, totals.newDebtCents)
        assertEquals(0L, totals.netCashInCents)
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.ReportTest"`
Expected: FAIL, unresolved reference `Report`.

- [ ] **Step 3: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/Report.kt`:

```kotlin
package com.deynbook.app.domain

/** What happened over one period. */
data class PeriodTotals(
    val salesCents: Long,
    val paymentsCents: Long,
    val newDebtCents: Long,
) {
    /** The money that actually came into the till: sales plus payments collected. */
    val netCashInCents: Long get() = salesCents + paymentsCents
}

object Report {

    fun totals(entries: List<LedgerEntry>, range: DateRange): PeriodTotals {
        val counted = entries.filterNot { it.isVoided }.filter { it.createdAt in range }
        fun sumOf(type: EntryType) =
            counted.filter { it.type == type }.sumOf { it.amountCents }

        return PeriodTotals(
            salesCents = sumOf(EntryType.SALE),
            paymentsCents = sumOf(EntryType.PAYMENT),
            newDebtCents = sumOf(EntryType.DEBT),
        )
    }
}
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.ReportTest"`
Expected: PASS, 5 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain/Report.kt app/src/test/java/com/deynbook/app/domain/ReportTest.kt
git commit -m "Add up what a period took in"
```

---

### Task 7: Receipt text

The receipt is text a shopkeeper can send over a messaging app. The wording comes in
from string resources through `ReceiptLabels`, so the rule stays pure and the app
stays translatable.

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/Receipt.kt`
- Test: `app/src/test/java/com/deynbook/app/domain/ReceiptTest.kt`

**Interfaces:**
- Consumes: `Money`, `Ledger`, `LedgerEntry`, `EntryType`.
- Produces:
  - `data class ReceiptLabels(sale: String, debt: String, payment: String, owes: String, inCredit: String, settled: String, voided: String)`
  - `Receipt.text(shopName: String, customerName: String, entries: List<LedgerEntry>, labels: ReceiptLabels, formatDate: (Long) -> String, maxLines: Int = 10): String`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/domain/ReceiptTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptTest {

    private val labels = ReceiptLabels(
        sale = "Sale",
        debt = "Debt",
        payment = "Payment",
        owes = "Owes",
        inCredit = "In credit",
        settled = "Settled",
        voided = "void",
    )

    private fun entry(type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        LedgerEntry("e" + at, type, cents, at, null, voidedAt)

    private fun receipt(entries: List<LedgerEntry>) = Receipt.text(
        shopName = "DeynBook",
        customerName = "Test Customer",
        entries = entries,
        labels = labels,
        formatDate = { "day " + it },
    )

    @Test
    fun `it names the shop and the customer`() {
        val lines = receipt(listOf(entry(EntryType.DEBT, 4_000, 1))).lines()
        assertEquals("DeynBook", lines[0])
        assertEquals("Test Customer", lines[1])
    }

    @Test
    fun `each line carries a date a kind and a signed amount`() {
        val text = receipt(listOf(entry(EntryType.DEBT, 4_000, 1)))
        assertTrue(text, text.contains("day 1  Debt  +$40.00"))
    }

    @Test
    fun `a payment reads as money coming in`() {
        val text = receipt(listOf(entry(EntryType.PAYMENT, 2_500, 1)))
        assertTrue(text, text.contains("day 1  Payment  -$25.00"))
    }

    @Test
    fun `newest lines come first`() {
        val text = receipt(
            listOf(entry(EntryType.DEBT, 1_000, 1), entry(EntryType.PAYMENT, 500, 2)),
        )
        assertTrue(text.indexOf("Payment") < text.indexOf("Debt"))
    }

    @Test
    fun `a voided line is shown as void and left out of the balance`() {
        val text = receipt(
            listOf(
                entry(EntryType.DEBT, 4_000, 1),
                entry(EntryType.DEBT, 9_900, 2, voidedAt = 3),
            ),
        )
        assertTrue(text, text.contains("(void)"))
        assertTrue(text, text.contains("Owes $40.00"))
        assertFalse(text, text.contains("Owes $139.00"))
    }

    @Test
    fun `the last line states where the account stands`() {
        assertTrue(receipt(listOf(entry(EntryType.DEBT, 4_000, 1))).endsWith("Owes $40.00"))
        assertTrue(
            receipt(listOf(entry(EntryType.PAYMENT, 4_000, 1))).endsWith("In credit $40.00"),
        )
        assertTrue(
            receipt(
                listOf(entry(EntryType.DEBT, 1_000, 1), entry(EntryType.PAYMENT, 1_000, 2)),
            ).endsWith("Settled"),
        )
    }

    @Test
    fun `a long history is cut to the most recent lines`() {
        val many = (1L..30L).map { entry(EntryType.DEBT, 100, it) }
        val text = Receipt.text(
            shopName = "DeynBook",
            customerName = "Test Customer",
            entries = many,
            labels = labels,
            formatDate = { "day " + it },
            maxLines = 3,
        )
        assertEquals(3, text.lines().count { it.contains("Debt") })
        assertTrue(text, text.contains("day 30"))
        assertFalse(text, text.contains("day 27"))
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.ReceiptTest"`
Expected: FAIL, unresolved reference `Receipt`.

- [ ] **Step 3: Write the smallest implementation**

Create `app/src/main/java/com/deynbook/app/domain/Receipt.kt`:

```kotlin
package com.deynbook.app.domain

/** The wording of a receipt, handed in from string resources so this stays translatable. */
data class ReceiptLabels(
    val sale: String,
    val debt: String,
    val payment: String,
    val owes: String,
    val inCredit: String,
    val settled: String,
    val voided: String,
)

/** Builds the plain text a shopkeeper can send to a customer. */
object Receipt {

    fun text(
        shopName: String,
        customerName: String,
        entries: List<LedgerEntry>,
        labels: ReceiptLabels,
        formatDate: (Long) -> String,
        maxLines: Int = 10,
    ): String {
        val recent = entries
            .sortedWith(compareByDescending<LedgerEntry> { it.createdAt }.thenByDescending { it.id })
            .take(maxLines)

        val body = recent.map { entry ->
            val kind = when (entry.type) {
                EntryType.SALE -> labels.sale
                EntryType.DEBT -> labels.debt
                EntryType.PAYMENT -> labels.payment
            }
            val signed = Money.formatSigned(
                when (entry.type) {
                    EntryType.PAYMENT -> -entry.amountCents
                    else -> entry.amountCents
                },
            )
            val line = formatDate(entry.createdAt) + "  " + kind + "  " + signed
            if (entry.isVoided) line + "  (" + labels.voided + ")" else line
        }

        val balance = Ledger.balanceCents(entries)
        val standing = when {
            balance > 0 -> labels.owes + " " + Money.format(balance)
            balance < 0 -> labels.inCredit + " " + Money.format(-balance)
            else -> labels.settled
        }

        return (listOf(shopName, customerName, "") + body + listOf("", standing))
            .joinToString("\n")
    }
}
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.ReceiptTest"`
Expected: PASS, 7 tests.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/deynbook/app/domain/Receipt.kt app/src/test/java/com/deynbook/app/domain/ReceiptTest.kt
git commit -m "Build the receipt a shopkeeper can send on"
```

---

### Task 8: Entries in the database

The balance query is removed from SQL. With payments now aged oldest first, keeping a
second copy of the arithmetic in SQL would mean two answers to the same question, so
the repository reads rows and lets `Ledger` do the work.

**Files:**
- Modify: `app/src/main/java/com/deynbook/app/data/Entry.kt`
- Modify: `app/src/main/java/com/deynbook/app/data/Customer.kt`
- Modify: `app/src/main/java/com/deynbook/app/data/CustomerDao.kt`
- Modify: `app/src/main/java/com/deynbook/app/data/DeynDatabase.kt`
- Create: `app/src/main/java/com/deynbook/app/data/EntryDao.kt`
- Create: `app/src/main/java/com/deynbook/app/data/LedgerRepository.kt`
- Delete: `app/src/main/java/com/deynbook/app/data/CustomerRepository.kt`
- Modify: `app/src/main/java/com/deynbook/app/DeynBookApp.kt`
- Test: `app/src/test/java/com/deynbook/app/data/StandingTest.kt`

**Interfaces:**
- Consumes: every domain unit from Tasks 1 to 7.
- Produces:
  - `Entry` gains `dueAt: Long? = null` and `voidedAt: Long? = null`; `Entry.toLedgerEntry(): LedgerEntry`
  - `Customer` gains `creditLimitCents: Long = 0`
  - `data class CustomerStanding(customer: Customer, balanceCents: Long, oldestUnpaidAt: Long?, overdueCents: Long)`
  - `Standing.of(customer: Customer, entries: List<Entry>, now: Long): CustomerStanding`
  - `EntryDao` with `insert`, `deleteById`, `markVoided`, `observeForCustomer`, `observeRecent`, `observeAll`
  - `CustomerDao` with `insert`, `observeMatching(search: String)`, `observeById`, `setCreditLimit`
  - `LedgerRepository` with `observeStandings`, `observeStanding`, `observeEntries`, `observeRecentEntries`, `observeAllEntries`, `addCustomer`, `setCreditLimit`, `addEntry`, `deleteEntry`, `voidEntry`
  - `DeynBookApp.ledgerRepository`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/data/StandingTest.kt`:

```kotlin
package com.deynbook.app.data

import com.deynbook.app.domain.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StandingTest {

    private val customer = Customer(
        id = "c1",
        name = "Test Customer",
        phone = "612345678",
        createdAt = 0,
        creditLimitCents = 5_000,
    )

    private fun entry(type: EntryType, cents: Long, at: Long, dueAt: Long? = null, voidedAt: Long? = null) =
        Entry(
            id = "e" + at,
            customerId = customer.id,
            type = type,
            amountCents = cents,
            note = "",
            createdAt = at,
            dueAt = dueAt,
            voidedAt = voidedAt,
        )

    @Test
    fun `a row keeps the customer and the worked out balance together`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1), entry(EntryType.PAYMENT, 1_000, 2)),
            now = 10,
        )
        assertEquals(customer, standing.customer)
        assertEquals(3_000L, standing.balanceCents)
    }

    @Test
    fun `it reports when the oldest unpaid debt was taken on`() {
        val standing = Standing.of(customer, listOf(entry(EntryType.DEBT, 4_000, 7)), now = 10)
        assertEquals(7L, standing.oldestUnpaidAt)
    }

    @Test
    fun `a settled customer has nothing outstanding`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1), entry(EntryType.PAYMENT, 4_000, 2)),
            now = 10,
        )
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
        assertEquals(0L, standing.overdueCents)
    }

    @Test
    fun `it reports debt that is past its due date`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1, dueAt = 5)),
            now = 10,
        )
        assertEquals(4_000L, standing.overdueCents)
    }

    @Test
    fun `a voided entry changes nothing`() {
        val standing = Standing.of(
            customer,
            listOf(entry(EntryType.DEBT, 4_000, 1, voidedAt = 2)),
            now = 10,
        )
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
    }

    @Test
    fun `a customer with no entries stands at zero`() {
        val standing = Standing.of(customer, emptyList(), now = 10)
        assertEquals(0L, standing.balanceCents)
        assertNull(standing.oldestUnpaidAt)
        assertEquals(0L, standing.overdueCents)
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.data.StandingTest"`
Expected: FAIL, unresolved reference `Standing`.

- [ ] **Step 3: Change the tables**

In `app/src/main/java/com/deynbook/app/data/Entry.kt`, remove the local `EntryType`
if Task 2 has not already, import `com.deynbook.app.domain.EntryType` and
`com.deynbook.app.domain.LedgerEntry`, and make the entity read:

```kotlin
data class Entry(
    @PrimaryKey val id: String,
    val customerId: String?, // null for a cash sale
    val type: EntryType,
    val amountCents: Long,
    val note: String,
    val createdAt: Long,
    /** When a debt is expected back. Only a debt carries one. */
    val dueAt: Long? = null,
    /** When the line was cancelled. A voided line stays visible but counts for nothing. */
    val voidedAt: Long? = null,
    val synced: Boolean = false,
) {
    fun toLedgerEntry() = LedgerEntry(id, type, amountCents, createdAt, dueAt, voidedAt)
}
```

In `app/src/main/java/com/deynbook/app/data/Customer.kt`, add the limit to the entity
and delete `CustomerWithBalance`, which the repository replaces:

```kotlin
@Entity(tableName = "customers")
data class Customer(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String,
    val createdAt: Long,
    /** The point at which new debt raises a warning. Zero means no limit. */
    val creditLimitCents: Long = 0,
)
```

- [ ] **Step 4: Write the standing**

Create `app/src/main/java/com/deynbook/app/data/LedgerRepository.kt` beginning with:

```kotlin
package com.deynbook.app.data

import com.deynbook.app.domain.CustomerInput
import com.deynbook.app.domain.DateRange
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Ledger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.UUID

/** A customer together with where their account stands right now. */
data class CustomerStanding(
    val customer: Customer,
    val balanceCents: Long,
    val oldestUnpaidAt: Long?,
    val overdueCents: Long,
) {
    val isOverdue: Boolean get() = overdueCents > 0
}

/** Works a standing out from rows. Kept apart from Room so it can be tested. */
object Standing {

    fun of(customer: Customer, entries: List<Entry>, now: Long): CustomerStanding {
        val ledger = entries.map { it.toLedgerEntry() }
        return CustomerStanding(
            customer = customer,
            balanceCents = Ledger.balanceCents(ledger),
            oldestUnpaidAt = Ledger.oldestUnpaidAt(ledger),
            overdueCents = Ledger.overdueCents(ledger, now),
        )
    }
}
```

- [ ] **Step 5: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.data.StandingTest"`
Expected: PASS, 6 tests.

- [ ] **Step 6: Write the data access objects**

Create `app/src/main/java/com/deynbook/app/data/EntryDao.kt`:

```kotlin
package com.deynbook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {

    @Insert
    suspend fun insert(entry: Entry)

    /** Only used inside the undo window. After that an entry is voided, never removed. */
    @Query("DELETE FROM entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE entries SET voidedAt = :voidedAt WHERE id = :id AND voidedAt IS NULL")
    suspend fun markVoided(id: String, voidedAt: Long)

    @Query("SELECT * FROM entries WHERE customerId = :customerId ORDER BY createdAt DESC, id DESC")
    fun observeForCustomer(customerId: String): Flow<List<Entry>>

    @Query("SELECT * FROM entries ORDER BY createdAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<Entry>>

    @Query("SELECT * FROM entries")
    fun observeAll(): Flow<List<Entry>>
}
```

Replace the body of `app/src/main/java/com/deynbook/app/data/CustomerDao.kt` with:

```kotlin
package com.deynbook.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerDao {

    @Insert
    suspend fun insert(customer: Customer)

    /**
     * Searching is the only thing left in SQL. Balances are worked out in the domain,
     * so there is one answer to "what is owed" and not two.
     */
    @Query(
        """
        SELECT * FROM customers
        WHERE instr(lower(name), lower(:search)) > 0 OR instr(phone, :search) > 0
        ORDER BY name COLLATE NOCASE
        """
    )
    fun observeMatching(search: String): Flow<List<Customer>>

    @Query("SELECT * FROM customers WHERE id = :id")
    fun observeById(id: String): Flow<Customer?>

    @Query("UPDATE customers SET creditLimitCents = :limitCents WHERE id = :id")
    suspend fun setCreditLimit(id: String, limitCents: Long)
}
```

- [ ] **Step 7: Move the database to version 2**

Replace `app/src/main/java/com/deynbook/app/data/DeynDatabase.kt` with:

```kotlin
package com.deynbook.app.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Customer::class, Entry::class], version = 2, exportSchema = false)
abstract class DeynDatabase : RoomDatabase() {

    abstract fun customerDao(): CustomerDao

    abstract fun entryDao(): EntryDao

    companion object {
        /**
         * Adds due dates, voiding and credit limits. Written out by hand rather than
         * dropped and rebuilt: losing a shopkeeper's book is worse than any amount of
         * migration code.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE entries ADD COLUMN dueAt INTEGER")
                db.execSQL("ALTER TABLE entries ADD COLUMN voidedAt INTEGER")
                db.execSQL(
                    "ALTER TABLE customers ADD COLUMN creditLimitCents INTEGER NOT NULL DEFAULT 0",
                )
            }
        }
    }
}
```

- [ ] **Step 8: Finish the repository**

Append to `LedgerRepository.kt`:

```kotlin
/**
 * The one place the screens talk to. It reads rows and hands them to the domain,
 * and it is the only class that knows the clock.
 */
class LedgerRepository(
    private val customerDao: CustomerDao,
    private val entryDao: EntryDao,
    private val now: () -> Long = System::currentTimeMillis,
) {

    fun observeStandings(search: String): Flow<List<CustomerStanding>> =
        combine(
            customerDao.observeMatching(search.trim()),
            entryDao.observeAll(),
        ) { customers, entries ->
            val byCustomer = entries.groupBy { it.customerId }
            val at = now()
            customers.map { Standing.of(it, byCustomer[it.id].orEmpty(), at) }
        }

    fun observeStanding(customerId: String): Flow<CustomerStanding?> =
        combine(
            customerDao.observeById(customerId),
            entryDao.observeForCustomer(customerId),
        ) { customer, entries ->
            customer?.let { Standing.of(it, entries, now()) }
        }

    fun observeEntries(customerId: String): Flow<List<Entry>> =
        entryDao.observeForCustomer(customerId)

    fun observeRecentEntries(limit: Int): Flow<List<Entry>> = entryDao.observeRecent(limit)

    fun observeAllEntries(): Flow<List<Entry>> = entryDao.observeAll()

    /** Only the entries inside a report period, so a screen never filters by hand. */
    fun observeEntriesIn(range: DateRange): Flow<List<Entry>> =
        entryDao.observeAll().map { entries -> entries.filter { it.createdAt in range } }

    suspend fun addCustomer(name: String, phone: String) {
        customerDao.insert(
            Customer(
                id = UUID.randomUUID().toString(),
                name = CustomerInput.cleanName(name),
                phone = CustomerInput.cleanPhone(phone),
                createdAt = now(),
            )
        )
    }

    suspend fun setCreditLimit(customerId: String, limitCents: Long) {
        customerDao.setCreditLimit(customerId, limitCents)
    }

    /** Returns the id, so the screen can offer to undo this exact entry. */
    suspend fun addEntry(
        customerId: String?,
        type: EntryType,
        amountCents: Long,
        note: String,
        dueAt: Long?,
    ): String {
        val id = UUID.randomUUID().toString()
        entryDao.insert(
            Entry(
                id = id,
                customerId = customerId,
                type = type,
                amountCents = amountCents,
                note = note.trim(),
                createdAt = now(),
                dueAt = dueAt,
            )
        )
        return id
    }

    suspend fun deleteEntry(id: String) = entryDao.deleteById(id)

    suspend fun voidEntry(id: String) = entryDao.markVoided(id, now())
}
```

- [ ] **Step 9: Wire it up and delete the old repository**

Replace the body of `app/src/main/java/com/deynbook/app/DeynBookApp.kt`:

```kotlin
package com.deynbook.app

import android.app.Application
import androidx.room.Room
import com.deynbook.app.data.DeynDatabase
import com.deynbook.app.data.LedgerRepository

/** Created once when the app starts. It owns the single database and repository. */
class DeynBookApp : Application() {

    private val database by lazy {
        Room.databaseBuilder(this, DeynDatabase::class.java, "deynbook.db")
            .addMigrations(DeynDatabase.MIGRATION_1_2)
            .build()
    }

    val ledgerRepository by lazy {
        LedgerRepository(database.customerDao(), database.entryDao())
    }
}
```

Then `git rm app/src/main/java/com/deynbook/app/data/CustomerRepository.kt`.
`CustomersViewModel` and `CustomersScreen` will not compile until Task 13; that is
expected, and Step 10 only runs the unit tests, which do not touch them. If the build
of the test source set fails because of those two files, do the minimal rename in them
now (`CustomerRepository` to `LedgerRepository`, `CustomerWithBalance` to
`CustomerStanding`, `observeCustomers` to `observeStandings`, `addCustomer` unchanged)
and leave the redesign to Task 13.

- [ ] **Step 10: Run the whole suite**

Run: `gradlew.bat testDebugUnitTest`
Expected: PASS, every test from Tasks 1 to 8.

- [ ] **Step 11: Commit**

```bash
git add -A
git commit -m "Record entries, due dates and voiding in the database

The balance query leaves SQL: now that payments are aged oldest first,
keeping the same arithmetic in two places would give two answers."
```

---

### Task 9: The warm paper palette

Red and green mean money, so they cannot sit in the Material colour scheme where a
button might pick them up by accident. They are handed down separately through
`LocalMoneyColors`.

**Files:**
- Create: `app/src/main/java/com/deynbook/app/ui/theme/Color.kt`
- Modify: `app/src/main/java/com/deynbook/app/ui/theme/Theme.kt`
- Modify: `app/src/main/res/values/colors.xml`
- Modify: `app/src/main/res/values/themes.xml`
- Create: `app/src/main/res/values-night/themes.xml`
- Modify: `app/src/main/res/drawable/ic_book.xml`
- Test: `app/src/test/java/com/deynbook/app/ui/theme/PaletteTest.kt`

**Interfaces:**
- Consumes: nothing.
- Produces:
  - Colour values listed in Step 2
  - `data class MoneyColors(owed: Color, credit: Color, rule: Color)`
  - `val LocalMoneyColors: ProvidableCompositionLocal<MoneyColors>`
  - `DeynBookTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit)`

- [ ] **Step 1: Write the failing test**

The brief forbids black, purple and teal. A test is the only thing that keeps that true
after the tenth edit.

Create `app/src/test/java/com/deynbook/app/ui/theme/PaletteTest.kt`:

```kotlin
package com.deynbook.app.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PaletteTest {

    private val palette: Map<String, Color> = mapOf(
        "PaperLight" to PaperLight,
        "PaperRaisedLight" to PaperRaisedLight,
        "RuleLight" to RuleLight,
        "InkLight" to InkLight,
        "MutedInkLight" to MutedInkLight,
        "BrandLight" to BrandLight,
        "OwedLight" to OwedLight,
        "CreditLight" to CreditLight,
        "PaperDark" to PaperDark,
        "PaperRaisedDark" to PaperRaisedDark,
        "RuleDark" to RuleDark,
        "InkDark" to InkDark,
        "MutedInkDark" to MutedInkDark,
        "BrandDark" to BrandDark,
        "OwedDark" to OwedDark,
        "CreditDark" to CreditDark,
    )

    /** Hue in degrees, the same definition a colour picker uses. */
    private fun hue(color: Color): Float {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        if (abs(max - min) < 0.0001f) return 0f
        val degrees = when (max) {
            r -> 60f * (((g - b) / (max - min)) % 6f)
            g -> 60f * (((b - r) / (max - min)) + 2f)
            else -> 60f * (((r - g) / (max - min)) + 4f)
        }
        return (degrees + 360f) % 360f
    }

    private fun saturation(color: Color): Float {
        val max = maxOf(color.red, color.green, color.blue)
        val min = minOf(color.red, color.green, color.blue)
        return if (max == 0f) 0f else (max - min) / max
    }

    @Test
    fun `nothing in the palette is black`() {
        palette.forEach { (name, color) ->
            assertFalse(name + " is black", color == Color.Black)
            assertTrue(name + " is too close to black", maxOf(color.red, color.green, color.blue) > 0.08f)
        }
    }

    @Test
    fun `nothing in the palette is purple or teal`() {
        palette.forEach { (name, color) ->
            if (saturation(color) < 0.15f) return@forEach // a near grey has no hue worth judging
            val hue = hue(color)
            assertFalse(name + " is purple, hue " + hue, hue in 260f..310f)
            assertFalse(name + " is teal, hue " + hue, hue in 160f..200f)
        }
    }

    @Test
    fun `every colour is fully opaque`() {
        palette.forEach { (name, color) -> assertTrue(name, color.alpha == 1f) }
    }

    @Test
    fun `owed reads red and credit reads green`() {
        listOf("OwedLight" to OwedLight, "OwedDark" to OwedDark).forEach { (name, color) ->
            val hue = hue(color)
            assertTrue(name + " should be red, hue " + hue, hue < 25f || hue > 335f)
        }
        listOf("CreditLight" to CreditLight, "CreditDark" to CreditDark).forEach { (name, color) ->
            assertTrue(name + " should be green", hue(color) in 90f..160f)
        }
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.ui.theme.PaletteTest"`
Expected: FAIL, unresolved reference `PaperLight`.

- [ ] **Step 3: Write the palette**

Create `app/src/main/java/com/deynbook/app/ui/theme/Color.kt`:

```kotlin
package com.deynbook.app.ui.theme

import androidx.compose.ui.graphics.Color

// A warm paper ledger. Deliberately no black, no purple and no teal.
val PaperLight = Color(0xFFFBF9F6)
val PaperRaisedLight = Color(0xFFF2EEE8)
val RuleLight = Color(0xFFE0D9CE)
val InkLight = Color(0xFF20242B)
val MutedInkLight = Color(0xFF5C6069)
val BrandLight = Color(0xFF19467B)
val OwedLight = Color(0xFFA32015)
val CreditLight = Color(0xFF1F6F43)

val PaperDark = Color(0xFF1F1D1A)
val PaperRaisedDark = Color(0xFF2A2724)
val RuleDark = Color(0xFF3C3833)
val InkDark = Color(0xFFEDE9E3)
val MutedInkDark = Color(0xFFA9A49C)
val BrandDark = Color(0xFF9DC0EE)
val OwedDark = Color(0xFFF2A79C)
val CreditDark = Color(0xFF8FCFA8)
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.ui.theme.PaletteTest"`
Expected: PASS, 4 tests.

- [ ] **Step 5: Put the palette into the theme**

Replace `app/src/main/java/com/deynbook/app/ui/theme/Theme.kt`:

```kotlin
package com.deynbook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Red and green say what money is doing, so they are kept out of the Material scheme
 * where a button or a chip could pick them up by accident.
 */
@Immutable
data class MoneyColors(
    val owed: Color,
    val credit: Color,
    val rule: Color,
)

val LocalMoneyColors = staticCompositionLocalOf {
    MoneyColors(owed = OwedLight, credit = CreditLight, rule = RuleLight)
}

private val LightColors = lightColorScheme(
    primary = BrandLight,
    onPrimary = PaperLight,
    primaryContainer = PaperRaisedLight,
    onPrimaryContainer = BrandLight,
    secondary = BrandLight,
    onSecondary = PaperLight,
    background = PaperLight,
    onBackground = InkLight,
    surface = PaperLight,
    onSurface = InkLight,
    surfaceVariant = PaperRaisedLight,
    onSurfaceVariant = MutedInkLight,
    surfaceContainer = PaperRaisedLight,
    surfaceContainerHigh = PaperRaisedLight,
    surfaceContainerHighest = PaperRaisedLight,
    outline = RuleLight,
    outlineVariant = RuleLight,
    error = OwedLight,
    onError = PaperLight,
)

private val DarkColors = darkColorScheme(
    primary = BrandDark,
    onPrimary = PaperDark,
    primaryContainer = PaperRaisedDark,
    onPrimaryContainer = BrandDark,
    secondary = BrandDark,
    onSecondary = PaperDark,
    background = PaperDark,
    onBackground = InkDark,
    surface = PaperDark,
    onSurface = InkDark,
    surfaceVariant = PaperRaisedDark,
    onSurfaceVariant = MutedInkDark,
    surfaceContainer = PaperRaisedDark,
    surfaceContainerHigh = PaperRaisedDark,
    surfaceContainerHighest = PaperRaisedDark,
    outline = RuleDark,
    outlineVariant = RuleDark,
    error = OwedDark,
    onError = PaperDark,
)

/**
 * Tight, quiet type. Headings are small and spaced out like the column titles in a
 * paper book, so the amounts are the loudest thing on the screen.
 */
private val DeynBookTypography = Typography().let { base ->
    base.copy(
        titleLarge = base.titleLarge.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        ),
    )
}

@Composable
fun DeynBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val money = if (darkTheme) {
        MoneyColors(owed = OwedDark, credit = CreditDark, rule = RuleDark)
    } else {
        MoneyColors(owed = OwedLight, credit = CreditLight, rule = RuleLight)
    }
    CompositionLocalProvider(LocalMoneyColors provides money) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = DeynBookTypography,
            content = content,
        )
    }
}
```

- [ ] **Step 6: Take the teal out of the launcher and the window**

Replace `app/src/main/res/values/colors.xml`:

```xml
<resources>
    <color name="launcher_background">#19467B</color>
    <color name="paper">#FBF9F6</color>
    <color name="paper_dark">#1F1D1A</color>
</resources>
```

Replace `app/src/main/res/values/themes.xml`:

```xml
<resources>
    <style name="Theme.DeynBook" parent="android:Theme.Material.Light.NoActionBar">
        <!-- Only the window behind Compose. Every other colour comes from the theme in Kotlin. -->
        <item name="android:windowBackground">@color/paper</item>
    </style>
</resources>
```

Create `app/src/main/res/values-night/themes.xml`:

```xml
<resources>
    <style name="Theme.DeynBook" parent="android:Theme.Material.Light.NoActionBar">
        <item name="android:windowBackground">@color/paper_dark</item>
    </style>
</resources>
```

In `app/src/main/res/drawable/ic_book.xml`, change the second path's
`android:fillColor="#0B5D4E"` to `android:fillColor="#19467B"`.

- [ ] **Step 7: Run the whole suite**

Run: `gradlew.bat testDebugUnitTest`
Expected: PASS.

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "Redress the app as a warm paper ledger

Red and green now travel outside the Material scheme so only money can
use them, and a test keeps black, purple and teal out of the palette."
```

---

### Task 10: Shared ledger pieces

**Files:**
- Create: `app/src/main/java/com/deynbook/app/ui/common/MoneyText.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/common/LedgerPieces.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: `Money`, `LocalMoneyColors`.
- Produces:
  - `MoneyText(cents: Long, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, signed: Boolean = false, colourByDirection: Boolean = true)`
  - `SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null)`
  - `LedgerRule(modifier: Modifier = Modifier)`
  - `EmptyMessage(text: String, modifier: Modifier = Modifier)`
  - `StatLine(label: String, cents: Long, modifier: Modifier = Modifier, signed: Boolean = false, colourByDirection: Boolean = false)`

- [ ] **Step 1: Write the amount text**

Create `app/src/main/java/com/deynbook/app/ui/common/MoneyText.kt`:

```kotlin
package com.deynbook.app.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import com.deynbook.app.domain.Money
import com.deynbook.app.ui.theme.LocalMoneyColors
import kotlin.math.abs

/**
 * An amount, always with tabular figures so digits line up down a column, which is the
 * whole reason a paper ledger is readable.
 *
 * A positive amount means the customer owes the shop.
 */
@Composable
fun MoneyText(
    cents: Long,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    signed: Boolean = false,
    colourByDirection: Boolean = true,
) {
    val money = LocalMoneyColors.current
    Text(
        text = if (signed) Money.formatSigned(cents) else Money.format(abs(cents)),
        style = style.copy(fontFeatureSettings = "tnum"),
        color = when {
            !colourByDirection -> MaterialTheme.colorScheme.onSurface
            cents > 0 -> money.owed
            cents < 0 -> money.credit
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        maxLines = 1,
        textAlign = TextAlign.End,
        modifier = modifier,
    )
}
```

- [ ] **Step 2: Write the shared pieces**

Create `app/src/main/java/com/deynbook/app/ui/common/LedgerPieces.kt`:

```kotlin
package com.deynbook.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deynbook.app.ui.theme.LocalMoneyColors

/** A quiet, spaced-out column title, the way a paper book labels its columns. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        trailing?.invoke()
    }
}

/** A hairline instead of a card edge. */
@Composable
fun LedgerRule(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 1.dp, color = LocalMoneyColors.current.rule)
}

@Composable
fun EmptyMessage(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
    )
}

/** A label on the left and an amount on the right, the shape of every total in the app. */
@Composable
fun StatLine(
    label: String,
    cents: Long,
    modifier: Modifier = Modifier,
    signed: Boolean = false,
    colourByDirection: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        MoneyText(
            cents = cents,
            style = MaterialTheme.typography.titleMedium,
            signed = signed,
            colourByDirection = colourByDirection,
        )
    }
}
```

- [ ] **Step 3: Check it compiles**

Run: `gradlew.bat assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/deynbook/app/ui/common
git commit -m "Add the shared pieces every ledger screen is built from"
```

---

### Task 11: The navigation shell

Four destinations do not need a navigation library. Two pieces of saved state and a
back handler are smaller, have no version to keep in step, and are easy to read.

**Files:**
- Create: `app/src/main/res/drawable/ic_home.xml`
- Create: `app/src/main/res/drawable/ic_customers.xml`
- Create: `app/src/main/res/drawable/ic_reports.xml`
- Create: `app/src/main/java/com/deynbook/app/ui/DeynBookRoot.kt`
- Modify: `app/src/main/java/com/deynbook/app/MainActivity.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Consumes: the screens from Tasks 12 to 15. Until those exist, the shell shows each
  tab's placeholder text from `strings.xml`; each later task swaps one in.
- Produces: `enum class Tab { HOME, CUSTOMERS, REPORTS }` and `DeynBookRoot()`.

- [ ] **Step 1: Draw the three icons**

Create `app/src/main/res/drawable/ic_home.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#19467B">
    <path
        android:fillColor="#19467B"
        android:pathData="M12,3L2,12h3v9h6v-6h2v6h6v-9h3z" />
</vector>
```

Create `app/src/main/res/drawable/ic_customers.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#19467B">
    <path
        android:fillColor="#19467B"
        android:pathData="M12,12m-4,0a4,4 0,1 0,8 0a4,4 0,1 0,-8 0z" />
    <path
        android:fillColor="#19467B"
        android:pathData="M4,21v-1c0,-3.3 3.6,-5 8,-5s8,1.7 8,5v1z" />
</vector>
```

Create `app/src/main/res/drawable/ic_reports.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#19467B">
    <path
        android:fillColor="#19467B"
        android:pathData="M4,20h3v-9h-3zM10.5,20h3V4h-3zM17,20h3v-6h-3z" />
</vector>
```

The `android:tint` is replaced at draw time by the icon's content colour, so these
never render as the literal colour written here.

- [ ] **Step 2: Add the strings**

Add to `app/src/main/res/values/strings.xml`:

```xml
    <string name="tab_home">Home</string>
    <string name="tab_customers">Customers</string>
    <string name="tab_reports">Reports</string>
    <string name="back">Back</string>
```

- [ ] **Step 3: Write the shell**

Create `app/src/main/java/com/deynbook/app/ui/DeynBookRoot.kt`:

```kotlin
package com.deynbook.app.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.deynbook.app.R
import com.deynbook.app.ui.customers.CustomersScreen
import com.deynbook.app.ui.home.HomeScreen
import com.deynbook.app.ui.ledger.CustomerLedgerScreen
import com.deynbook.app.ui.reports.ReportsScreen

enum class Tab(
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    CUSTOMERS(R.string.tab_customers, R.drawable.ic_customers),
    REPORTS(R.string.tab_reports, R.drawable.ic_reports),
}

/**
 * The whole app is three tabs and one detail screen, so the state of the navigation
 * is two saved values rather than a navigation graph.
 */
@Composable
fun DeynBookRoot() {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var openCustomerId by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = openCustomerId != null) { openCustomerId = null }

    val customerId = openCustomerId
    if (customerId != null) {
        CustomerLedgerScreen(
            customerId = customerId,
            onBack = { openCustomerId = null },
        )
        return
    }

    val bottomBar: @Composable () -> Unit = {
        NavigationBar {
            Tab.entries.forEach { entry ->
                NavigationBarItem(
                    selected = entry == tab,
                    onClick = { tab = entry },
                    icon = {
                        Icon(
                            painter = painterResource(entry.icon),
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(entry.label)) },
                )
            }
        }
    }

    when (tab) {
        Tab.HOME -> HomeScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
        Tab.CUSTOMERS -> CustomersScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
        Tab.REPORTS -> ReportsScreen(
            bottomBar = bottomBar,
            onOpenCustomer = { openCustomerId = it },
        )
    }
}
```

- [ ] **Step 4: Point the activity at it**

In `app/src/main/java/com/deynbook/app/MainActivity.kt`, replace the
`CustomersScreen()` call with `DeynBookRoot()` and fix the import to
`com.deynbook.app.ui.DeynBookRoot`.

- [ ] **Step 5: Build after the screens land**

This task does not compile on its own, because `HomeScreen`, `ReportsScreen` and
`CustomerLedgerScreen` arrive in Tasks 12, 14 and 15. Implement Tasks 12 to 15 before
building, then run:

Run: `gradlew.bat assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 6: Commit (after Task 15)**

```bash
git add app/src/main/java/com/deynbook/app/ui/DeynBookRoot.kt app/src/main/java/com/deynbook/app/MainActivity.kt app/src/main/res/drawable
git commit -m "Give the app a home, customers and reports tab"
```

---

### Task 12: The home screen

**Files:**
- Create: `app/src/main/java/com/deynbook/app/domain/Dates.kt`
- Create: `app/src/main/java/com/deynbook/app/data/Shop.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/home/HomeViewModel.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/home/HomeScreen.kt`
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts` (the coroutines test library)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/deynbook/app/domain/DatesTest.kt`
- Test: `app/src/test/java/com/deynbook/app/data/ShopTest.kt`
- Test: `app/src/test/java/com/deynbook/app/data/FakeDaos.kt`
- Test: `app/src/test/java/com/deynbook/app/MainDispatcherRule.kt`
- Test: `app/src/test/java/com/deynbook/app/ui/home/HomeViewModelTest.kt`

**Interfaces:**
- Consumes: `LedgerRepository`, `Standing`, `Report`, `Period`, the pieces from Task 10.
- Produces:
  - `Dates.day(millis: Long, zone: ZoneId, locale: Locale): String`
  - `data class ShopSummary(owedCents: Long, owedCount: Int, creditCents: Long, creditCount: Int, overdueCents: Long, overdueCount: Int)`
  - `Shop.summarise(standings: List<CustomerStanding>): ShopSummary`
  - `data class RecentLine(id: String, customerName: String?, type: EntryType, amountCents: Long, createdAt: Long, isVoided: Boolean)`
  - `data class HomeUiState(summary: ShopSummary, today: PeriodTotals, recent: List<RecentLine>)`
  - `HomeViewModel(repository, zone, now)` with `val state: StateFlow<HomeUiState?>`
  - `HomeScreen(bottomBar: @Composable () -> Unit, onOpenCustomer: (String) -> Unit)`
  - test helpers `FakeCustomerDao`, `FakeEntryDao`, `MainDispatcherRule`

- [ ] **Step 1: Add the coroutines test library**

In `gradle/libs.versions.toml` add to `[libraries]`:

```toml
kotlinx-coroutines-test = { module = "org.jetbrains.kotlinx:kotlinx-coroutines-test", version.ref = "coroutines" }
```

In `app/build.gradle.kts` add to `dependencies`:

```kotlin
    testImplementation(libs.kotlinx.coroutines.test)
```

- [ ] **Step 2: Write the failing tests**

Create `app/src/test/java/com/deynbook/app/domain/DatesTest.kt`:

```kotlin
package com.deynbook.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class DatesTest {

    private val zone = ZoneId.of("Africa/Mogadishu")

    private fun millisAt(hour: Int, minute: Int) =
        ZonedDateTime.of(2026, 12, 28, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun `a day is written short`() {
        assertEquals("28 Dec", Dates.day(millisAt(13, 0), zone, Locale.UK))
    }

    @Test
    fun `the day is the one in the shop's own zone`() {
        // 23:30 in Mogadishu is still the 28th there, though it is the 28th at 20:30 in London.
        assertEquals("28 Dec", Dates.day(millisAt(23, 30), zone, Locale.UK))
    }
}
```

Create `app/src/test/java/com/deynbook/app/data/ShopTest.kt`:

```kotlin
package com.deynbook.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ShopTest {

    private fun standing(id: String, balance: Long, overdue: Long = 0) = CustomerStanding(
        customer = Customer(id = id, name = id, phone = "", createdAt = 0),
        balanceCents = balance,
        oldestUnpaidAt = if (balance > 0) 1L else null,
        overdueCents = overdue,
    )

    @Test
    fun `it separates what is owed from what is held in credit`() {
        val summary = Shop.summarise(
            listOf(
                standing("a", 4_000),
                standing("b", 2_000),
                standing("c", -1_500),
                standing("d", 0),
            ),
        )
        assertEquals(6_000L, summary.owedCents)
        assertEquals(2, summary.owedCount)
        assertEquals(1_500L, summary.creditCents)
        assertEquals(1, summary.creditCount)
    }

    @Test
    fun `a settled customer is counted on neither side`() {
        val summary = Shop.summarise(listOf(standing("a", 0)))
        assertEquals(0L, summary.owedCents)
        assertEquals(0, summary.owedCount)
        assertEquals(0, summary.creditCount)
    }

    @Test
    fun `overdue money is counted on its own`() {
        val summary = Shop.summarise(
            listOf(standing("a", 4_000, overdue = 4_000), standing("b", 2_000)),
        )
        assertEquals(4_000L, summary.overdueCents)
        assertEquals(1, summary.overdueCount)
    }

    @Test
    fun `an empty book summarises to zero`() {
        val summary = Shop.summarise(emptyList())
        assertEquals(0L, summary.owedCents)
        assertEquals(0L, summary.creditCents)
        assertEquals(0L, summary.overdueCents)
    }
}
```

Create `app/src/test/java/com/deynbook/app/data/FakeDaos.kt`:

```kotlin
package com.deynbook.app.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * Stand-ins for Room, so a view model can be tested against the real repository and the
 * real money rules without a device.
 */
class FakeCustomerDao(initial: List<Customer> = emptyList()) : CustomerDao {

    val rows = MutableStateFlow(initial)

    override suspend fun insert(customer: Customer) {
        rows.value = rows.value + customer
    }

    override fun observeMatching(search: String): Flow<List<Customer>> = rows.map { list ->
        list.filter {
            search.isEmpty() ||
                it.name.contains(search, ignoreCase = true) ||
                it.phone.contains(search)
        }.sortedBy { it.name.lowercase() }
    }

    override fun observeById(id: String): Flow<Customer?> =
        rows.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun setCreditLimit(id: String, limitCents: Long) {
        rows.value = rows.value.map { if (it.id == id) it.copy(creditLimitCents = limitCents) else it }
    }
}

class FakeEntryDao(initial: List<Entry> = emptyList()) : EntryDao {

    val rows = MutableStateFlow(initial)

    override suspend fun insert(entry: Entry) {
        rows.value = rows.value + entry
    }

    override suspend fun deleteById(id: String) {
        rows.value = rows.value.filterNot { it.id == id }
    }

    override suspend fun markVoided(id: String, voidedAt: Long) {
        rows.value = rows.value.map {
            if (it.id == id && it.voidedAt == null) it.copy(voidedAt = voidedAt) else it
        }
    }

    override fun observeForCustomer(customerId: String): Flow<List<Entry>> = rows.map { list ->
        list.filter { it.customerId == customerId }
            .sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
    }

    override fun observeRecent(limit: Int): Flow<List<Entry>> = rows.map { list ->
        list.sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
            .take(limit)
    }

    override fun observeAll(): Flow<List<Entry>> = rows
}
```

Create `app/src/test/java/com/deynbook/app/MainDispatcherRule.kt`:

```kotlin
package com.deynbook.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

/** A view model launches on the main dispatcher, which does not exist in a unit test. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule : TestWatcher() {

    val dispatcher = StandardTestDispatcher()

    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)

    override fun finished(description: Description) = Dispatchers.resetMain()
}
```

Create `app/src/test/java/com/deynbook/app/ui/home/HomeViewModelTest.kt`:

```kotlin
package com.deynbook.app.ui.home

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Africa/Mogadishu")
    private val now = ZonedDateTime.of(2026, 12, 28, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val yesterday = now - 24 * 60 * 60 * 1000

    private val customer = Customer(id = "c1", name = "Test Customer", phone = "", createdAt = 0)

    private fun entry(id: String, type: EntryType, cents: Long, at: Long, voidedAt: Long? = null) =
        Entry("e" + id, customer.id, type, cents, "", at, null, voidedAt)

    private fun viewModel(entries: List<Entry>): HomeViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(listOf(customer)),
            entryDao = FakeEntryDao(entries),
            now = { now },
        )
        return HomeViewModel(repository, zone) { now }
    }

    @Test
    fun `it shows what the shop is owed`() = runTest {
        val model = viewModel(listOf(entry("1", EntryType.DEBT, 4_000, yesterday)))
        model.state.collect { }
        advanceUntilIdle()
        assertEquals(4_000L, model.state.value?.summary?.owedCents)
    }

    @Test
    fun `today's totals leave yesterday out`() = runTest {
        val model = viewModel(
            listOf(
                entry("1", EntryType.SALE, 1_000, yesterday),
                entry("2", EntryType.SALE, 700, now),
                entry("3", EntryType.PAYMENT, 300, now),
            ),
        )
        model.state.collect { }
        advanceUntilIdle()
        val today = model.state.value?.today
        assertEquals(700L, today?.salesCents)
        assertEquals(300L, today?.paymentsCents)
        assertEquals(1_000L, today?.netCashInCents)
    }

    @Test
    fun `recent lines are newest first and name the customer`() = runTest {
        val model = viewModel(
            listOf(
                entry("1", EntryType.DEBT, 1_000, yesterday),
                entry("2", EntryType.PAYMENT, 500, now),
            ),
        )
        model.state.collect { }
        advanceUntilIdle()
        val recent = model.state.value?.recent.orEmpty()
        assertEquals(EntryType.PAYMENT, recent.first().type)
        assertEquals("Test Customer", recent.first().customerName)
    }

    @Test
    fun `a voided entry still shows in recent but not in the totals`() = runTest {
        val model = viewModel(listOf(entry("1", EntryType.SALE, 1_000, now, voidedAt = now)))
        model.state.collect { }
        advanceUntilIdle()
        assertEquals(0L, model.state.value?.today?.salesCents)
        assertEquals(1, model.state.value?.recent?.size)
        assertEquals(true, model.state.value?.recent?.first()?.isVoided)
    }
}
```

Note on `model.state.collect { }` inside `runTest`: the state flow is started with
`SharingStarted.WhileSubscribed`, so a collector has to exist before
`advanceUntilIdle()` has anything to run. `runTest` cancels the collector when the test
body finishes.

- [ ] **Step 3: Run the tests and watch them fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.DatesTest" --tests "com.deynbook.app.data.ShopTest" --tests "com.deynbook.app.ui.home.HomeViewModelTest"`
Expected: FAIL, unresolved references `Dates`, `Shop` and `HomeViewModel`.

- [ ] **Step 4: Write the date helper and the summary**

Create `app/src/main/java/com/deynbook/app/domain/Dates.kt`:

```kotlin
package com.deynbook.app.domain

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Short dates for ledger lines, always in the shop's own zone. */
object Dates {

    fun day(
        millis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): String = Instant.ofEpochMilli(millis)
        .atZone(zone)
        .format(DateTimeFormatter.ofPattern("d MMM", locale))
}
```

Create `app/src/main/java/com/deynbook/app/data/Shop.kt`:

```kotlin
package com.deynbook.app.data

/** Where the whole book stands. */
data class ShopSummary(
    val owedCents: Long,
    val owedCount: Int,
    val creditCents: Long,
    val creditCount: Int,
    val overdueCents: Long,
    val overdueCount: Int,
)

object Shop {

    fun summarise(standings: List<CustomerStanding>): ShopSummary {
        val owing = standings.filter { it.balanceCents > 0 }
        val inCredit = standings.filter { it.balanceCents < 0 }
        val overdue = standings.filter { it.overdueCents > 0 }
        return ShopSummary(
            owedCents = owing.sumOf { it.balanceCents },
            owedCount = owing.size,
            creditCents = inCredit.sumOf { -it.balanceCents },
            creditCount = inCredit.size,
            overdueCents = overdue.sumOf { it.overdueCents },
            overdueCount = overdue.size,
        )
    }
}
```

- [ ] **Step 5: Write the view model**

Create `app/src/main/java/com/deynbook/app/ui/home/HomeViewModel.kt`:

```kotlin
package com.deynbook.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.Entry
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.data.Shop
import com.deynbook.app.data.ShopSummary
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Period
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.domain.Report
import com.deynbook.app.domain.ReportPeriod
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.ZoneId

/** One line in the recent list. */
data class RecentLine(
    val id: String,
    val customerName: String?,
    val type: EntryType,
    val amountCents: Long,
    val createdAt: Long,
    val isVoided: Boolean,
    val customerId: String?,
)

data class HomeUiState(
    val summary: ShopSummary,
    val today: PeriodTotals,
    val recent: List<RecentLine>,
)

class HomeViewModel(
    repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    /** null means the first read has not come back yet, which is not the same as empty. */
    val state: StateFlow<HomeUiState?> = combine(
        repository.observeStandings(""),
        repository.observeAllEntries(),
    ) { standings, entries ->
        val at = now()
        val names = standings.associate { it.customer.id to it.customer.name }
        HomeUiState(
            summary = Shop.summarise(standings),
            today = Report.totals(
                entries.map { it.toLedgerEntry() },
                Period.range(ReportPeriod.TODAY, at, zone),
            ),
            recent = entries
                .sortedWith(compareByDescending<Entry> { it.createdAt }.thenByDescending { it.id })
                .take(RECENT_LINES)
                .map { entry ->
                    RecentLine(
                        id = entry.id,
                        customerId = entry.customerId,
                        customerName = entry.customerId?.let { names[it] },
                        type = entry.type,
                        amountCents = entry.amountCents,
                        createdAt = entry.createdAt,
                        isVoided = entry.voidedAt != null,
                    )
                },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        private const val RECENT_LINES = 8

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                HomeViewModel(app.ledgerRepository)
            }
        }
    }
}
```

- [ ] **Step 6: Run the tests and watch them pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.DatesTest" --tests "com.deynbook.app.data.ShopTest" --tests "com.deynbook.app.ui.home.HomeViewModelTest"`
Expected: PASS, 10 tests.

- [ ] **Step 7: Add the strings**

Add to `app/src/main/res/values/strings.xml`:

```xml
    <string name="home_title">DeynBook</string>
    <string name="the_book">The book</string>
    <string name="owed_to_you">Owed to you</string>
    <string name="held_in_credit">Held in credit</string>
    <string name="overdue">Overdue</string>
    <string name="today">Today</string>
    <string name="sales">Sales</string>
    <string name="payments">Payments</string>
    <string name="new_debt">New debt</string>
    <string name="cash_in">Cash in</string>
    <string name="recent">Recent</string>
    <string name="cash_sale">Cash sale</string>
    <string name="nothing_recorded_yet">Nothing recorded yet.</string>
    <string name="people_count">%1$d people</string>
    <string name="record_cash_sale">Record cash sale</string>
    <string name="voided">void</string>
</resources>
```

(The closing `</resources>` already exists; add the new strings above it.)

- [ ] **Step 8: Write the screen**

Create `app/src/main/java/com/deynbook/app/ui/home/HomeScreen.kt`:

```kotlin
package com.deynbook.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.ShopSummary
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.common.StatLine
import com.deynbook.app.ui.theme.DeynBookTheme

@Composable
fun HomeScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state = state, bottomBar = bottomBar, onOpenCustomer = onOpenCustomer)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeContent(
    state: HomeUiState?,
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
) {
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.home_title)) }) },
        bottomBar = bottomBar,
    ) { padding ->
        if (state == null) {
            Column(modifier = Modifier.padding(padding)) {}
            return@Scaffold
        }

        LazyColumn(modifier = Modifier.padding(padding)) {
            item { SectionHeader(stringResource(R.string.the_book)) }
            item { LedgerRule() }
            item { CountedStat(R.string.owed_to_you, state.summary.owedCents, state.summary.owedCount) }
            item {
                CountedStat(
                    label = R.string.held_in_credit,
                    cents = -state.summary.creditCents,
                    count = state.summary.creditCount,
                )
            }
            if (state.summary.overdueCents > 0) {
                item {
                    CountedStat(R.string.overdue, state.summary.overdueCents, state.summary.overdueCount)
                }
            }

            item { SectionHeader(stringResource(R.string.today)) }
            item { LedgerRule() }
            item { StatLine(stringResource(R.string.sales), state.today.salesCents) }
            item { StatLine(stringResource(R.string.payments), state.today.paymentsCents) }
            item { StatLine(stringResource(R.string.new_debt), state.today.newDebtCents) }
            item { LedgerRule() }
            item { StatLine(stringResource(R.string.cash_in), state.today.netCashInCents) }

            item { SectionHeader(stringResource(R.string.recent)) }
            item { LedgerRule() }
            if (state.recent.isEmpty()) {
                item { EmptyMessage(stringResource(R.string.nothing_recorded_yet)) }
            } else {
                items(state.recent.size, key = { state.recent[it].id }) { index ->
                    val line = state.recent[index]
                    RecentRow(line = line, onClick = { line.customerId?.let(onOpenCustomer) })
                    LedgerRule()
                }
            }
        }
    }
}

/** A total with the number of people behind it, so a figure is never alone. */
@Composable
private fun CountedStat(label: Int, cents: Long, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(text = stringResource(label), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(R.string.people_count, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoneyText(cents = cents, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun RecentRow(line: RecentLine, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = line.customerId != null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = Dates.day(line.createdAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = line.customerName ?: stringResource(R.string.cash_sale),
            style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (line.isVoided) TextDecoration.LineThrough else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (line.isVoided) {
            Text(
                text = stringResource(R.string.voided),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        MoneyText(
            cents = when (line.type) {
                EntryType.PAYMENT -> -line.amountCents
                else -> line.amountCents
            },
            style = MaterialTheme.typography.bodyLarge,
            signed = true,
            colourByDirection = !line.isVoided,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun HomePreview() {
    DeynBookTheme {
        HomeContent(
            state = HomeUiState(
                summary = ShopSummary(421_050, 12, 12_000, 2, 64_000, 3),
                today = PeriodTotals(31_000, 18_500, 24_000),
                recent = listOf(
                    RecentLine("1", "Customer One", EntryType.DEBT, 4_000, 0, false, "c1"),
                    RecentLine("2", "Customer Two", EntryType.PAYMENT, 2_500, 0, false, "c2"),
                    RecentLine("3", null, EntryType.SALE, 1_250, 0, false, null),
                ),
            ),
            bottomBar = {},
            onOpenCustomer = {},
        )
    }
}
```

Add `import androidx.compose.foundation.lazy.items` is not needed here because the
index-based `items(count, key)` overload is used.

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "Open the app on what the shop is owed today"
```

---

### Task 13: The customer list, sorted the way a shopkeeper thinks

**Files:**
- Create: `app/src/main/java/com/deynbook/app/data/CustomerSorting.kt`
- Modify: `app/src/main/java/com/deynbook/app/ui/customers/CustomersViewModel.kt`
- Modify: `app/src/main/java/com/deynbook/app/ui/customers/CustomersScreen.kt`
- Modify: `app/src/main/java/com/deynbook/app/ui/customers/AddCustomerDialog.kt` (unchanged logic, title string only)
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/deynbook/app/data/CustomerSortingTest.kt`
- Test: `app/src/test/java/com/deynbook/app/ui/customers/CustomersViewModelTest.kt`

**Interfaces:**
- Consumes: `LedgerRepository`, `CustomerStanding`, the pieces from Task 10.
- Produces:
  - `enum class CustomerSort { NAME, HIGHEST_DEBT, OLDEST_DEBT }`
  - `CustomerSorting.apply(standings: List<CustomerStanding>, sort: CustomerSort): List<CustomerStanding>`
  - `CustomersViewModel` with `search`, `sort`, `standings`, `onSearchChange`, `onSortChange`, `addCustomer`
  - `CustomersScreen(bottomBar: @Composable () -> Unit, onOpenCustomer: (String) -> Unit)`

- [ ] **Step 1: Write the failing tests**

Create `app/src/test/java/com/deynbook/app/data/CustomerSortingTest.kt`:

```kotlin
package com.deynbook.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CustomerSortingTest {

    private fun standing(name: String, balance: Long, oldest: Long?) = CustomerStanding(
        customer = Customer(id = name, name = name, phone = "", createdAt = 0),
        balanceCents = balance,
        oldestUnpaidAt = oldest,
        overdueCents = 0,
    )

    private val axmed = standing("Axmed", 1_000, 300)
    private val hodan = standing("hodan", 9_000, 100)
    private val cali = standing("Cali", -500, null)

    private fun names(sort: CustomerSort) =
        CustomerSorting.apply(listOf(axmed, hodan, cali), sort).map { it.customer.name }

    @Test
    fun `by name ignores capital letters`() {
        assertEquals(listOf("Axmed", "Cali", "hodan"), names(CustomerSort.NAME))
    }

    @Test
    fun `highest debt comes first`() {
        assertEquals(listOf("hodan", "Axmed", "Cali"), names(CustomerSort.HIGHEST_DEBT))
    }

    @Test
    fun `oldest debt comes first and settled customers go last`() {
        assertEquals(listOf("hodan", "Axmed", "Cali"), names(CustomerSort.OLDEST_DEBT))
    }

    @Test
    fun `an empty list sorts to an empty list`() {
        assertEquals(emptyList<CustomerStanding>(), CustomerSorting.apply(emptyList(), CustomerSort.NAME))
    }
}
```

Create `app/src/test/java/com/deynbook/app/ui/customers/CustomersViewModelTest.kt`:

```kotlin
package com.deynbook.app.ui.customers

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CustomersViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val now = 1_000_000L

    private val customers = listOf(
        Customer("c1", "Axmed Cali", "611111111", 0),
        Customer("c2", "Hodan Yusuf", "622222222", 0),
    )

    private val entries = listOf(
        Entry("e1", "c1", EntryType.DEBT, 1_000, "", 10),
        Entry("e2", "c2", EntryType.DEBT, 9_000, "", 20),
    )

    private fun viewModel(): CustomersViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(customers),
            entryDao = FakeEntryDao(entries),
            now = { now },
        )
        return CustomersViewModel(repository)
    }

    @Test
    fun `it lists customers with their balances`() = runTest {
        val model = viewModel()
        model.standings.collect { }
        advanceUntilIdle()
        assertEquals(2, model.standings.value?.size)
        assertEquals(1_000L, model.standings.value?.first()?.balanceCents)
    }

    @Test
    fun `searching narrows the list`() = runTest {
        val model = viewModel()
        model.standings.collect { }
        advanceUntilIdle()
        model.onSearchChange("hodan")
        advanceUntilIdle()
        assertEquals(listOf("Hodan Yusuf"), model.standings.value?.map { it.customer.name })
    }

    @Test
    fun `sorting by highest debt puts the biggest first`() = runTest {
        val model = viewModel()
        model.standings.collect { }
        advanceUntilIdle()
        model.onSortChange(CustomerSort.HIGHEST_DEBT)
        advanceUntilIdle()
        assertEquals(listOf("Hodan Yusuf", "Axmed Cali"), model.standings.value?.map { it.customer.name })
    }
}
```

- [ ] **Step 2: Run the tests and watch them fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.data.CustomerSortingTest" --tests "com.deynbook.app.ui.customers.CustomersViewModelTest"`
Expected: FAIL, unresolved reference `CustomerSorting`.

- [ ] **Step 3: Write the sorting**

Create `app/src/main/java/com/deynbook/app/data/CustomerSorting.kt`:

```kotlin
package com.deynbook.app.data

enum class CustomerSort { NAME, HIGHEST_DEBT, OLDEST_DEBT }

/**
 * Sorting happens here rather than in SQL: the age of a debt comes from the money rules,
 * and a shop's list is short enough that ordering it in memory costs nothing.
 */
object CustomerSorting {

    fun apply(standings: List<CustomerStanding>, sort: CustomerSort): List<CustomerStanding> =
        when (sort) {
            CustomerSort.NAME -> standings.sortedBy { it.customer.name.lowercase() }
            CustomerSort.HIGHEST_DEBT -> standings.sortedWith(
                compareByDescending<CustomerStanding> { it.balanceCents }
                    .thenBy { it.customer.name.lowercase() },
            )
            // A customer who owes nothing has no age, so they sit at the end.
            CustomerSort.OLDEST_DEBT -> standings.sortedWith(
                compareBy<CustomerStanding> { it.oldestUnpaidAt ?: Long.MAX_VALUE }
                    .thenBy { it.customer.name.lowercase() },
            )
        }
}
```

- [ ] **Step 4: Rewrite the view model**

Replace `app/src/main/java/com/deynbook/app/ui/customers/CustomersViewModel.kt`:

```kotlin
package com.deynbook.app.ui.customers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.CustomerSorting
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.LedgerRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CustomersViewModel(private val repository: LedgerRepository) : ViewModel() {

    private val _search = MutableStateFlow("")
    val search: StateFlow<String> = _search.asStateFlow()

    private val _sort = MutableStateFlow(CustomerSort.NAME)
    val sort: StateFlow<CustomerSort> = _sort.asStateFlow()

    /** null means "still loading", which is different from an empty list. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val standings: StateFlow<List<CustomerStanding>?> =
        combine(_search, _sort) { search, sort -> search to sort }
            .flatMapLatest { (search, sort) ->
                repository.observeStandings(search).let { flow ->
                    combine(flow, MutableStateFlow(sort)) { list, order ->
                        CustomerSorting.apply(list, order)
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onSearchChange(text: String) {
        _search.value = text
    }

    fun onSortChange(sort: CustomerSort) {
        _sort.value = sort
    }

    fun addCustomer(name: String, phone: String) {
        viewModelScope.launch { repository.addCustomer(name, phone) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                CustomersViewModel(app.ledgerRepository)
            }
        }
    }
}
```

- [ ] **Step 5: Run the tests and watch them pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.data.CustomerSortingTest" --tests "com.deynbook.app.ui.customers.CustomersViewModelTest"`
Expected: PASS, 7 tests.

- [ ] **Step 6: Add the strings**

Add to `app/src/main/res/values/strings.xml`:

```xml
    <string name="sort_by_name">Name</string>
    <string name="sort_by_highest_debt">Highest debt</string>
    <string name="sort_by_oldest_debt">Oldest debt</string>
    <string name="sort">Sort</string>
    <string name="overdue_mark">overdue</string>
```

- [ ] **Step 7: Rewrite the screen**

Replace `app/src/main/java/com/deynbook/app/ui/customers/CustomersScreen.kt`:

```kotlin
package com.deynbook.app.ui.customers

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.Customer
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.theme.DeynBookTheme
import com.deynbook.app.ui.theme.LocalMoneyColors

@Composable
fun CustomersScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: CustomersViewModel = viewModel(factory = CustomersViewModel.Factory),
) {
    val search by viewModel.search.collectAsStateWithLifecycle()
    val sort by viewModel.sort.collectAsStateWithLifecycle()
    val standings by viewModel.standings.collectAsStateWithLifecycle()

    CustomersContent(
        search = search,
        sort = sort,
        standings = standings,
        bottomBar = bottomBar,
        onSearchChange = viewModel::onSearchChange,
        onSortChange = viewModel::onSortChange,
        onAddCustomer = viewModel::addCustomer,
        onOpenCustomer = onOpenCustomer,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersContent(
    search: String,
    sort: CustomerSort,
    standings: List<CustomerStanding>?,
    bottomBar: @Composable () -> Unit,
    onSearchChange: (String) -> Unit,
    onSortChange: (CustomerSort) -> Unit,
    onAddCustomer: (name: String, phone: String) -> Unit,
    onOpenCustomer: (String) -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.customers_title)) }) },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showAddDialog = true }) {
                Text(stringResource(R.string.add_customer))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            OutlinedTextField(
                value = search,
                onValueChange = onSearchChange,
                label = { Text(stringResource(R.string.search_customers)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SortChip(CustomerSort.NAME, R.string.sort_by_name, sort, onSortChange)
                SortChip(CustomerSort.HIGHEST_DEBT, R.string.sort_by_highest_debt, sort, onSortChange)
                SortChip(CustomerSort.OLDEST_DEBT, R.string.sort_by_oldest_debt, sort, onSortChange)
            }

            LedgerRule(modifier = Modifier.padding(top = 8.dp))

            when {
                standings == null -> Unit
                standings.isEmpty() -> EmptyMessage(
                    stringResource(
                        if (search.isBlank()) R.string.no_customers else R.string.no_results,
                    ),
                )
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(standings, key = { it.customer.id }) { standing ->
                        CustomerRow(standing) { onOpenCustomer(standing.customer.id) }
                        LedgerRule()
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomerDialog(
            onDismiss = { showAddDialog = false },
            onSave = { name, phone ->
                onAddCustomer(name, phone)
                showAddDialog = false
            },
        )
    }
}

@Composable
private fun SortChip(
    value: CustomerSort,
    label: Int,
    selected: CustomerSort,
    onSortChange: (CustomerSort) -> Unit,
) {
    FilterChip(
        selected = value == selected,
        onClick = { onSortChange(value) },
        label = { Text(stringResource(label)) },
    )
}

@Composable
private fun CustomerRow(standing: CustomerStanding, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = standing.customer.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (standing.customer.phone.isNotEmpty()) {
                    Text(
                        text = standing.customer.phone,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (standing.isOverdue) {
                    Text(
                        text = stringResource(R.string.overdue_mark),
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalMoneyColors.current.owed,
                    )
                }
            }
        }
        MoneyText(
            cents = standing.balanceCents,
            style = MaterialTheme.typography.titleMedium,
            signed = standing.balanceCents != 0L,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CustomersPreview() {
    DeynBookTheme {
        CustomersContent(
            search = "",
            sort = CustomerSort.NAME,
            standings = listOf(
                CustomerStanding(
                    Customer("1", "Customer One", "610000001", 0),
                    balanceCents = 4_000,
                    oldestUnpaidAt = 1,
                    overdueCents = 4_000,
                ),
                CustomerStanding(
                    Customer("2", "Customer Two", "", 0),
                    balanceCents = -1_250,
                    oldestUnpaidAt = null,
                    overdueCents = 0,
                ),
            ),
            bottomBar = {},
            onSearchChange = {},
            onSortChange = {},
            onAddCustomer = { _, _ -> },
            onOpenCustomer = {},
        )
    }
}
```

- [ ] **Step 8: Commit**

```bash
git add -A
git commit -m "Let the customer list be sorted by debt and by age"
```

---

### Task 14: One customer's ledger

The screen where the money is actually recorded: history, adding an entry, the undo
window, voiding, paying in full, the credit limit and the shareable receipt.

**Files:**
- Modify: `app/src/main/java/com/deynbook/app/domain/Money.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/ledger/CustomerLedgerViewModel.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/ledger/CustomerLedgerScreen.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/ledger/AddEntrySheet.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Test: `app/src/test/java/com/deynbook/app/domain/MoneyTest.kt`
- Test: `app/src/test/java/com/deynbook/app/ui/ledger/CustomerLedgerViewModelTest.kt`

**Interfaces:**
- Consumes: everything from Tasks 1 to 10.
- Produces:
  - `Money.toInputText(cents: Long): String`, plain digits that `parseToCents` reads back
  - `data class PendingUndo(entryId: String, createdAt: Long)`
  - `CustomerLedgerViewModel(repository, customerId, now)` with `standing`, `entries`, `pendingUndo`, `addEntry`, `undoLast`, `clearUndo`, `voidEntry`, `setCreditLimit`
  - `CustomerLedgerScreen(customerId: String, onBack: () -> Unit)`
  - `AddEntrySheet(...)` as described in Step 7

- [ ] **Step 1: Write the failing tests**

Add to `MoneyTest`:

```kotlin
    @Test
    fun `an amount can be put back into the form it came from`() {
        listOf(1L, 5L, 1_200L, 125_050L, 100_000_000L).forEach { cents ->
            assertEquals(cents, Money.parseToCents(Money.toInputText(cents)))
        }
        assertEquals("12.50", Money.toInputText(1_250))
        assertEquals("1250.50", Money.toInputText(125_050))
    }
```

Create `app/src/test/java/com/deynbook/app/ui/ledger/CustomerLedgerViewModelTest.kt`:

```kotlin
package com.deynbook.app.ui.ledger

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.UndoWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CustomerLedgerViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val customer = Customer("c1", "Test Customer", "611111111", 0, creditLimitCents = 5_000)

    private var clock = 1_000_000L

    private val entryDao = FakeEntryDao(
        listOf(Entry("e1", "c1", EntryType.DEBT, 4_000, "Rice", 900_000)),
    )

    private fun viewModel(): CustomerLedgerViewModel {
        val repository = LedgerRepository(
            customerDao = FakeCustomerDao(listOf(customer)),
            entryDao = entryDao,
            now = { clock },
        )
        return CustomerLedgerViewModel(repository, customer.id) { clock }
    }

    @Test
    fun `it shows the balance and the history`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        model.entries.collect { }
        advanceUntilIdle()
        assertEquals(4_000L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
    }

    @Test
    fun `a bad amount is refused and nothing is written`() = runTest {
        val model = viewModel()
        model.entries.collect { }
        advanceUntilIdle()
        val error = model.addEntry(EntryType.PAYMENT, "nonsense", "", null)
        advanceUntilIdle()
        assertEquals(EntryInputError.AMOUNT_INVALID, error)
        assertEquals(1, model.entries.value?.size)
    }

    @Test
    fun `a payment is written down and lowers the balance`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        advanceUntilIdle()
        assertNull(model.addEntry(EntryType.PAYMENT, "15", "", null))
        advanceUntilIdle()
        assertEquals(2_500L, model.standing.value?.balanceCents)
    }

    @Test
    fun `a fresh entry can be undone`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        advanceUntilIdle()
        model.addEntry(EntryType.PAYMENT, "15", "", null)
        advanceUntilIdle()
        assertNotNull(model.pendingUndo.value)
        model.undoLast()
        advanceUntilIdle()
        assertEquals(4_000L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
        assertNull(model.pendingUndo.value)
    }

    @Test
    fun `an entry older than the window is not deleted by undo`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        advanceUntilIdle()
        model.addEntry(EntryType.PAYMENT, "15", "", null)
        advanceUntilIdle()
        clock += UndoWindow.MILLIS
        model.undoLast()
        advanceUntilIdle()
        assertEquals(2_500L, model.standing.value?.balanceCents)
    }

    @Test
    fun `voiding leaves the line in the history but takes it out of the balance`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        model.entries.collect { }
        advanceUntilIdle()
        model.voidEntry("e1")
        advanceUntilIdle()
        assertEquals(0L, model.standing.value?.balanceCents)
        assertEquals(1, model.entries.value?.size)
        assertTrue(model.entries.value?.first()?.voidedAt != null)
    }

    @Test
    fun `a credit limit can be set and read back`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        advanceUntilIdle()
        model.setCreditLimit("80")
        advanceUntilIdle()
        assertEquals(8_000L, model.standing.value?.customer?.creditLimitCents)
    }

    @Test
    fun `clearing a limit is allowed and means no limit`() = runTest {
        val model = viewModel()
        model.standing.collect { }
        advanceUntilIdle()
        model.setCreditLimit("")
        advanceUntilIdle()
        assertEquals(0L, model.standing.value?.customer?.creditLimitCents)
    }
}
```

- [ ] **Step 2: Run the tests and watch them fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.MoneyTest" --tests "com.deynbook.app.ui.ledger.CustomerLedgerViewModelTest"`
Expected: FAIL, unresolved references `toInputText` and `CustomerLedgerViewModel`.

- [ ] **Step 3: Add the plain amount text**

Add to `Money`:

```kotlin
    /** The plain digits for a text field: 125050 becomes "1250.50", which parses back. */
    fun toInputText(cents: Long): String {
        val positive = kotlin.math.abs(cents)
        return (positive / 100).toString() + "." + (positive % 100).toString().padStart(2, '0')
    }
```

- [ ] **Step 4: Write the view model**

Create `app/src/main/java/com/deynbook/app/ui/ledger/CustomerLedgerViewModel.kt`:

```kotlin
package com.deynbook.app.ui.ledger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.Entry
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryInput
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.UndoWindow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The entry that can still be taken back, and when it was written. */
data class PendingUndo(val entryId: String, val createdAt: Long)

class CustomerLedgerViewModel(
    private val repository: LedgerRepository,
    private val customerId: String,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    val standing: StateFlow<CustomerStanding?> = repository.observeStanding(customerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val entries: StateFlow<List<Entry>?> = repository.observeEntries(customerId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pendingUndo = MutableStateFlow<PendingUndo?>(null)
    val pendingUndo: StateFlow<PendingUndo?> = _pendingUndo.asStateFlow()

    /**
     * Checks the form and, if it is good, writes the entry. The error comes back straight
     * away so the sheet can show it without waiting for the database.
     */
    fun addEntry(
        type: EntryType,
        amountText: String,
        note: String,
        dueAt: Long?,
    ): EntryInputError? {
        val at = now()
        val error = EntryInput.validate(type, amountText, note, dueAt, at)
        if (error != null) return error

        val cents = Money.parseToCents(amountText) ?: return EntryInputError.AMOUNT_INVALID
        viewModelScope.launch {
            val id = repository.addEntry(customerId, type, cents, note, dueAt)
            _pendingUndo.value = PendingUndo(id, at)
        }
        return null
    }

    /** Only works inside the undo window. After that the line can only be voided. */
    fun undoLast() {
        val pending = _pendingUndo.value ?: return
        if (!UndoWindow.canDelete(pending.createdAt, now())) {
            _pendingUndo.value = null
            return
        }
        viewModelScope.launch {
            repository.deleteEntry(pending.entryId)
            _pendingUndo.value = null
        }
    }

    fun clearUndo() {
        _pendingUndo.value = null
    }

    fun voidEntry(id: String) {
        viewModelScope.launch { repository.voidEntry(id) }
    }

    /** An empty box clears the limit, which means the customer has none. */
    fun setCreditLimit(amountText: String) {
        val cents = if (amountText.isBlank()) 0L else Money.parseToCents(amountText) ?: return
        viewModelScope.launch { repository.setCreditLimit(customerId, cents) }
    }

    companion object {
        fun factory(customerId: String) = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                CustomerLedgerViewModel(app.ledgerRepository, customerId)
            }
        }
    }
}
```

- [ ] **Step 5: Run the tests and watch them pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.domain.MoneyTest" --tests "com.deynbook.app.ui.ledger.CustomerLedgerViewModelTest"`
Expected: PASS, 8 ledger tests and the money tests.

- [ ] **Step 6: Add the strings**

Add to `app/src/main/res/values/strings.xml`:

```xml
    <string name="add_entry">Add entry</string>
    <string name="entry_debt">Debt</string>
    <string name="entry_payment">Payment</string>
    <string name="entry_sale">Sale</string>
    <string name="amount_label">Amount</string>
    <string name="note_label">Note (optional)</string>
    <string name="due_date">Due date</string>
    <string name="no_due_date">No due date</string>
    <string name="clear_due_date">Clear due date</string>
    <string name="error_amount_invalid">Enter an amount above zero</string>
    <string name="error_note_too_long">Keep the note under 80 characters</string>
    <string name="error_due_date_not_allowed">Only a debt can have a due date</string>
    <string name="error_due_date_in_past">Pick a day that has not passed</string>
    <string name="over_limit_warning">This takes the customer past their limit of %1$s</string>
    <string name="credit_limit">Credit limit</string>
    <string name="credit_limit_room">%1$s left before the limit</string>
    <string name="no_credit_limit">No credit limit</string>
    <string name="set_credit_limit">Set credit limit</string>
    <string name="pay_full">Pay full</string>
    <string name="share_receipt">Share receipt</string>
    <string name="history">History</string>
    <string name="no_entries_yet">Nothing recorded for this customer yet.</string>
    <string name="void_entry">Void this entry</string>
    <string name="void_entry_question">Void this entry? It stays in the history, marked as void, and stops counting.</string>
    <string name="void_confirm">Void</string>
    <string name="undo">Undo</string>
    <string name="entry_saved">Entry saved</string>
    <string name="overdue_by">overdue</string>
```

- [ ] **Step 7: Write the add-entry sheet**

Create `app/src/main/java/com/deynbook/app/ui/ledger/AddEntrySheet.kt`:

```kotlin
package com.deynbook.app.ui.ledger

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.deynbook.app.R
import com.deynbook.app.domain.CreditLimit
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryInputError
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.ui.theme.LocalMoneyColors

/**
 * The sheet that records one line. It warns when a debt would take the customer past
 * their limit, but it does not block: the shopkeeper decides, not the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEntrySheet(
    types: List<EntryType>,
    initialType: EntryType,
    initialAmountText: String,
    balanceCents: Long,
    creditLimitCents: Long,
    onDismiss: () -> Unit,
    onSave: (type: EntryType, amountText: String, note: String, dueAt: Long?) -> EntryInputError?,
) {
    var type by rememberSaveable { mutableStateOf(initialType) }
    var amount by rememberSaveable { mutableStateOf(initialAmountText) }
    var note by rememberSaveable { mutableStateOf("") }
    var dueAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var error by rememberSaveable { mutableStateOf<EntryInputError?>(null) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }

    val newDebtCents = if (type == EntryType.DEBT) Money.parseToCents(amount) ?: 0L else 0L
    val overLimit = CreditLimit.wouldExceed(balanceCents, newDebtCents, creditLimitCents)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.add_entry),
                style = MaterialTheme.typography.titleLarge,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                types.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == type,
                        onClick = { type = option; error = null; if (option != EntryType.DEBT) dueAt = null },
                        shape = SegmentedButtonDefaults.itemShape(index, types.size),
                    ) {
                        Text(
                            stringResource(
                                when (option) {
                                    EntryType.DEBT -> R.string.entry_debt
                                    EntryType.PAYMENT -> R.string.entry_payment
                                    EntryType.SALE -> R.string.entry_sale
                                },
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it; error = null },
                label = { Text(stringResource(R.string.amount_label)) },
                singleLine = true,
                isError = error == EntryInputError.AMOUNT_INVALID,
                supportingText = {
                    if (error == EntryInputError.AMOUNT_INVALID) {
                        Text(stringResource(R.string.error_amount_invalid))
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it; error = null },
                label = { Text(stringResource(R.string.note_label)) },
                singleLine = true,
                isError = error == EntryInputError.NOTE_TOO_LONG,
                supportingText = {
                    if (error == EntryInputError.NOTE_TOO_LONG) {
                        Text(stringResource(R.string.error_note_too_long))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )

            if (type == EntryType.DEBT) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = { showDatePicker = true }) {
                        Text(
                            dueAt?.let { stringResource(R.string.due_date) + ": " + Dates.day(it) }
                                ?: stringResource(R.string.no_due_date),
                        )
                    }
                    if (dueAt != null) {
                        TextButton(onClick = { dueAt = null }) {
                            Text(stringResource(R.string.clear_due_date))
                        }
                    }
                }
                if (error == EntryInputError.DUE_DATE_IN_PAST) {
                    Text(
                        text = stringResource(R.string.error_due_date_in_past),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            if (overLimit) {
                Text(
                    text = stringResource(
                        R.string.over_limit_warning,
                        Money.format(creditLimitCents),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalMoneyColors.current.owed,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Button(
                    onClick = {
                        val result = onSave(type, amount, note, dueAt)
                        error = result
                        if (result == null) onDismiss()
                    },
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = dueAt)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueAt = pickerState.selectedDateMillis
                        error = null
                        showDatePicker = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        ) { DatePicker(state = pickerState) }
    }
}
```

- [ ] **Step 8: Write the ledger screen**

Create `app/src/main/java/com/deynbook/app/ui/ledger/CustomerLedgerScreen.kt`:

```kotlin
package com.deynbook.app.ui.ledger

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.Entry
import com.deynbook.app.domain.CreditLimit
import com.deynbook.app.domain.Dates
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.Receipt
import com.deynbook.app.domain.ReceiptLabels
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.theme.LocalMoneyColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerLedgerScreen(
    customerId: String,
    onBack: () -> Unit,
    viewModel: CustomerLedgerViewModel = viewModel(
        key = customerId,
        factory = CustomerLedgerViewModel.factory(customerId),
    ),
) {
    val standing by viewModel.standing.collectAsStateWithLifecycle()
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val pendingUndo by viewModel.pendingUndo.collectAsStateWithLifecycle()

    var showSheet by rememberSaveable { mutableStateOf(false) }
    var sheetAmount by rememberSaveable { mutableStateOf("") }
    var sheetType by rememberSaveable { mutableStateOf(EntryType.DEBT) }
    var voidTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var showLimitDialog by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val savedText = stringResource(R.string.entry_saved)
    val undoText = stringResource(R.string.undo)
    LaunchedEffect(pendingUndo?.entryId) {
        if (pendingUndo == null) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(message = savedText, actionLabel = undoText)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLast() else viewModel.clearUndo()
    }

    val labels = ReceiptLabels(
        sale = stringResource(R.string.entry_sale),
        debt = stringResource(R.string.entry_debt),
        payment = stringResource(R.string.entry_payment),
        owes = stringResource(R.string.owes),
        inCredit = stringResource(R.string.in_credit),
        settled = stringResource(R.string.settled),
        voided = stringResource(R.string.voided),
    )
    val shopName = stringResource(R.string.app_name)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(standing?.customer?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = backPainter(),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val current = standing
        if (current == null) {
            Column(modifier = Modifier.padding(padding)) {}
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            item { BalanceHeader(current) }
            item { LedgerRule() }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            sheetType = EntryType.DEBT
                            sheetAmount = ""
                            showSheet = true
                        },
                    ) { Text(stringResource(R.string.add_entry)) }

                    if (current.balanceCents > 0) {
                        OutlinedButton(
                            onClick = {
                                sheetType = EntryType.PAYMENT
                                sheetAmount = Money.toInputText(current.balanceCents)
                                showSheet = true
                            },
                        ) { Text(stringResource(R.string.pay_full)) }
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = { showLimitDialog = true }) {
                        Text(stringResource(R.string.set_credit_limit))
                    }
                    TextButton(
                        onClick = {
                            val text = Receipt.text(
                                shopName = shopName,
                                customerName = current.customer.name,
                                entries = entries.orEmpty().map { it.toLedgerEntry() },
                                labels = labels,
                                formatDate = { Dates.day(it) },
                            )
                            context.startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND).apply {
                                        this.type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    },
                                    shopName,
                                ),
                            )
                        },
                    ) { Text(stringResource(R.string.share_receipt)) }
                }
            }

            item { SectionHeader(stringResource(R.string.history)) }
            item { LedgerRule() }

            val lines = entries.orEmpty()
            if (lines.isEmpty()) {
                item { EmptyMessage(stringResource(R.string.no_entries_yet)) }
            } else {
                items(lines, key = { it.id }) { entry ->
                    EntryRow(entry = entry, onVoid = { voidTarget = entry.id })
                    LedgerRule()
                }
            }
        }
    }

    if (showSheet) {
        val current = standing
        AddEntrySheet(
            types = listOf(EntryType.DEBT, EntryType.PAYMENT),
            initialType = sheetType,
            initialAmountText = sheetAmount,
            balanceCents = current?.balanceCents ?: 0,
            creditLimitCents = current?.customer?.creditLimitCents ?: 0,
            onDismiss = { showSheet = false },
            onSave = viewModel::addEntry,
        )
    }

    voidTarget?.let { id ->
        AlertDialog(
            onDismissRequest = { voidTarget = null },
            title = { Text(stringResource(R.string.void_entry)) },
            text = { Text(stringResource(R.string.void_entry_question)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.voidEntry(id)
                        voidTarget = null
                    },
                ) { Text(stringResource(R.string.void_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { voidTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showLimitDialog) {
        var limitText by rememberSaveable {
            mutableStateOf(
                standing?.customer?.creditLimitCents
                    ?.takeIf { it > 0 }
                    ?.let { Money.toInputText(it) }
                    ?: "",
            )
        }
        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            title = { Text(stringResource(R.string.set_credit_limit)) },
            text = {
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it },
                    label = { Text(stringResource(R.string.credit_limit)) },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setCreditLimit(limitText)
                        showLimitDialog = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

/** The back arrow, drawn from the reports icon's sibling so no icon library is needed. */
@Composable
private fun backPainter(): Painter = painterResource(R.drawable.ic_back)

@Composable
private fun BalanceHeader(standing: CustomerStanding) {
    val room = CreditLimit.remainingCents(standing.balanceCents, standing.customer.creditLimitCents)
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        MoneyText(
            cents = standing.balanceCents,
            style = MaterialTheme.typography.displaySmall,
            signed = standing.balanceCents != 0L,
        )
        Text(
            text = stringResource(
                when {
                    standing.balanceCents > 0 -> R.string.owes
                    standing.balanceCents < 0 -> R.string.in_credit
                    else -> R.string.settled
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (standing.overdueCents > 0) {
            Text(
                text = Money.format(standing.overdueCents) + " " + stringResource(R.string.overdue_by),
                style = MaterialTheme.typography.bodySmall,
                color = LocalMoneyColors.current.owed,
            )
        }
        Text(
            text = room?.let { stringResource(R.string.credit_limit_room, Money.format(it)) }
                ?: stringResource(R.string.no_credit_limit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(entry: Entry, onVoid: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = Dates.day(entry.createdAt),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(
                    when (entry.type) {
                        EntryType.DEBT -> R.string.entry_debt
                        EntryType.PAYMENT -> R.string.entry_payment
                        EntryType.SALE -> R.string.entry_sale
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                textDecoration = if (entry.voidedAt != null) TextDecoration.LineThrough else null,
            )
            if (entry.note.isNotEmpty()) {
                Text(
                    text = entry.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entry.dueAt?.let {
                Text(
                    text = stringResource(R.string.due_date) + ": " + Dates.day(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        MoneyText(
            cents = when (entry.type) {
                EntryType.PAYMENT -> -entry.amountCents
                else -> entry.amountCents
            },
            style = MaterialTheme.typography.bodyLarge,
            signed = true,
            colourByDirection = entry.voidedAt == null,
        )
        if (entry.voidedAt == null) {
            TextButton(onClick = onVoid) { Text(stringResource(R.string.void_confirm)) }
        } else {
            Text(
                text = stringResource(R.string.voided),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}
```

Create `app/src/main/res/drawable/ic_back.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="#19467B"
    android:autoMirrored="true">
    <path
        android:fillColor="#19467B"
        android:pathData="M20,11H7.8l5.6,-5.6L12,4l-8,8l8,8l1.4,-1.4L7.8,13H20z" />
</vector>
```

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "Record money against a customer and keep the history honest

An entry can be taken back for a minute and only voided after that, and a
voided line stays on screen so the book cannot be rewritten quietly."
```

---

### Task 15: Reports, the cash sale, and the README

**Files:**
- Create: `app/src/main/java/com/deynbook/app/ui/reports/ReportsViewModel.kt`
- Create: `app/src/main/java/com/deynbook/app/ui/reports/ReportsScreen.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `README.md`
- Test: `app/src/test/java/com/deynbook/app/ui/reports/ReportsViewModelTest.kt`

**Interfaces:**
- Consumes: `LedgerRepository`, `Period`, `Report`, `CustomerSorting`.
- Produces:
  - `data class ReportsUiState(totals: PeriodTotals, topDebtors: List<CustomerStanding>)`
  - `ReportsViewModel(repository, zone, now)` with `period`, `state`, `onPeriodChange`, `addCashSale`
  - `ReportsScreen(bottomBar: @Composable () -> Unit, onOpenCustomer: (String) -> Unit)`

- [ ] **Step 1: Write the failing test**

Create `app/src/test/java/com/deynbook/app/ui/reports/ReportsViewModelTest.kt`:

```kotlin
package com.deynbook.app.ui.reports

import com.deynbook.app.MainDispatcherRule
import com.deynbook.app.data.Customer
import com.deynbook.app.data.Entry
import com.deynbook.app.data.FakeCustomerDao
import com.deynbook.app.data.FakeEntryDao
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.ReportPeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val zone = ZoneId.of("Africa/Mogadishu")
    private val now = ZonedDateTime.of(2026, 12, 28, 15, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val fiveDaysAgo = now - 5L * 24 * 60 * 60 * 1000

    private val customers = listOf(
        Customer("c1", "Small Debt", "", 0),
        Customer("c2", "Big Debt", "", 0),
    )

    private val entries = listOf(
        Entry("e1", "c1", EntryType.DEBT, 1_000, "", fiveDaysAgo),
        Entry("e2", "c2", EntryType.DEBT, 9_000, "", fiveDaysAgo),
        Entry("e3", null, EntryType.SALE, 2_000, "", now),
    )

    private fun viewModel() = ReportsViewModel(
        repository = LedgerRepository(
            customerDao = FakeCustomerDao(customers),
            entryDao = FakeEntryDao(entries),
            now = { now },
        ),
        zone = zone,
        now = { now },
    )

    @Test
    fun `today counts only today`() = runTest {
        val model = viewModel()
        model.state.collect { }
        advanceUntilIdle()
        assertEquals(2_000L, model.state.value?.totals?.salesCents)
        assertEquals(0L, model.state.value?.totals?.newDebtCents)
    }

    @Test
    fun `a wider period picks up the older debt`() = runTest {
        val model = viewModel()
        model.state.collect { }
        advanceUntilIdle()
        model.onPeriodChange(ReportPeriod.LAST_7_DAYS)
        advanceUntilIdle()
        assertEquals(10_000L, model.state.value?.totals?.newDebtCents)
        assertEquals(2_000L, model.state.value?.totals?.salesCents)
    }

    @Test
    fun `the largest debtors come first`() = runTest {
        val model = viewModel()
        model.state.collect { }
        advanceUntilIdle()
        assertEquals(
            listOf("Big Debt", "Small Debt"),
            model.state.value?.topDebtors?.map { it.customer.name },
        )
    }

    @Test
    fun `a cash sale is recorded against no customer`() = runTest {
        val model = viewModel()
        model.state.collect { }
        advanceUntilIdle()
        model.addCashSale("7.50")
        advanceUntilIdle()
        assertEquals(2_750L, model.state.value?.totals?.salesCents)
    }
}
```

- [ ] **Step 2: Run the test and watch it fail**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.ui.reports.ReportsViewModelTest"`
Expected: FAIL, unresolved reference `ReportsViewModel`.

- [ ] **Step 3: Write the view model**

Create `app/src/main/java/com/deynbook/app/ui/reports/ReportsViewModel.kt`:

```kotlin
package com.deynbook.app.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.deynbook.app.DeynBookApp
import com.deynbook.app.data.CustomerSort
import com.deynbook.app.data.CustomerSorting
import com.deynbook.app.data.CustomerStanding
import com.deynbook.app.data.LedgerRepository
import com.deynbook.app.domain.EntryType
import com.deynbook.app.domain.Money
import com.deynbook.app.domain.Period
import com.deynbook.app.domain.PeriodTotals
import com.deynbook.app.domain.Report
import com.deynbook.app.domain.ReportPeriod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId

data class ReportsUiState(
    val totals: PeriodTotals,
    val topDebtors: List<CustomerStanding>,
)

class ReportsViewModel(
    private val repository: LedgerRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val _period = MutableStateFlow(ReportPeriod.TODAY)
    val period: StateFlow<ReportPeriod> = _period.asStateFlow()

    val state: StateFlow<ReportsUiState?> = combine(
        _period,
        repository.observeAllEntries(),
        repository.observeStandings(""),
    ) { period, entries, standings ->
        ReportsUiState(
            totals = Report.totals(
                entries.map { it.toLedgerEntry() },
                Period.range(period, now(), zone),
            ),
            topDebtors = CustomerSorting.apply(standings, CustomerSort.HIGHEST_DEBT)
                .filter { it.balanceCents > 0 }
                .take(TOP_DEBTORS),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun onPeriodChange(period: ReportPeriod) {
        _period.value = period
    }

    /** A cash sale belongs to no customer, so it is recorded from here. */
    fun addCashSale(amountText: String) {
        val cents = Money.parseToCents(amountText) ?: return
        viewModelScope.launch {
            repository.addEntry(null, EntryType.SALE, cents, "", null)
        }
    }

    companion object {
        private const val TOP_DEBTORS = 5

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as DeynBookApp
                ReportsViewModel(app.ledgerRepository)
            }
        }
    }
}
```

- [ ] **Step 4: Run the test and watch it pass**

Run: `gradlew.bat testDebugUnitTest --tests "com.deynbook.app.ui.reports.ReportsViewModelTest"`
Expected: PASS, 4 tests.

- [ ] **Step 5: Add the strings**

Add to `app/src/main/res/values/strings.xml`:

```xml
    <string name="reports_title">Reports</string>
    <string name="period_today">Today</string>
    <string name="period_7_days">7 days</string>
    <string name="period_30_days">30 days</string>
    <string name="period_this_month">This month</string>
    <string name="top_debtors">Largest debts</string>
    <string name="no_debtors">Nobody owes anything.</string>
</resources>
```

(Again, add above the existing closing tag.)

- [ ] **Step 6: Write the screen**

Create `app/src/main/java/com/deynbook/app/ui/reports/ReportsScreen.kt`:

```kotlin
package com.deynbook.app.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.deynbook.app.R
import com.deynbook.app.domain.ReportPeriod
import com.deynbook.app.ui.common.EmptyMessage
import com.deynbook.app.ui.common.LedgerRule
import com.deynbook.app.ui.common.MoneyText
import com.deynbook.app.ui.common.SectionHeader
import com.deynbook.app.ui.common.StatLine

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    bottomBar: @Composable () -> Unit,
    onOpenCustomer: (String) -> Unit,
    viewModel: ReportsViewModel = viewModel(factory = ReportsViewModel.Factory),
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showSaleDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.reports_title)) }) },
        bottomBar = bottomBar,
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = { showSaleDialog = true }) {
                Text(stringResource(R.string.record_cash_sale))
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PeriodChip(ReportPeriod.TODAY, R.string.period_today, period, viewModel::onPeriodChange)
                PeriodChip(ReportPeriod.LAST_7_DAYS, R.string.period_7_days, period, viewModel::onPeriodChange)
                PeriodChip(ReportPeriod.LAST_30_DAYS, R.string.period_30_days, period, viewModel::onPeriodChange)
                PeriodChip(ReportPeriod.THIS_MONTH, R.string.period_this_month, period, viewModel::onPeriodChange)
            }

            val current = state ?: return@Column

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                item { LedgerRule() }
                item { StatLine(stringResource(R.string.sales), current.totals.salesCents) }
                item { StatLine(stringResource(R.string.payments), current.totals.paymentsCents) }
                item { StatLine(stringResource(R.string.new_debt), current.totals.newDebtCents) }
                item { LedgerRule() }
                item { StatLine(stringResource(R.string.cash_in), current.totals.netCashInCents) }

                item { SectionHeader(stringResource(R.string.top_debtors)) }
                item { LedgerRule() }
                if (current.topDebtors.isEmpty()) {
                    item { EmptyMessage(stringResource(R.string.no_debtors)) }
                } else {
                    items(current.topDebtors, key = { it.customer.id }) { standing ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenCustomer(standing.customer.id) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = standing.customer.name,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            MoneyText(
                                cents = standing.balanceCents,
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        LedgerRule()
                    }
                }
            }
        }
    }

    if (showSaleDialog) {
        var amount by rememberSaveable { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaleDialog = false },
            title = { Text(stringResource(R.string.record_cash_sale)) },
            text = {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(stringResource(R.string.amount_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.addCashSale(amount)
                        showSaleDialog = false
                    },
                ) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showSaleDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun PeriodChip(
    value: ReportPeriod,
    label: Int,
    selected: ReportPeriod,
    onPeriodChange: (ReportPeriod) -> Unit,
) {
    FilterChip(
        selected = value == selected,
        onClick = { onPeriodChange(value) },
        label = { Text(stringResource(label)) },
    )
}
```

- [ ] **Step 7: Update the README**

Rewrite the "Done" and "Planned" sections of `README.md` so they match the app:

```markdown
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
```

Also add to the "Design decisions" section:

```markdown
- **History is never rewritten.** After one minute an entry can only be voided, and the
  voided line stays visible, so the shopkeeper and the customer always see the same events.
- **Payments are not tied to particular debts.** The age of a debt is worked out by
  spending payments against debts oldest first, which needs no extra table.
```

- [ ] **Step 8: Run everything**

Run: `gradlew.bat testDebugUnitTest`
Expected: PASS, every test in the project.

Run: `gradlew.bat assembleDebug`
Expected: BUILD SUCCESSFUL.

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "Report what the shop took over a period

Sales, payments collected, new debt and cash in for today, a week, a
month, with the largest debts underneath and a cash sale recorded here
because it belongs to no customer."
```

---

## Self-review

**Spec coverage**

| Spec requirement | Task |
| --- | --- |
| Entries with debt, payment, cash sale | 8, 14, 15 |
| Due date on a debt only | 3, 8, 14 |
| Per-customer ledger with running balance | 14 |
| Undo for 60 seconds, void after | 4, 14 |
| Voided lines visible and excluded everywhere | 2, 6, 8, 14 |
| Home totals, today's takings, recent | 12 |
| Period reports and largest debts | 6, 15 |
| Pay full, overpayment to credit, receipt | 2, 7, 14 |
| Credit limit, warning, overdue list | 4, 13, 14 |
| Customer sort by name, debt, age | 13 |
| Oldest-first aging without linking rows | 2 |
| Warm paper design, no black, purple or teal | 9, 10 |
| Database version 2 with a hand-written migration | 8 |
| Money rules tested first | every task |

**Known gaps, stated rather than hidden**

- The migration from version 1 to version 2 is not covered by a test. Room migration
  tests need an instrumented device, which is outside this plan's unit-test loop. The
  migration is three `ALTER TABLE` statements and is reviewed by reading.
- Composables have no UI tests. The logic they show is tested through the view models,
  which are tested against the real repository and fake data access objects.
