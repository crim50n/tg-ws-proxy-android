package dev.minios.tgwsproxy.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProxyStatsTest {
    @Test
    fun resetAllClearsCurrentRun() {
        val previous = Handshakes()
        val next = Handshakes()
        ProxyStats.resetAll(previous.window)
        ProxyStats.connectionsTotal.set(12)
        ProxyStats.connectionsActive.set(3)
        ProxyStats.connectionsWs.set(8)
        ProxyStats.connectionsTcpFallback.set(2)
        ProxyStats.connectionsCfProxy.set(4)
        ProxyStats.connectionsBad.set(5)
        ProxyStats.wsErrors.set(6)
        ProxyStats.bytesUp.set(1024)
        ProxyStats.bytesDown.set(2048)
        ProxyStats.poolHits.set(7)
        ProxyStats.poolMisses.set(9)
        ProxyStats.startedAtMs = System.currentTimeMillis()
        previous.record(rejected = 20)
        assertEquals(previous.epoch, ProxyStats.snapshot().rejectedHandshakeWarningEpoch)

        ProxyStats.resetAll(next.window)
        previous.record(rejected = 20)
        assertEquals(StatsSnapshot(), ProxyStats.snapshot())

        ProxyStats.resetAll()
    }

    @Test
    fun lifetimeCountsDoNotTriggerWarning() {
        val handshakes = Handshakes()
        ProxyStats.resetAll(handshakes.window)
        ProxyStats.connectionsTotal.set(816)
        ProxyStats.connectionsBad.set(651)

        assertNull(ProxyStats.snapshot().rejectedHandshakeWarningEpoch)
        handshakes.record(rejected = 20)
        assertEquals(handshakes.epoch, ProxyStats.snapshot().rejectedHandshakeWarningEpoch)
        handshakes.connectivity.updateNetwork(42, NetworkStatus.ONLINE)

        assertEquals(
            StatsSnapshot(connectionsTotal = 816, connectionsBad = 651),
            ProxyStats.snapshot(),
        )
        ProxyStats.resetAll()
    }

    @Test
    fun warningRequiresEnoughCompletedAndRejectedHandshakes() {
        val handshakes = Handshakes()
        handshakes.record(rejected = 10, accepted = 9)

        assertNull(handshakes.window.warningEpoch())
        handshakes.record(accepted = 1)
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())

        val fewerRejections = Handshakes()
        fewerRejections.record(rejected = 9, accepted = 11)
        assertNull(fewerRejections.window.warningEpoch())
    }

    @Test
    fun warningExpiresWithoutNewHandshakes() {
        val handshakes = Handshakes()
        handshakes.record(rejected = 10)
        handshakes.now += 1
        handshakes.record(accepted = 10)

        handshakes.now = 299_999
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
        handshakes.now = 300_000
        assertNull(handshakes.window.warningEpoch())

        handshakes.record(rejected = 10)
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
        handshakes.now = 300_001
        assertNull(handshakes.window.warningEpoch())
    }

    @Test
    fun acceptedHandshakesClearWarningBelowTwentyPercent() {
        val handshakes = Handshakes()
        handshakes.record(rejected = 10, accepted = 40)

        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
        handshakes.record(accepted = 1)
        assertNull(handshakes.window.warningEpoch())
    }

    @Test
    fun warningUsesOnlyMostRecentHundredSamples() {
        val handshakes = Handshakes()
        handshakes.record(rejected = 100, accepted = 80)

        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
        // One accepted result evicts the oldest rejection: 19 of 100 remain.
        handshakes.record(accepted = 1)
        assertNull(handshakes.window.warningEpoch())

        handshakes.record(accepted = 100)
        handshakes.record(rejected = 20)
        // Counting the 101st result would dilute the rejection rate below 20%.
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
    }

    @Test
    fun networkChangeClearsWarningAndRejectsLateSamples() {
        val handshakes = Handshakes()
        val oldEpoch = handshakes.epoch
        handshakes.record(rejected = 20)
        assertEquals(oldEpoch, handshakes.window.warningEpoch())

        handshakes.connectivity.updateNetwork(42, NetworkStatus.ONLINE)
        handshakes.record(rejected = 20, epoch = oldEpoch)

        assertNull(handshakes.window.warningEpoch())
        handshakes.record(rejected = 10, accepted = 10)
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())
        handshakes.record(accepted = 100, epoch = oldEpoch)
        assertEquals(handshakes.epoch, handshakes.window.warningEpoch())

        handshakes.connectivity.stop()
        handshakes.record(rejected = 20)
        assertNull(handshakes.window.warningEpoch())
    }

    private class Handshakes {
        var now = 0L
        val connectivity = ConnectivityTracker { now }
        val window = RecentHandshakes(connectivity) { now }
        val epoch get() = connectivity.state.value.epoch

        fun record(rejected: Int = 0, accepted: Int = 0, epoch: Long = this.epoch) {
            repeat(rejected) { window.record(epoch, rejected = true) }
            repeat(accepted) { window.record(epoch, rejected = false) }
        }
    }
}
