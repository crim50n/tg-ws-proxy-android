package dev.minios.tgwsproxy.proxy

import dev.minios.tgwsproxy.proxy.DirectWsCooldown.Admission
import org.junit.Assert.*
import org.junit.Test

class DirectWsCooldownTest {
    private var now = 0L
    private val routes = DirectWsCooldown { now }
    private val ip = "192.0.2.1"

    @Test fun `shared IP can recover during cooldown without a burst of simultaneous retries`() {
        routes.suppress("2", ip, redirect = false)
        assertTrue(routes.suppressed("4", ip, true))
        assertFalse(routes.suppressed("4", ip, false))
        assertFalse(routes.suppressed("4", "192.0.2.2", true))
        now = 59_999
        assertEquals(Admission.Blocked, routes.afterFallbackFailure("2", ip, true))
        now++
        assertTrue(routes.afterFallbackFailure("4", ip, true) is Admission.Probe)
        assertEquals(Admission.Blocked, routes.afterFallbackFailure("2", ip, true))
        now += 60_000
        assertTrue(routes.afterFallbackFailure("2", ip, true) is Admission.Probe)
        routes.connected("2", ip)
        assertFalse(routes.suppressed("4", ip, true))
        assertEquals(Admission.Open, routes.afterFallbackFailure("4", ip, true))
    }

    @Test fun `unstarted dial releases only its own probe slot`() {
        routes.suppress("2", ip, redirect = false)
        now = 60_000
        val first = routes.afterFallbackFailure("2", ip, true) as Admission.Probe
        routes.releaseUnstarted(first)
        assertTrue(routes.afterFallbackFailure("4", ip, true) is Admission.Probe)
        routes.releaseUnstarted(first)
        assertEquals(Admission.Blocked, routes.afterFallbackFailure("2", ip, true))
    }

    @Test fun `failed probes do not extend the original hour or survive a network reset`() {
        routes.suppress("2", ip, redirect = false)
        now = 3_599_999
        assertTrue(routes.afterFallbackFailure("2", ip, true) is Admission.Probe)
        now++
        assertEquals(Admission.Open, routes.afterFallbackFailure("2", ip, true))
        routes.suppress("2", ip, redirect = true)
        routes.reset()
        assertFalse(routes.suppressed("2", ip, true))
    }

    @Test fun `redirect recovery is specific to the DC and media mode even without Cloudflare`() {
        routes.suppress("2m", ip, redirect = true)
        assertFalse(routes.suppressed("2", ip, false))
        assertTrue(routes.suppressed("2m", ip, false))
        now += 60_000
        assertTrue(routes.afterFallbackFailure("2m", ip, false) is Admission.Probe)
        routes.connected("2m", ip)
        assertFalse(routes.suppressed("2m", ip, false))
    }
}
