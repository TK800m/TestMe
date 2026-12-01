package nl.tapo.deurbel.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap

/**
 * Protects a device against our own retries. Tapo devices block all logins for up to
 * 30 minutes after a few wrong attempts, and every new attempt during that time can
 * extend the block. So: no login while blocked, and after a refused password wait
 * before trying again on our own.
 */
object Guard {
    private val until = ConcurrentHashMap<String, Long>()
    private val reason = ConcurrentHashMap<String, String>()

    /** Default pause after a refused password (the device itself blocks ~30 min after a few). */
    const val AUTH_PAUSE_S = 15 * 60
    const val LOCKOUT_DEFAULT_S = 30 * 60

    /** Throws instead of contacting [host] while it is blocked or paused. */
    fun check(host: String) {
        val u = until[host] ?: return
        if (System.currentTimeMillis() >= u) { until.remove(host); reason.remove(host); return }
        throw TapoException(-40404, (reason[host] ?: "Even pauze") + ". Opnieuw proberen na ${hhmm(u)}.")
    }

    /** The device reported a lockout of [seconds]. */
    fun lockout(host: String, seconds: Int) =
        set(host, if (seconds > 0) seconds else LOCKOUT_DEFAULT_S,
            "De deurbel heeft inloggen tijdelijk geblokkeerd na te veel pogingen")

    /** The device refused the password: pause so we don't cause a lockout. */
    fun authRefused(host: String) =
        set(host, AUTH_PAUSE_S, "Het apparaat weigerde het wachtwoord; de app wacht om een blokkade te voorkomen")

    /** Epoch millis until which [host] is left alone, or null. */
    fun blockedUntil(host: String): Long? = until[host]?.takeIf { it > System.currentTimeMillis() }

    /**
     * User changed the password or asked for a test: allow one fresh attempt, unless the
     * device itself still blocks us (trying then would only extend the block).
     */
    fun clear(host: String) {
        if (reason[host]?.startsWith("De deurbel heeft") == true && blockedUntil(host) != null) return
        until.remove(host); reason.remove(host)
    }

    private fun set(host: String, seconds: Int, why: String) {
        val u = System.currentTimeMillis() + seconds * 1000L
        if ((until[host] ?: 0) < u) { until[host] = u; reason[host] = why }
    }

    fun hhmm(epochMs: Long): String =
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(epochMs))
}
