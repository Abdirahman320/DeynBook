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
