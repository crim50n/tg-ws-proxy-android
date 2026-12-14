package dev.minios.tgwsproxy.proxy

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Connection statistics tracking singleton.
 * Counters describe the current proxy run and reset on each start or restart.
 */
object ProxyStats {
    val connectionsTotal = AtomicInteger(0)
    val connectionsActive = AtomicInteger(0)
    val connectionsWs = AtomicInteger(0)
    val connectionsTcpFallback = AtomicInteger(0)
    val connectionsCfProxy = AtomicInteger(0)
    val connectionsBad = AtomicInteger(0)
    val wsErrors = AtomicInteger(0)
    val bytesUp = AtomicLong(0)
    val bytesDown = AtomicLong(0)
    val poolHits = AtomicInteger(0)
    val poolMisses = AtomicInteger(0)

    @Volatile
    private var recentHandshakes: RecentHandshakes? = null

    /** Timestamp (ms) when proxy was last started. 0 = not started. */
    @Volatile
    var startedAtMs: Long = 0L

    internal fun resetAll(recentHandshakes: RecentHandshakes? = null) {
        this.recentHandshakes = recentHandshakes
        connectionsTotal.set(0)
        connectionsActive.set(0)
        connectionsWs.set(0)
        connectionsTcpFallback.set(0)
        connectionsCfProxy.set(0)
        connectionsBad.set(0)
        wsErrors.set(0)
        bytesUp.set(0)
        bytesDown.set(0)
        poolHits.set(0)
        poolMisses.set(0)
        startedAtMs = 0L
    }

    fun snapshot(): StatsSnapshot {
        val started = startedAtMs
        val uptimeSec = if (started > 0) (System.currentTimeMillis() - started) / 1000 else 0L
        return StatsSnapshot(
            connectionsTotal = connectionsTotal.get(),
            connectionsActive = connectionsActive.get(),
            connectionsWs = connectionsWs.get(),
            connectionsTcpFallback = connectionsTcpFallback.get(),
            connectionsCfProxy = connectionsCfProxy.get(),
            connectionsBad = connectionsBad.get(),
            wsErrors = wsErrors.get(),
            bytesUp = bytesUp.get(),
            bytesDown = bytesDown.get(),
            poolHits = poolHits.get(),
            poolMisses = poolMisses.get(),
            uptimeSeconds = uptimeSec,
            rejectedHandshakeWarningEpoch = recentHandshakes?.warningEpoch(),
        )
    }

    /**
     * Pool format is hits/total where total = hits+misses,
     * or "n/a" when no pool lookups occurred.
     */
    fun formatStats(): String {
        val s = snapshot()
        val poolTotal = s.poolHits + s.poolMisses
        val poolStr = if (poolTotal > 0) "${s.poolHits}/$poolTotal" else "n/a"
        return "total=${s.connectionsTotal} active=${s.connectionsActive} " +
                "ws=${s.connectionsWs} tcp_fb=${s.connectionsTcpFallback} " +
                "cf=${s.connectionsCfProxy} bad=${s.connectionsBad} " +
                "err=${s.wsErrors} pool=$poolStr " +
                "up=${MtProtoConstants.humanBytes(s.bytesUp)} " +
                "down=${MtProtoConstants.humanBytes(s.bytesDown)}"
    }
}

data class StatsSnapshot(
    val connectionsTotal: Int = 0,
    val connectionsActive: Int = 0,
    val connectionsWs: Int = 0,
    val connectionsTcpFallback: Int = 0,
    val connectionsCfProxy: Int = 0,
    val connectionsBad: Int = 0,
    val wsErrors: Int = 0,
    val bytesUp: Long = 0,
    val bytesDown: Long = 0,
    val poolHits: Int = 0,
    val poolMisses: Int = 0,
    val uptimeSeconds: Long = 0,
    val rejectedHandshakeWarningEpoch: Long? = null,
)

/** Per-run window of complete MTProto parses, independent of the cumulative counters. */
internal class RecentHandshakes(
    private val connectivity: ConnectivityTracker,
    private val clock: () -> Long,
) {
    private data class Sample(val timeMs: Long, val rejected: Boolean)

    private val samples = ArrayDeque<Sample>()
    private var epoch = connectivity.state.value.epoch

    fun record(epoch: Long, rejected: Boolean) {
        connectivity.recordIfCurrent(epoch) {
            synchronized(this) {
                moveToEpoch(epoch)
                val now = clock()
                expire(now)
                if (samples.size == MAX_SAMPLES) samples.removeFirst()
                samples.addLast(Sample(now, rejected))
            }
        }
    }

    @Synchronized
    fun warningEpoch(): Long? {
        val current = connectivity.state.value
        // Check the tracker directly, without waiting for the server's network callback.
        moveToEpoch(current.epoch)
        if (current.stopped) return null
        expire(clock())
        val total = samples.size
        val rejected = samples.count { it.rejected }
        return epoch.takeIf { total >= 20 && rejected >= 10 && rejected * 5 >= total }
    }

    private fun moveToEpoch(currentEpoch: Long) {
        if (epoch != currentEpoch) {
            samples.clear()
            epoch = currentEpoch
        }
    }

    private fun expire(now: Long) {
        while (samples.isNotEmpty() && now - samples.first().timeMs >= MAX_AGE_MS) {
            samples.removeFirst()
        }
    }

    private companion object {
        const val MAX_SAMPLES = 100
        const val MAX_AGE_MS = 5 * 60_000L
    }
}
