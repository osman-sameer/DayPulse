/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import com.daypulse.app.data.model.CloudRelayConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudFailoverTest {

    @Test
    fun primaryAndBackupCandidateUrlsNormalizeAndDeduplicate() {
        val cfg = CloudRelayConfig(
            enabled = true,
            serverUrl = "https://primary.example.com/",
            backupServerUrl = "backup.example.com:8787/",
            passcode = "ABC123"
        )
        assertTrue(cfg.isConfigured)
        assertTrue(cfg.hasBackup)
        assertEquals(
            listOf("https://primary.example.com", "http://backup.example.com:8787"),
            cfg.candidateUrls
        )
    }

    @Test
    fun identicalBackupIsDeduplicated() {
        val cfg = CloudRelayConfig(
            enabled = true,
            serverUrl = "https://same.example.com/",
            backupServerUrl = "https://same.example.com",
            passcode = "ABC123"
        )
        assertFalse(cfg.hasBackup)
        assertEquals(listOf("https://same.example.com"), cfg.candidateUrls)
    }

    @Test
    fun backupOnlyConfigStillWorksWhenPrimaryBlank() {
        val cfg = CloudRelayConfig(
            enabled = true,
            serverUrl = "",
            backupServerUrl = "https://aws-backup.example.com",
            passcode = "ABC123"
        )
        assertTrue(cfg.isConfigured)
        assertEquals(listOf("https://aws-backup.example.com"), cfg.candidateUrls)
    }
}
