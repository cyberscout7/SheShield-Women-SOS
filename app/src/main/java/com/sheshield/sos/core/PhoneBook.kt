package com.sheshield.sos.core

/** One selectable phone-book number. */
data class PhoneBookEntry(val name: String, val phone: String)

/**
 * The Android phone book stores one row per number PER ACCOUNT (Google, SIM,
 * WhatsApp, Truecaller ...), so the same person shows up 3-4 times.
 * We collapse rows that have the same normalised number.
 */
object PhoneBookDedup {
    fun dedupe(rows: List<PhoneBookEntry>): List<PhoneBookEntry> =
        rows.asSequence()
            .filter { it.phone.isNotBlank() }
            .map { e -> PhoneValidator.normalize(e.phone).let { p -> PhoneBookEntry(e.name.trim().ifBlank { p }, p) } }
            .distinctBy { it.phone }
            .sortedBy { it.name.lowercase() }
            .toList()

    fun search(entries: List<PhoneBookEntry>, query: String): List<PhoneBookEntry> {
        val q = query.trim()
        if (q.isEmpty()) return entries
        val digits = q.filter(Char::isDigit)
        return entries.filter { e ->
            e.name.contains(q, ignoreCase = true) || (digits.length >= 3 && e.phone.contains(digits))
        }
    }
}
