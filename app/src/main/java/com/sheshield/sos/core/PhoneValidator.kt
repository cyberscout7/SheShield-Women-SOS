package com.sheshield.sos.core

/**
 * Normalises and validates Indian phone numbers (and short helpline codes).
 * Pure Kotlin, no Android types -> fully unit-testable with JUnit.
 */
object PhoneValidator {

    private val nonDigits = Regex("[^0-9+]")

    /** "+91 98765-43210" -> "+919876543210", "09876543210" -> "+919876543210". */
    fun normalize(raw: String): String {
        val cleaned = raw.trim().replace(nonDigits, "")
        return when {
            cleaned.startsWith("+") -> cleaned
            cleaned.length == 12 && cleaned.startsWith("91") -> "+$cleaned"
            cleaned.length == 11 && cleaned.startsWith("0") -> "+91${cleaned.drop(1)}"
            cleaned.length == 10 -> "+91$cleaned"
            else -> cleaned
        }
    }

    /** Indian mobiles start with 6-9. International numbers: 8-15 digits after '+'. */
    fun isValid(raw: String): Boolean {
        val n = normalize(raw)
        return when {
            n.startsWith("+91") -> n.length == 13 && n[3] in '6'..'9' && n.drop(1).all(Char::isDigit)
            n.startsWith("+") -> n.length in 9..16 && n.drop(1).all(Char::isDigit)
            else -> false
        }
    }
}

/** SYLLABUS: Extension function on String. */
fun String.isValidPhone(): Boolean = PhoneValidator.isValid(this)
