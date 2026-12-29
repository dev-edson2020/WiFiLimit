package br.com.edson.wifilimit.domain

/** A local display mode, not OS/device management. A PIN is required before
 * supervision is enabled; the responsible adult explicitly changes either way. */
object SupervisionPolicy {
    fun restore(savedSupervised: Boolean, hasPin: Boolean): Boolean = savedSupervised && hasPin

    fun mayChangeMode(enable: Boolean, hasPin: Boolean, authorized: Boolean): Boolean =
        if (enable) hasPin && authorized else !hasPin || authorized
}

object TimeNotice {
    fun minutesRemaining(remainingMs: Long): Long =
        if (remainingMs <= 0L) 0L else ((remainingMs.coerceAtMost(86_400_000L) + 59_999L) / 60_000L)

    fun lowTime(running: Boolean, blocking: Boolean, remainingMs: Long): Boolean =
        running && !blocking && remainingMs in 1L..300_000L

    fun remainingText(remainingMs: Long): String {
        val mins = minutesRemaining(remainingMs)
        return if (mins == 1L) "Resta até 1 minuto" else "Restam $mins minutos"
    }
}
