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
