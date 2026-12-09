package com.sheshield.sos.core

/** Who receives the automatic SOS phone call. */
enum class CallTarget(val label: String) {
    PRIMARY_CONTACT("Primary emergency contact"),
    EMERGENCY_NUMBER("Emergency number (112)"),
}

/**
 * Picks the number to dial. Pure function so every branch is unit-tested.
 * Contacts are expected primary-first (that is how the DAO orders them).
 * Falls back to the emergency number when there are no contacts.
 */
object CallTargetResolver {
    fun resolve(target: CallTarget, contactPhonesPrimaryFirst: List<String>, emergencyNumber: String): String {
        val fallback = emergencyNumber.ifBlank { "112" }
        return when (target) {
            CallTarget.PRIMARY_CONTACT -> contactPhonesPrimaryFirst.firstOrNull { it.isNotBlank() } ?: fallback
            CallTarget.EMERGENCY_NUMBER -> fallback
        }
    }
}
