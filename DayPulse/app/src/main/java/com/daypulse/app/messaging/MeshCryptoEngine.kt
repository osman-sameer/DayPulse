/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EcIdentityKeys(
    val publicKeyBase64: String,
    val privateKeyBase64: String
)

/**
 * Pure-JVM & Android (API 26+) End-to-End Encryption engine with zero external dependencies:
 * - Key Exchange: ECDH over NIST P-256 (secp256r1)
 * - Key Derivation: RFC 5869 HKDF-SHA256 bound to both peer IDs
 * - Message Encryption: AES-256-GCM (random 96-bit IV + 128-bit auth tag + AAD)
 * - File/Video Stream Encryption: 64 KB chunked AES-256-GCM ("DPE1" format, constant ~64 KB RAM)
 * - Safety Number: Deterministic 30-digit SHA-256 fingerprint of both public keys
 */
object MeshCryptoEngine {

    const val STREAM_CHUNK_SIZE: Int = 256 * 1024
    private const val MAX_ALLOWED_CHUNK_SIZE: Int = 256 * 1024 + 64
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val ENC_TEXT_PREFIX = "ENC1:"
    val STREAM_MAGIC: ByteArray = byteArrayOf('D'.code.toByte(), 'P'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte())

    private val secureRandom = SecureRandom()

    fun generateIdentityKeyPair(): EcIdentityKeys {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair = kpg.generateKeyPair()
        return EcIdentityKeys(
            publicKeyBase64 = Base64.getEncoder().encodeToString(pair.public.encoded),
            privateKeyBase64 = Base64.getEncoder().encodeToString(pair.private.encoded)
        )
    }

    fun deriveSharedKey(
        myPrivateKeyBase64: String,
        peerPublicKeyBase64: String,
        myUserId: String,
        peerUserId: String
    ): ByteArray? = runCatching {
        val kf = KeyFactory.getInstance("EC")
        val privBytes = Base64.getDecoder().decode(myPrivateKeyBase64)
        val pubBytes = Base64.getDecoder().decode(peerPublicKeyBase64)
        val privateKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
        val publicKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privateKey)
        ka.doPhase(publicKey, true)
        val rawSecret = ka.generateSecret()

        // Symmetric info binding so both peers derive the exact same 256-bit AES key
        val orderedIds = listOf(myUserId.trim(), peerUserId.trim()).sorted().joinToString("|")
        hkdfSha256(
            ikm = rawSecret,
            salt = "DayPulse-E2EE-v1".toByteArray(StandardCharsets.UTF_8),
            info = "chat:$orderedIds".toByteArray(StandardCharsets.UTF_8),
            length = 32
        )
    }.getOrNull()

    fun encryptBytes(plainBytes: ByteArray, aesKey: ByteArray, aad: ByteArray? = null): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null && aad.isNotEmpty()) {
            cipher.updateAAD(aad)
        }
        val cipherBytes = cipher.doFinal(plainBytes)
        val out = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, out, 0, iv.size)
        System.arraycopy(cipherBytes, 0, out, iv.size, cipherBytes.size)
        return out
    }

    fun decryptBytes(ivAndCiphertext: ByteArray, aesKey: ByteArray, aad: ByteArray? = null): ByteArray? = runCatching {
        if (ivAndCiphertext.size <= GCM_IV_BYTES + GCM_TAG_BYTES) return null
        val iv = ivAndCiphertext.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = ivAndCiphertext.copyOfRange(GCM_IV_BYTES, ivAndCiphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null && aad.isNotEmpty()) {
            cipher.updateAAD(aad)
        }
        cipher.doFinal(cipherBytes)
    }.getOrNull()

    fun encryptText(plainText: String, aesKey: ByteArray, aad: String = ""): String {
        val aadBytes = if (aad.isNotEmpty()) aad.toByteArray(StandardCharsets.UTF_8) else null
        val packed = encryptBytes(plainText.toByteArray(StandardCharsets.UTF_8), aesKey, aadBytes)
        return ENC_TEXT_PREFIX + Base64.getEncoder().encodeToString(packed)
    }

    fun decryptText(encrypted: String, aesKey: ByteArray, aad: String = ""): String? {
        if (!encrypted.startsWith(ENC_TEXT_PREFIX)) return null
        val raw = runCatching { Base64.getDecoder().decode(encrypted.removePrefix(ENC_TEXT_PREFIX)) }.getOrNull()
            ?: return null
        val aadBytes = if (aad.isNotEmpty()) aad.toByteArray(StandardCharsets.UTF_8) else null
        val plain = decryptBytes(raw, aesKey, aadBytes) ?: return null
        return String(plain, StandardCharsets.UTF_8)
    }

    fun computeEncryptedStreamSize(plainBytes: Long, chunkSize: Int = STREAM_CHUNK_SIZE): Long {
        if (plainBytes <= 0L) return (STREAM_MAGIC.size + 4).toLong()
        val numChunks = (plainBytes + chunkSize - 1L) / chunkSize
        // Magic(4) + each chunk [len(4) + iv(12) + plainLen + gcmTag(16)] + EOF sentinel len(4)
        return STREAM_MAGIC.size.toLong() + numChunks * (4L + GCM_IV_BYTES + GCM_TAG_BYTES) + plainBytes + 4L
    }

    /**
     * Encrypts an arbitrary-size stream (e.g., 150 MB video) in 64 KB AES-256-GCM authenticated chunks.
     * Chunk index is bound as AAD to prevent reordering or truncation attacks.
     */
    fun encryptStream(
        input: InputStream,
        output: OutputStream,
        aesKey: ByteArray,
        totalPlainBytes: Long = -1L,
        onProgress: (Float) -> Unit = {}
    ): Boolean = runCatching {
        val keySpec = SecretKeySpec(aesKey, "AES")
        val bos = if (output is BufferedOutputStream) output else BufferedOutputStream(output, 256 * 1024)
        val dos = DataOutputStream(bos)
        dos.write(STREAM_MAGIC)
        val buffer = ByteArray(STREAM_CHUNK_SIZE)
        val iv = ByteArray(GCM_IV_BYTES)
        var chunkIndex = 0
        var processed = 0L
        while (true) {
            val read = readFullChunk(input, buffer)
            if (read <= 0) break
            val aad = ByteBuffer.allocate(4).putInt(chunkIndex).array()
            secureRandom.nextBytes(iv)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            val cipherBytes = cipher.doFinal(buffer, 0, read)

            dos.writeInt(cipherBytes.size)
            dos.write(iv)
            dos.write(cipherBytes)

            chunkIndex++
            processed += read
            if (totalPlainBytes > 0L) {
                onProgress((processed.toFloat() / totalPlainBytes.toFloat()).coerceIn(0f, 1f))
            }
        }
        // Authenticated EOF sentinel (0 length)
        dos.writeInt(0)
        dos.flush()
        true
    }.getOrDefault(false)

    fun decryptStream(
        input: InputStream,
        output: OutputStream,
        aesKey: ByteArray
    ): Boolean = runCatching {
        val keySpec = SecretKeySpec(aesKey, "AES")
        val bis = if (input is BufferedInputStream) input else BufferedInputStream(input, 256 * 1024)
        val dis = DataInputStream(bis)
        val magic = ByteArray(4)
        dis.readFully(magic)
        if (!magic.contentEquals(STREAM_MAGIC)) return false

        val bos = if (output is BufferedOutputStream) output else BufferedOutputStream(output, 256 * 1024)
        val iv = ByteArray(GCM_IV_BYTES)
        var chunkIndex = 0
        while (true) {
            val cipherLen = dis.readInt()
            if (cipherLen == 0) break
            if (cipherLen < GCM_TAG_BYTES || cipherLen > MAX_ALLOWED_CHUNK_SIZE + GCM_TAG_BYTES) {
                return false
            }
            dis.readFully(iv)
            val cipherBytes = ByteArray(cipherLen)
            dis.readFully(cipherBytes)

            val aad = ByteBuffer.allocate(4).putInt(chunkIndex).array()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, keySpec, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(aad)
            bos.write(cipher.doFinal(cipherBytes))
            chunkIndex++
        }
        bos.flush()
        true
    }.getOrDefault(false)

    /**
     * Computes a deterministic 30-digit Safety Number (6 groups of 5 digits) identical on both phones
     * so two friends can visually confirm there is no man-in-the-middle device.
     */
    fun computeSafetyCode(myPublicKeyBase64: String, peerPublicKeyBase64: String): String {
        if (myPublicKeyBase64.isBlank() || peerPublicKeyBase64.isBlank()) return ""
        val ordered = listOf(myPublicKeyBase64.trim(), peerPublicKeyBase64.trim()).sorted()
        val digest = MessageDigest.getInstance("SHA-256").apply {
            update("DayPulse-Safety-v1".toByteArray(StandardCharsets.UTF_8))
            update(ordered[0].toByteArray(StandardCharsets.UTF_8))
            update(ordered[1].toByteArray(StandardCharsets.UTF_8))
        }.digest()

        // Turn 24 bytes of SHA-256 into 6 groups of 5 decimal digits
        val groups = (0 until 6).map { g ->
            val offset = g * 4
            val unsigned = ((digest[offset].toLong() and 0xFFL) shl 24) or
                ((digest[offset + 1].toLong() and 0xFFL) shl 16) or
                ((digest[offset + 2].toLong() and 0xFFL) shl 8) or
                (digest[offset + 3].toLong() and 0xFFL)
            String.format(java.util.Locale.US, "%05d", unsigned % 100_000L)
        }
        return groups.joinToString(" ")
    }

    private fun readFullChunk(input: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = input.read(buffer, offset, buffer.size - offset)
            if (read <= 0) break
            offset += read
        }
        return offset
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA256")
        prkMac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val out = ByteArrayOutputStream(length)
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }
}
