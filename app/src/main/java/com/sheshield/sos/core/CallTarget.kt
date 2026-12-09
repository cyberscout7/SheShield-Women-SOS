package com.sheshield.sos.core

/** Who receives the automatic SOS phone call(s). */
enum class CallTarget(val label: String) {
    ALL_CONTACTS("All contacts, one after another"),
    PRIMARY_CONTACT("Primary emergency contact"),
    EMERGENCY_NUMBER("Emergency number (112)"),
}

/**
 * Picks the numbers to dial, in order. Pure function so every branch is unit-tested.
 * Contacts are expected primary-first (that is how the DAO orders them).
 * Falls back to the emergency number when there are no contacts.
 */
object CallTargetResolver {
    fun resolveAll(target: CallTarget, contactPhonesPrimaryFirst: List<String>, emergencyNumber: String): List<String> {
        val fallback = emergencyNumber.ifBlank { "112" }
        val phones = contactPhonesPrimaryFirst.filter { it.isNotBlank() }.distinct()
        return when (target) {
            CallTarget.ALL_CONTACTS -> phones.ifEmpty { listOf(fallback) }
            CallTarget.PRIMARY_CONTACT -> listOf(phones.firstOrNull() ?: fallback)
            CallTarget.EMERGENCY_NUMBER -> listOf(fallback)
        }
    }

    fun resolve(target: CallTarget, contactPhonesPrimaryFirst: List<String>, emergencyNumber: String): String =
        resolveAll(target, contactPhonesPrimaryFirst, emergencyNumber).first()
}

/**
 * Calling contacts in turn: Android can't tell whether an outgoing call was
 * answered, so we use the call length. A call that lasted [answeredAfterMillis]
 * or longer was almost certainly answered and help is talking to her, so the
 * chain stops. Shorter calls (no answer / rejected / voicemail cut) -> next contact.
 */
object CallChainPolicy {
    const val ANSWERED_AFTER_MILLIS = 45_000L
    fun shouldCallNext(callDurationMillis: Long, answeredAfterMillis: Long = ANSWERED_AFTER_MILLIS) =
        callDurationMillis < answeredAfterMillis
}
