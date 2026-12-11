/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.security

import com.daypulse.app.data.model.AppLockSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerTest {

    @Test
    fun appLockDefaultsAreOff() {
        val defaults = AppLockSettings()
        assertFalse(defaults.appLockEnabled)
        assertFalse(defaults.hasPin)
        assertFalse(defaults.isAppLockActive)
        assertFalse(defaults.isChatLocked("peer-123"))
    }

    @Test
    fun pinValidationEnforcesFourToSixDigits() {
        assertFalse(AppLockManager.isValidPin(""))
        assertFalse(AppLockManager.isValidPin("123"))
        assertFalse(AppLockManager.isValidPin("1234567"))
        assertFalse(AppLockManager.isValidPin("12ab"))
        assertTrue(AppLockManager.isValidPin("1234"))
        assertTrue(AppLockManager.isValidPin("004289"))
    }

    @Test
    fun pbkdf2PinHashVerifiesAndUsesUniqueSalt() {
        val (salt1, hash1) = AppLockManager.hashPin("2468")
        val (salt2, hash2) = AppLockManager.hashPin("2468")

        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(AppLockManager.verifyPin("2468", salt1, hash1))
        assertTrue(AppLockManager.verifyPin("2468", salt2, hash2))
        assertFalse(AppLockManager.verifyPin("2469", salt1, hash1))
        assertFalse(AppLockManager.verifyPin("0000", salt1, hash1))
    }

    @Test
    fun chatLockRequiresPinAndPeerMembership() {
        val (salt, hash) = AppLockManager.hashPin("135790")
        val settings = AppLockSettings(
            appLockEnabled = false,
            pinSaltBase64 = salt,
            pinHashBase64 = hash,
            lockedPeerIds = setOf("peer-a")
        )
        assertFalse(settings.isAppLockActive)
        assertTrue(settings.isChatLocked("peer-a"))
        assertFalse(settings.isChatLocked("peer-b"))
    }
}
