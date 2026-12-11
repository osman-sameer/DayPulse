/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import com.daypulse.app.data.model.ChatPrivacySettings
import com.daypulse.app.data.model.DeliveryStatus
import com.daypulse.app.data.model.MeshProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatPrivacyTest {

    @Test
    fun chatPrivacyDefaultsAreEnabled() {
        val defaults = ChatPrivacySettings()
        assertTrue(defaults.shareLastSeen)
        assertTrue(defaults.readReceiptsEnabled)
    }

    @Test
    fun deliveryStatusIncludesSentDeliveredAndRead() {
        val names = DeliveryStatus.entries.map { it.name }.toSet()
        assertTrue("SENT" in names)
        assertTrue("DELIVERED" in names)
        assertTrue("READ" in names)
    }

    @Test
    fun formatLastSeenHandlesRecentAndOlderTimestamps() {
        val now = 1_765_500_000_000L
        assertEquals("", MeshProtocol.formatLastSeen(0L, now))
        assertEquals("Last seen just now", MeshProtocol.formatLastSeen(now - 20_000L, now))
        assertEquals("Last seen 12m ago", MeshProtocol.formatLastSeen(now - 12 * 60_000L, now))
        val yesterdayLabel = MeshProtocol.formatLastSeen(now - 24 * 60 * 60_000L, now)
        assertTrue(yesterdayLabel.startsWith("Last seen yesterday at "))
    }
}
