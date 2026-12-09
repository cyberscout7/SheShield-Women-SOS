package com.sheshield.sos.core

/**
 * SYLLABUS: Sealed class + Generics (declaration-site variance `out T`).
 *
 * A type-safe result wrapper. Because the class is sealed, a `when` over it is
 * exhaustive and the compiler forces us to handle every case.
 */
sealed class Outcome<out T> {
    data class Success<out T>(val value: T) : Outcome<T>()
    data class Failure(val reason: String, val cause: Throwable? = null) : Outcome<Nothing>()

    val isSuccess: Boolean get() = this is Success

    fun getOrNull(): T? = (this as? Success)?.value

    /** Higher-order function: transform the success value, keep failures untouched. */
    inline fun <R> map(transform: (T) -> R): Outcome<R> = when (this) {
        is Success -> Success(transform(value))
        is Failure -> this
    }
}

/** SYLLABUS: Exception handling wrapped in a generic inline helper. */
inline fun <T> outcomeOf(block: () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (e: kotlin.coroutines.cancellation.CancellationException) {
    throw e // never swallow coroutine cancellation
} catch (e: Exception) {
    Outcome.Failure(e.message ?: e::class.java.simpleName, e)
}
