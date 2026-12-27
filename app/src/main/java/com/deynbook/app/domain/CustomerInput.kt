package com.deynbook.app.domain

enum class CustomerInputError { NAME_REQUIRED, PHONE_INVALID }

/** Rules for the "Add customer" form. No Android code here, so it is easy to unit test. */
object CustomerInput {

    fun cleanName(name: String): String = name.trim().replace(Regex("""\s+"""), " ")

    /** Removes spaces and dashes: "61 234-5678" becomes "612345678". */
    fun cleanPhone(phone: String): String = phone.filterNot { it.isWhitespace() || it == '-' }

    fun validate(name: String, phone: String): CustomerInputError? {
        val cleanPhone = cleanPhone(phone)
        return when {
            cleanName(name).isEmpty() -> CustomerInputError.NAME_REQUIRED
            cleanPhone.isNotEmpty() && !Regex("""\+?[0-9]{7,15}""").matches(cleanPhone) ->
                CustomerInputError.PHONE_INVALID
            else -> null
        }
    }
}
