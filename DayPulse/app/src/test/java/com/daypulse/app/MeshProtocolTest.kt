/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app

import com.daypulse.app.data.model.CallSignalPayload
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.FriendReminderPayload
import com.daypulse.app.data.model.MeshEnvelope
import com.daypulse.app.data.model.MeshEnvelopeType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.RepeatType
import com.daypulse.app.data.model.SharedMediaPayload
import com.daypulse.app.data.model.SharedNotePayload
import com.daypulse.app.data.model.SharedTaskPayload
import com.daypulse.app.data.model.TaskType
import com.daypulse.app.domain.RichSpanStyle
import com.daypulse.app.domain.RichTextEngine
import com.daypulse.app.domain.RichTextSpan
import com.daypulse.app.messaging.BleEnvelopeFraming
import com.daypulse.app.messaging.ImaAdpcmCodec
import com.daypulse.app.messaging.MeshCryptoEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class MeshProtocolTest {

    @Test
    fun `mesh envelope round-trips text quotes newlines and nested payload json`() {
        val noteSpansJson = RichTextEngine.serializeSpans(
            listOf(RichTextSpan(0, 4, RichSpanStyle(bold = true, highlight = true)))
        )
        val notePayload = SharedNotePayload(
            title = "Team \"Sync\"\nNotes",
            contentText = "Plan Q1\n• Review roadmap",
            spansJson = noteSpansJson,
            label = "Work",
            accentColorIndex = 2
        )
        val encodedNote = MeshProtocol.encodeSharedNote(notePayload)

        val envelope = MeshEnvelope(
            envelopeType = MeshEnvelopeType.CHAT_MESSAGE,
            messageId = "msg-123",
            senderId = "user-abc",
            senderHandle = "@alex",
            senderName = "Alex \"A\" Morgan",
            targetPeerId = "user-xyz",
            chatType = ChatMessageType.SHARED_NOTE,
            bodyText = "Shared Note: Team Sync",
            payloadJson = encodedNote,
            senderPort = 45123,
            timestampEpochMs = 1765300000000L
        )

        val wire = MeshProtocol.encodeEnvelope(envelope)
        val decoded = MeshProtocol.decodeEnvelope(wire)
        assertNotNull(decoded)
        assertEquals(envelope, decoded)

        val decodedNote = MeshProtocol.decodeSharedNote(decoded!!.payloadJson)
        assertEquals(notePayload, decodedNote)
    }

    @Test
    fun `shared task and friend reminder payloads round-trip cleanly`() {
        val date = LocalDate.of(2026, 12, 9).toEpochDay()
        val taskPayload = SharedTaskPayload(
            title = "Morning Run",
            description = "5K around the park",
            taskType = TaskType.COMPLEX,
            label = "Fitness",
            scheduledDateEpochDay = date,
            startTimeMinutes = 7 * 60,
            endTimeMinutes = 7 * 60 + 45,
            repeatType = RepeatType.WEEKDAYS,
            repeatDaysMask = 0,
            accentColorIndex = 5,
            reminderTimesCsv = "420"
        )
        val taskRestored = MeshProtocol.decodeSharedTask(MeshProtocol.encodeSharedTask(taskPayload))
        assertEquals(taskPayload, taskRestored)

        val reminderPayload = FriendReminderPayload(
            title = "Take evening meds",
            note = "Don't forget after dinner!",
            dateEpochDay = date,
            reminderTimeMinutes = 20 * 60,
            label = "Health",
            repeatType = RepeatType.DAILY
        )
        val remRestored = MeshProtocol.decodeFriendReminder(MeshProtocol.encodeFriendReminder(reminderPayload))
        assertEquals(reminderPayload, remRestored)
    }

    @Test
    fun `handle normalization strips invalid characters and adds @ prefix`() {
        assertEquals("@alex_m.99", MeshProtocol.normalizeHandle("  @@Alex_M.99! "))
        assertEquals("", MeshProtocol.normalizeHandle("   @@@   "))
    }

    @Test
    fun `vip partner handshake envelopes round-trip cleanly`() {
        val types = listOf(
            MeshEnvelopeType.VIP_REQUEST,
            MeshEnvelopeType.VIP_ACCEPT,
            MeshEnvelopeType.VIP_DECLINE,
            MeshEnvelopeType.VIP_REVOKE
        )
        for (type in types) {
            val env = MeshEnvelope(
                envelopeType = type,
                messageId = "vip-${type.name}",
                senderId = "user-1",
                senderHandle = "@user1",
                senderName = "User One",
                targetPeerId = "user-2",
                senderPort = 45200,
                timestampEpochMs = 1765300001000L
            )
            val decoded = MeshProtocol.decodeEnvelope(MeshProtocol.encodeEnvelope(env))
            assertNotNull(decoded)
            assertEquals(env, decoded)
        }
    }

    @Test
    fun `ble chunk framing splits and reassembles large unicode envelopes across 20-byte mtu`() {
        val original = MeshEnvelope(
            envelopeType = MeshEnvelopeType.CHAT_MESSAGE,
            messageId = "ble-msg-999",
            senderId = "peer-1",
            senderHandle = "@osman",
            senderName = "Osman ★",
            targetPeerId = "peer-2",
            chatType = ChatMessageType.TEXT,
            bodyText = "Hello over BLE GATT! 🚀 Testing chunked UTF-8 payload across 20-byte MTU chunks with \"quotes\" and\nnewlines.",
            senderPort = 45123,
            timestampEpochMs = 1765300009000L
        )
        val wire = MeshProtocol.encodeEnvelope(original)
        val chunks = BleEnvelopeFraming.frameToChunks(wire, maxChunkSize = 20)
        assertTrue("Expected multiple 20-byte chunks", chunks.size > 5)
        assertTrue(chunks.all { it.size <= 20 })

        val assembler = BleEnvelopeFraming.LineAssembler()
        val assembled = mutableListOf<String>()
        for (chunk in chunks) {
            assembled.addAll(assembler.append(chunk))
        }
        assertEquals(1, assembled.size)
        val decoded = MeshProtocol.decodeEnvelope(assembled.first())
        assertEquals(original, decoded)
    }

    @Test
    fun `shared media payload and binary stream framing preserve exact file bytes`() {
        val media = SharedMediaPayload(
            fileName = "quarterly_report.pdf",
            mimeType = "application/pdf",
            fileSizeBytes = 1024L * 1536L,
            localPath = "/data/user/0/com.daypulse.app/files/chat_media/doc.pdf",
            thumbnailPath = "",
            durationMs = 75_000L,
            caption = "Q4 summary"
        )
        val decodedMedia = MeshProtocol.decodeSharedMedia(MeshProtocol.encodeSharedMedia(media))
        assertEquals(media, decodedMedia)
        assertEquals("1.5 MB", MeshProtocol.formatFileSize(media.fileSizeBytes))
        assertEquals("1:15", MeshProtocol.formatDuration(media.durationMs))

        // Verify zero-buffering header line + raw binary payload framing (TCP / RFCOMM)
        val rawBinary = ByteArray(100_000) { idx -> ((idx * 31) and 0xFF).toByte() }
        val wireStream = ByteArrayOutputStream()
        val env = MeshEnvelope(
            envelopeType = MeshEnvelopeType.MEDIA_TRANSFER,
            messageId = "media-1",
            senderId = "u1",
            senderHandle = "@u1",
            senderName = "User 1",
            targetPeerId = "u2",
            chatType = ChatMessageType.SHARED_FILE,
            payloadJson = MeshProtocol.encodeSharedMedia(media.copy(fileSizeBytes = rawBinary.size.toLong()))
        )
        BleEnvelopeFraming.writeLineUtf8(wireStream, MeshProtocol.encodeEnvelope(env))
        wireStream.write(rawBinary)

        val input = ByteArrayInputStream(wireStream.toByteArray())
        val headerLine = BleEnvelopeFraming.readLineUtf8(input)
        assertNotNull(headerLine)
        val decodedEnv = MeshProtocol.decodeEnvelope(headerLine!!)
        assertEquals(env, decodedEnv)

        val receivedBinary = ByteArrayOutputStream()
        val ok = BleEnvelopeFraming.copyExactBytes(input, receivedBinary, rawBinary.size.toLong())
        assertTrue(ok)
        assertArrayEquals(rawBinary, receivedBinary.toByteArray())
    }

    @Test
    fun `ecdh p256 aes256gcm e2ee encrypts decrypts messages streams and verifies safety codes`() {
        val alice = MeshCryptoEngine.generateIdentityKeyPair()
        val bob = MeshCryptoEngine.generateIdentityKeyPair()
        val eve = MeshCryptoEngine.generateIdentityKeyPair()

        val aliceKey = MeshCryptoEngine.deriveSharedKey(alice.privateKeyBase64, bob.publicKeyBase64, "alice-1", "bob-2")
        val bobKey = MeshCryptoEngine.deriveSharedKey(bob.privateKeyBase64, alice.publicKeyBase64, "bob-2", "alice-1")
        val eveKey = MeshCryptoEngine.deriveSharedKey(eve.privateKeyBase64, bob.publicKeyBase64, "eve-3", "bob-2")
        assertNotNull(aliceKey)
        assertNotNull(bobKey)
        assertNotNull(eveKey)
        assertArrayEquals(aliceKey, bobKey)
        assertFalse(aliceKey!!.contentEquals(eveKey!!))

        // Message encryption + tamper/AAD rejection
        val secretMsg = MeshProtocol.encodeInnerChatPayload("Meet at 7pm 🔐", "{\"k\":\"v\"}")
        val cipher = MeshCryptoEngine.encryptText(secretMsg, aliceKey, aad = "msg-42|alice-1")
        assertTrue(cipher.startsWith("ENC1:"))
        assertFalse(cipher.contains("Meet at 7pm"))

        assertEquals(secretMsg, MeshCryptoEngine.decryptText(cipher, bobKey!!, aad = "msg-42|alice-1"))
        assertNull(MeshCryptoEngine.decryptText(cipher, bobKey, aad = "msg-42|wrong-sender"))
        assertNull(MeshCryptoEngine.decryptText(cipher, eveKey, aad = "msg-42|alice-1"))

        // Multi-chunk 200 KB binary video/file stream encryption + exact size check
        val plainVideo = ByteArray(200_000) { i -> ((i * 73 + 19) and 0xFF).toByte() }
        val encOut = ByteArrayOutputStream()
        assertTrue(MeshCryptoEngine.encryptStream(ByteArrayInputStream(plainVideo), encOut, aliceKey, plainVideo.size.toLong()))
        val encryptedBytes = encOut.toByteArray()
        assertEquals(MeshCryptoEngine.computeEncryptedStreamSize(plainVideo.size.toLong()), encryptedBytes.size.toLong())

        val decOut = ByteArrayOutputStream()
        assertTrue(MeshCryptoEngine.decryptStream(ByteArrayInputStream(encryptedBytes), decOut, bobKey))
        assertArrayEquals(plainVideo, decOut.toByteArray())

        // Corrupt a byte inside encrypted stream -> GCM tag check must reject
        val corrupted = encryptedBytes.copyOf()
        corrupted[corrupted.size / 2] = (corrupted[corrupted.size / 2].toInt() xor 0xFF).toByte()
        assertFalse(MeshCryptoEngine.decryptStream(ByteArrayInputStream(corrupted), ByteArrayOutputStream(), bobKey))

        // Deterministic symmetric 30-digit Safety Number
        val codeAlice = MeshCryptoEngine.computeSafetyCode(alice.publicKeyBase64, bob.publicKeyBase64)
        val codeBob = MeshCryptoEngine.computeSafetyCode(bob.publicKeyBase64, alice.publicKeyBase64)
        assertEquals(codeAlice, codeBob)
        assertEquals(6, codeAlice.split(" ").size)

        // Voice note media envelope round-trip
        val voiceEnv = MeshEnvelope(
            envelopeType = MeshEnvelopeType.MEDIA_TRANSFER,
            messageId = "vn-1",
            senderId = "alice-1",
            senderHandle = "@alice",
            senderName = "Alice",
            targetPeerId = "bob-2",
            chatType = ChatMessageType.SHARED_VOICE_NOTE,
            payloadJson = MeshProtocol.encodeSharedMedia(
                SharedMediaPayload(
                    fileName = "voice_123.m4a",
                    mimeType = "audio/mp4",
                    fileSizeBytes = 48_000L,
                    durationMs = 11_000L
                )
            ),
            senderPublicKey = alice.publicKeyBase64,
            isEncrypted = true
        )
        assertEquals(voiceEnv, MeshProtocol.decodeEnvelope(MeshProtocol.encodeEnvelope(voiceEnv)))
    }

    @Test
    fun `ima adpcm voice codec compresses 4 to 1 with high fidelity and call signals round-trip`() {
        val pcm = ShortArray(ImaAdpcmCodec.FRAME_SAMPLES) { i ->
            (kotlin.math.sin(2.0 * Math.PI * 440.0 * i / ImaAdpcmCodec.SAMPLE_RATE_HZ) * 14_000.0).toInt().toShort()
        }
        val encoded = ImaAdpcmCodec.encodeFrame(pcm)
        assertEquals(ImaAdpcmCodec.ENCODED_FRAME_BYTES, encoded.size)

        val decoded = ImaAdpcmCodec.decodeFrame(encoded)
        assertEquals(pcm.size, decoded.size)

        // Verify reconstructed waveform stays well within IMA-ADPCM quantization tolerance
        var sumAbsErr = 0L
        for (i in pcm.indices) {
            sumAbsErr += kotlin.math.abs(pcm[i].toInt() - decoded[i].toInt())
        }
        val meanAbsErr = sumAbsErr.toDouble() / pcm.size
        assertTrue("Expected low ADPCM distortion, got MAE=$meanAbsErr", meanAbsErr < 1_500.0)

        // Call signaling payload & envelope round-trip (Wi-Fi voice/video + Bluetooth LE L2CAP PSM)
        val signal = CallSignalPayload(
            callId = "call-789",
            udpAudioPort = 49152,
            transport = "WIFI",
            isVideo = true,
            tcpVideoPort = 50222,
            btL2capPsm = 135
        )
        val decodedSig = MeshProtocol.decodeCallSignal(MeshProtocol.encodeCallSignal(signal))
        assertEquals(signal, decodedSig)

        val btAccept = CallSignalPayload(
            callId = "call-bt-1",
            udpAudioPort = 0,
            transport = "BLUETOOTH",
            isVideo = false,
            btL2capPsm = 142
        )
        assertEquals(btAccept, MeshProtocol.decodeCallSignal(MeshProtocol.encodeCallSignal(btAccept)))

        val offer = MeshEnvelope(
            envelopeType = MeshEnvelopeType.CALL_OFFER,
            messageId = "call-789",
            senderId = "u1",
            senderHandle = "@u1",
            senderName = "User 1",
            targetPeerId = "u2",
            payloadJson = MeshProtocol.encodeCallSignal(signal)
        )
        assertEquals(offer, MeshProtocol.decodeEnvelope(MeshProtocol.encodeEnvelope(offer)))

        // Screen share state defaults and toggles
        val videoState = com.daypulse.app.data.model.ActiveCallState(
            callId = "call-789",
            phase = com.daypulse.app.data.model.CallPhase.ACTIVE,
            isVideoCall = true,
            isScreenSharing = true,
            remoteScreenSharing = false
        )
        assertTrue(videoState.isVisible)
        assertTrue(videoState.isScreenSharing)
        assertFalse(videoState.remoteScreenSharing)

        // Chat wallpaper default presets (4 light + 4 dark) and custom device image state
        assertEquals(4, com.daypulse.app.data.model.ChatWallpaperSettings.LIGHT_PRESETS.size)
        assertEquals(4, com.daypulse.app.data.model.ChatWallpaperSettings.DARK_PRESETS.size)
        assertTrue(com.daypulse.app.data.model.ChatWallpaperSettings.LIGHT_PRESETS.all { !it.isDark })
        assertTrue(com.daypulse.app.data.model.ChatWallpaperSettings.DARK_PRESETS.all { it.isDark })
        val customWp = com.daypulse.app.data.model.ChatWallpaperSettings(
            presetId = com.daypulse.app.data.model.ChatWallpaperSettings.CUSTOM_IMAGE_ID,
            customImagePath = "/tmp/wp.jpg"
        )
        assertTrue(customWp.isCustomImage)
        assertNull(customWp.activePreset)

        // VIP per-chat wallpaper sync payload round-trip + scoped resolution (does not affect other chats)
        val syncPayload = com.daypulse.app.data.model.VipWallpaperSyncPayload(
            presetId = "dark_aurora_dusk",
            imageBase64 = ""
        )
        assertEquals(syncPayload, MeshProtocol.decodeVipWallpaperSync(MeshProtocol.encodeVipWallpaperSync(syncPayload)))

        val globalWp = com.daypulse.app.data.model.ChatWallpaperSettings(presetId = "light_morning_mist")
        val vipFriend = com.daypulse.app.data.local.FriendEntity(
            peerId = "vip-1",
            handle = "@partner",
            displayName = "Partner",
            status = com.daypulse.app.data.model.FriendStatus.ACCEPTED,
            vipStatus = com.daypulse.app.data.model.VipStatus.VIP,
            wallpaperPresetId = "dark_aurora_dusk"
        )
        val regularFriend = com.daypulse.app.data.local.FriendEntity(
            peerId = "reg-2",
            handle = "@buddy",
            displayName = "Buddy",
            status = com.daypulse.app.data.model.FriendStatus.ACCEPTED
        )
        assertEquals("dark_aurora_dusk", vipFriend.resolvedChatWallpaper(globalWp).presetId)
        assertEquals("light_morning_mist", regularFriend.resolvedChatWallpaper(globalWp).presetId)

        // Group chat metadata & inner message codec round-trip (3+ members)
        val groupMembers = listOf(
            com.daypulse.app.data.model.GroupMember("u1", "@alice", "Alice", "pk1"),
            com.daypulse.app.data.model.GroupMember("u2", "@bob", "Bob \"B\"", "pk2"),
            com.daypulse.app.data.model.GroupMember("u3", "@cara", "Cara", "pk3")
        )
        val meta = com.daypulse.app.data.model.GroupMetaPayload(
            groupId = "grp_42",
            name = "Weekend Crew",
            creatorId = "u1",
            members = groupMembers,
            action = "CREATE"
        )
        assertEquals(meta, MeshProtocol.decodeGroupMeta(MeshProtocol.encodeGroupMeta(meta)))

        val groupMsg = com.daypulse.app.data.model.GroupMessageInnerPayload(
            groupId = "grp_42",
            groupName = "Weekend Crew",
            bodyText = "See you at 8!",
            payloadJson = "{\"k\":\"v\"}",
            membersJson = MeshProtocol.encodeGroupMembers(groupMembers)
        )
        assertEquals(groupMsg, MeshProtocol.decodeGroupMessageInner(MeshProtocol.encodeGroupMessageInner(groupMsg)))

        // Personal Cloud Server URL normalization & config checks
        val lanCfg = com.daypulse.app.data.model.CloudRelayConfig(
            enabled = true,
            serverUrl = " 192.168.1.50:8787/ ",
            passcode = "ABC123"
        )
        assertEquals("http://192.168.1.50:8787", lanCfg.normalizedBaseUrl)
        assertTrue(lanCfg.isConfigured)

        val tunnelCfg = com.daypulse.app.data.model.CloudRelayConfig(
            enabled = true,
            serverUrl = "https://daypulse.trycloudflare.com///",
            passcode = ""
        )
        assertEquals("https://daypulse.trycloudflare.com", tunnelCfg.normalizedBaseUrl)
        assertFalse(tunnelCfg.copy(enabled = false).isConfigured)
    }

    @Test
    fun `chat edit payload round-trips and enforces 5-minute edit window`() {
        val now = 1_750_000_000_000L
        val payload = com.daypulse.app.data.model.ChatEditPayload(
            targetMessageId = "msg-123",
            newBodyText = "Fixed the typo and added details!",
            editedAtEpochMs = now,
            groupId = "grp-9"
        )
        val encoded = MeshProtocol.encodeChatEdit(payload)
        assertEquals(payload, MeshProtocol.decodeChatEdit(encoded))

        // Outgoing text within 3 min and 4m59s is editable
        assertTrue(MeshProtocol.canEditMessage(com.daypulse.app.data.model.MessageDirection.OUTGOING, ChatMessageType.TEXT, now - 180_000L, now))
        assertTrue(MeshProtocol.canEditMessage(com.daypulse.app.data.model.MessageDirection.OUTGOING, ChatMessageType.TEXT, now - 299_000L, now))
        // Past 5 min is no longer editable
        assertFalse(MeshProtocol.canEditMessage(com.daypulse.app.data.model.MessageDirection.OUTGOING, ChatMessageType.TEXT, now - 301_000L, now))
        // Incoming messages or non-text messages are never editable
        assertFalse(MeshProtocol.canEditMessage(com.daypulse.app.data.model.MessageDirection.INCOMING, ChatMessageType.TEXT, now - 10_000L, now))
        assertFalse(MeshProtocol.canEditMessage(com.daypulse.app.data.model.MessageDirection.OUTGOING, ChatMessageType.SHARED_IMAGE, now - 10_000L, now))
        assertEquals("3m 0s", MeshProtocol.formatRemainingEditTime(180_000L))
    }

    @Test
    fun `shared location live updates and group trip planner round-trip with distance calculations`() {
        val now = 1_765_400_000_000L
        val marker = com.daypulse.app.data.model.SharedLocationPayload(
            latitude = 37.774929,
            longitude = -122.419418,
            label = "Golden Gate \"Meetup\"",
            note = "Near the South Vista Point\nParking lot B",
            isLive = false
        )
        assertEquals(marker, MeshProtocol.decodeSharedLocation(MeshProtocol.encodeSharedLocation(marker)))
        assertFalse(marker.isCurrentlyLive(now))

        val live = marker.copy(
            isLive = true,
            expiresAtEpochMs = now + 30 * 60_000L,
            lastUpdatedEpochMs = now,
            isStopped = false
        )
        assertEquals(live, MeshProtocol.decodeSharedLocation(MeshProtocol.encodeSharedLocation(live)))
        assertTrue(live.isCurrentlyLive(now))
        assertFalse(live.isCurrentlyLive(now + 31 * 60_000L))
        assertFalse(live.copy(isStopped = true).isCurrentlyLive(now))

        val liveUpdate = com.daypulse.app.data.model.LiveLocationUpdatePayload(
            targetMessageId = "loc-msg-1",
            latitude = 37.7810,
            longitude = -122.4110,
            updatedAtEpochMs = now + 15_000L,
            isStopped = false,
            groupId = "grp-trip-1"
        )
        assertEquals(liveUpdate, MeshProtocol.decodeLiveLocationUpdate(MeshProtocol.encodeLiveLocationUpdate(liveUpdate)))

        val stops = listOf(
            com.daypulse.app.data.model.TripStop(
                id = "s1",
                name = "Ferry Building",
                address = "1 Ferry Building, San Francisco, CA 94111",
                note = "Coffee & pastries",
                latitude = 37.7955,
                longitude = -122.3937,
                category = "Meetup",
                timeText = "Day 1 • 9:00 AM",
                addedByName = "Alex",
                lastEditedByName = "Maya",
                updatedAtEpochMs = now,
                notes = listOf(
                    com.daypulse.app.data.model.TripStopNote("n1", "Alex", "Meet by the main clock tower", now - 5_000L),
                    com.daypulse.app.data.model.TripStopNote("n2", "Maya", "Blue Bottle opens at 7am!", now)
                ),
                links = listOf(
                    com.daypulse.app.data.model.TripStopLink("l1", "Marketplace Directory", "https://www.ferrybuildingmarketplace.com", "Maya")
                ),
                media = listOf(
                    com.daypulse.app.data.model.TripStopMedia("m1", "Entrance photo", "image/jpeg", "", "ZmFrZWpwZWc=", "Alex", now)
                )
            ),
            com.daypulse.app.data.model.TripStop(
                id = "s2",
                name = "Golden Gate Park",
                address = "501 Stanyan St, San Francisco, CA 94117",
                note = "Picnic lawn",
                latitude = 37.7694,
                longitude = -122.4862,
                category = "Attraction",
                timeText = "Day 1 • 12:30 PM",
                addedByName = "Sam"
            )
        )
        val trip = com.daypulse.app.data.model.TripPlanPayload(
            groupId = "grp-trip-1",
            tripTitle = "SF Weekend Roadtrip",
            tripDateText = "Sat, Dec 12",
            tripNotes = "Bring jackets & carpool from downtown at 8:30 AM",
            stops = stops,
            updatedAtEpochMs = now,
            updatedByName = "Alex"
        )
        assertEquals(trip, MeshProtocol.decodeTripPlan(MeshProtocol.encodeTripPlan(trip)))
        assertEquals("https://example.com/menu", MeshProtocol.normalizeExternalUrl("example.com/menu"))
        assertEquals("https://maps.google.com/?q=1,2", MeshProtocol.normalizeExternalUrl("https://maps.google.com/?q=1,2"))

        val distKm = MeshProtocol.totalTripDistanceKm(stops)
        assertTrue("Expected ~8.6 km between Ferry Building and GG Park, got $distKm", distKm in 7.5..9.8)
        val formattedKm = MeshProtocol.formatDistance(distKm)
        assertTrue("Expected km & mi in '$formattedKm'", formattedKm.contains("km") && formattedKm.contains("mi"))
        assertTrue(MeshProtocol.formatDistance(0.42).endsWith("m"))
    }

    @Test
    fun `place search helper parses google maps urls coordinates and suggests categories`() {
        // Exact Google Maps !3d/!4d pin + place slug takes precedence over @ viewport coords
        val mapsUrl = "https://www.google.com/maps/place/Blue+Bottle+Coffee/@37.7900,-122.4000,15z/data=!3m1!4b1!4m6!3m5!1s0x808580!8m2!3d37.79558!4d-122.39337"
        val parsed = com.daypulse.app.messaging.PlaceSearchHelper.parseGoogleMapsUrlOrCoordinates(mapsUrl)
        assertNotNull(parsed)
        assertEquals("Blue Bottle Coffee", parsed!!.name)
        assertEquals(37.79558, parsed.latitude, 0.0001)
        assertEquals(-122.39337, parsed.longitude, 0.0001)
        assertEquals("Food", parsed.suggestedCategory)

        // ?q=lat,lng(Label) format
        val qUrl = "https://maps.google.com/?q=37.7749,-122.4194(Civic+Center+Parking)"
        val parsedQ = com.daypulse.app.messaging.PlaceSearchHelper.parseGoogleMapsUrlOrCoordinates(qUrl)
        assertNotNull(parsedQ)
        assertEquals("Civic Center Parking", parsedQ!!.name)
        assertEquals("Parking", parsedQ.suggestedCategory)

        // Raw coordinates
        val raw = com.daypulse.app.messaging.PlaceSearchHelper.parseGoogleMapsUrlOrCoordinates("40.7128, -74.0060")
        assertNotNull(raw)
        assertEquals(40.7128, raw!!.latitude, 0.0001)
        assertEquals(-74.0060, raw.longitude, 0.0001)

        // Text-only Google Maps search link extraction
        val textUrl = "https://www.google.com/maps/search/?api=1&query=Yosemite+Valley+Lodge"
        assertEquals("Yosemite Valley Lodge", com.daypulse.app.messaging.PlaceSearchHelper.extractSearchQueryFromMapsUrl(textUrl))
        assertEquals("Stay", com.daypulse.app.messaging.PlaceSearchHelper.suggestTripCategory("Yosemite Valley Lodge"))
        assertTrue(com.daypulse.app.messaging.PlaceSearchHelper.isShortGoogleMapsUrl("https://maps.app.goo.gl/abc123XYZ"))
    }
}
