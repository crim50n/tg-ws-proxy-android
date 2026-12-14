package dev.minios.tgwsproxy.proxy

/** A suppressed direct route is still a last resort if every fallback failed. */
internal class DirectWsCooldown(private val clock: () -> Long = ::transportClockMs) {
    private val redirects = mutableSetOf<String>()
    private val ipBlockedUntil = mutableMapOf<String, Long>()
    sealed interface Admission {
        data object Open : Admission
        data object Blocked : Admission
        class Probe(val ip: String, val retryAt: Long) : Admission
    }

    private val nextProbe = mutableMapOf<String, Admission.Probe>()

    @Synchronized
    fun suppress(dcKey: String, ip: String, redirect: Boolean) {
        val now = clock()
        if (redirect) redirects.add(dcKey) else ipBlockedUntil[ip] = now + 60 * 60_000L
        nextProbe[ip] = Admission.Probe(ip, now + PROBE_INTERVAL_MS)
    }

    @Synchronized
    fun suppressed(dcKey: String, ip: String, cfEnabled: Boolean): Boolean =
        dcKey in redirects || (cfEnabled && (ipBlockedUntil[ip] ?: Long.MIN_VALUE) > clock())

    /** Called only after fallback exhaustion. DCs sharing a redirect IP share the probe budget. */
    @Synchronized
    fun afterFallbackFailure(dcKey: String, ip: String, cfEnabled: Boolean): Admission {
        if (!suppressed(dcKey, ip, cfEnabled)) return Admission.Open
        val now = clock()
        if (now < (nextProbe[ip]?.retryAt ?: Long.MIN_VALUE)) return Admission.Blocked
        return Admission.Probe(ip, now + PROBE_INTERVAL_MS).also { nextProbe[ip] = it }
    }

    @Synchronized
    fun releaseUnstarted(probe: Admission.Probe) {
        if (nextProbe[probe.ip] === probe) nextProbe.remove(probe.ip)
    }

    @Synchronized
    fun connected(dcKey: String, ip: String) {
        redirects.remove(dcKey)
        ipBlockedUntil.remove(ip)
    }

    @Synchronized
    fun redirectedKeys() = redirects.toList()

    @Synchronized
    fun reset() {
        redirects.clear()
        ipBlockedUntil.clear()
        nextProbe.clear()
    }

    private companion object {
        const val PROBE_INTERVAL_MS = 60_000L
    }
}
