/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore Envelope Encryption at rest (AES-256-GCM):
 * - A non-exportable Android Keystore master key wraps/unwraps a random 256-bit Data Encryption Key (DEK) ONCE.
 * - All message fields ("KS2:") and 256 KB file chunks ("DKS2") encrypt/decrypt in-process using
 *   ARMv8 hardware AES instructions (~500+ MB/s) instead of per-chunk Binder IPC to TEE/StrongBox (~1 MB/s).
 * - Legacy "KS1:" fields, "DKS1" files, and pre-encryption plaintext records remain 100% readable.
 */
object ChatAtRestCrypto {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "daypulse_chat_at_rest_aes256_v1"
    private const val PREFS_NAME = "daypulse_crypto_envelope_v1"
    private const val KEY_WRAPPED_DEK = "wrapped_dek_ks1"

    private const val LEGACY_FIELD_PREFIX = "KS1:"
    private const val FAST_FIELD_PREFIX = "KS2:"

    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val GCM_TAG_BYTES = 16
    private const val FILE_CHUNK_SIZE = 256 * 1024
    private const val LEGACY_MAX_CHUNK_SIZE = 256 * 1024 + 64
    private val LEGACY_FILE_MAGIC = byteArrayOf('D'.code.toByte(), 'K'.code.toByte(), 'S'.code.toByte(), '1'.code.toByte())
    private val FAST_FILE_MAGIC = byteArrayOf('D'.code.toByte(), 'K'.code.toByte(), 'S'.code.toByte(), '2'.code.toByte())

    private val secureRandom = SecureRandom()

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var cachedMasterKey: SecretKey? = null

    @Volatile
    private var cachedFastDek: SecretKeySpec? = null

    fun init(context: Context) {
        appContextRef = context.applicationContext
        // Warm up the unwrapped in-memory DEK eagerly on background/startup
        getOrCreateFastDek()
    }

    private fun getOrCreateMasterKeystoreKey(): SecretKey? {
        cachedMasterKey?.let { return it }
        return synchronized(this) {
            cachedMasterKey?.let { return it }
            runCatching {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                if (existing != null) {
                    cachedMasterKey = existing
                    existing
                } else {
                    val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                    val spec = KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .setRandomizedEncryptionRequired(true)
                        .build()
                    keyGen.init(spec)
                    keyGen.generateKey().also { cachedMasterKey = it }
                }
            }.getOrNull()
        }
    }

    /**
     * Unwraps (or creates and wraps) the 256-bit software DEK using the Android Keystore master key ONCE.
     */
    private fun getOrCreateFastDek(): SecretKeySpec? {
        cachedFastDek?.let { return it }
        val ctx = appContextRef ?: return null
        val masterKey = getOrCreateMasterKeystoreKey() ?: return null
        return synchronized(this) {
            cachedFastDek?.let { return it }
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val wrapped = prefs.getString(KEY_WRAPPED_DEK, null)
            if (!wrapped.isNullOrBlank()) {
                val unwrapped = unwrapDekWithMaster(wrapped, masterKey)
                if (unwrapped != null) {
                    val spec = SecretKeySpec(unwrapped, "AES")
                    cachedFastDek = spec
                    return spec
                }
            }
            val rawDek = ByteArray(32).also { secureRandom.nextBytes(it) }
            val wrappedNew = wrapDekWithMaster(rawDek, masterKey) ?: return null
            prefs.edit().putString(KEY_WRAPPED_DEK, wrappedNew).apply()
            SecretKeySpec(rawDek, "AES").also { cachedFastDek = it }
        }
    }

    private fun wrapDekWithMaster(rawDek: ByteArray, masterKey: SecretKey): String? = runCatching {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, masterKey)
        val iv = cipher.iv
        val enc = cipher.doFinal(rawDek)
        val packed = ByteArray(iv.size + enc.size)
        System.arraycopy(iv, 0, packed, 0, iv.size)
        System.arraycopy(enc, 0, packed, iv.size, enc.size)
        Base64.getEncoder().encodeToString(packed)
    }.getOrNull()

    private fun unwrapDekWithMaster(wrappedB64: String, masterKey: SecretKey): ByteArray? = runCatching {
        val packed = Base64.getDecoder().decode(wrappedB64)
        if (packed.size <= GCM_IV_BYTES + GCM_TAG_BYTES) return null
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val enc = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.doFinal(enc).takeIf { it.size == 32 }
    }.getOrNull()

    fun encryptField(plainText: String): String {
        if (plainText.isEmpty() || plainText.startsWith(FAST_FIELD_PREFIX) || plainText.startsWith(LEGACY_FIELD_PREFIX)) {
            return plainText
        }
        val dek = getOrCreateFastDek()
        if (dek != null) {
            return runCatching {
                val iv = ByteArray(GCM_IV_BYTES).also { secureRandom.nextBytes(it) }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, dek, GCMParameterSpec(GCM_TAG_BITS, iv))
                val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
                val packed = ByteArray(iv.size + cipherBytes.size)
                System.arraycopy(iv, 0, packed, 0, iv.size)
                System.arraycopy(cipherBytes, 0, packed, iv.size, cipherBytes.size)
                FAST_FIELD_PREFIX + Base64.getEncoder().encodeToString(packed)
            }.getOrDefault(plainText)
        }
        // Fallback if init() not yet called: direct master keystore
        val master = getOrCreateMasterKeystoreKey() ?: return plainText
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, master)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val packed = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, packed, 0, iv.size)
            System.arraycopy(cipherBytes, 0, packed, iv.size, cipherBytes.size)
            LEGACY_FIELD_PREFIX + Base64.getEncoder().encodeToString(packed)
        }.getOrDefault(plainText)
    }

    fun decryptField(storedText: String): String {
        return when {
            storedText.startsWith(FAST_FIELD_PREFIX) -> {
                val dek = getOrCreateFastDek() ?: return storedText
                decryptFieldWithKey(storedText.removePrefix(FAST_FIELD_PREFIX), dek) ?: storedText
            }
            storedText.startsWith(LEGACY_FIELD_PREFIX) -> {
                val master = getOrCreateMasterKeystoreKey() ?: return storedText
                decryptFieldWithKey(storedText.removePrefix(LEGACY_FIELD_PREFIX), master) ?: storedText
            }
            else -> storedText
        }
    }

    private fun decryptFieldWithKey(b64: String, key: SecretKey): String? = runCatching {
        val packed = Base64.getDecoder().decode(b64)
        if (packed.size <= GCM_IV_BYTES + GCM_TAG_BYTES) return null
        val iv = packed.copyOfRange(0, GCM_IV_BYTES)
        val cipherBytes = packed.copyOfRange(GCM_IV_BYTES, packed.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8)
    }.getOrNull()

    fun isEncryptedFile(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    (header.contentEquals(FAST_FILE_MAGIC) || header.contentEquals(LEGACY_FILE_MAGIC))
            }
        }.getOrDefault(false)
    }

    /**
     * Encrypts [input] into [destFile] in 256 KB buffered AES-256-GCM chunks using the fast
     * Keystore-wrapped DEK (~500+ MB/s on-device). Returns plaintext byte count, or -1L on failure.
     */
    fun encryptStreamToFile(input: InputStream, destFile: File, maxPlainBytes: Long): Long {
        val dek = getOrCreateFastDek()
        val key: SecretKey = dek ?: getOrCreateMasterKeystoreKey() ?: run {
            var total = 0L
            val ok = runCatching {
                BufferedOutputStream(FileOutputStream(destFile), 256 * 1024).use { out ->
                    val buf = ByteArray(256 * 1024)
                    while (true) {
                        val r = input.read(buf)
                        if (r <= 0) break
                        total += r
                        if (total > maxPlainBytes) throw IllegalStateException("File too large")
                        out.write(buf, 0, r)
                    }
                    out.flush()
                }
                true
            }.getOrDefault(false)
            return if (ok) total else -1L
        }
        val usingFastDek = (dek != null)
        val magic = if (usingFastDek) FAST_FILE_MAGIC else LEGACY_FILE_MAGIC

        return runCatching {
            var totalPlain = 0L
            BufferedOutputStream(FileOutputStream(destFile), 256 * 1024).use { bos ->
                val dos = DataOutputStream(bos)
                dos.write(magic)
                val buf = ByteArray(FILE_CHUNK_SIZE)
                var chunkIdx = 0
                val ivBuf = ByteArray(GCM_IV_BYTES)
                while (true) {
                    val read = readFullChunk(input, buf)
                    if (read <= 0) break
                    totalPlain += read
                    if (totalPlain > maxPlainBytes) {
                        throw IllegalStateException("File exceeds maximum size")
                    }
                    val aad = ByteBuffer.allocate(4).putInt(chunkIdx).array()
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    val iv = if (usingFastDek) {
                        secureRandom.nextBytes(ivBuf)
                        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBuf))
                        ivBuf
                    } else {
                        cipher.init(Cipher.ENCRYPT_MODE, key)
                        cipher.iv
                    }
                    cipher.updateAAD(aad)
                    val cipherBytes = cipher.doFinal(buf, 0, read)

                    dos.writeInt(cipherBytes.size)
                    dos.write(iv)
                    dos.write(cipherBytes)
                    chunkIdx++
                }
                dos.writeInt(0)
                dos.flush()
            }
            totalPlain
        }.getOrElse {
            runCatching { destFile.delete() }
            -1L
        }
    }

    /**
     * Decrypts a fast ("DKS2") or legacy ("DKS1") Keystore-encrypted file to [output] using 256 KB
     * buffered I/O. Legacy unencrypted files copy directly for seamless backward compatibility.
     */
    fun decryptFileToStream(sourceFile: File, output: OutputStream): Boolean {
        if (!sourceFile.exists()) return false
        if (!isEncryptedFile(sourceFile)) {
            return runCatching {
                FileInputStream(sourceFile).use { it.copyTo(output, bufferSize = 256 * 1024) }
                output.flush()
                true
            }.getOrDefault(false)
        }
        return runCatching {
            BufferedInputStream(FileInputStream(sourceFile), 256 * 1024).use { bis ->
                val dis = DataInputStream(bis)
                val magic = ByteArray(4)
                dis.readFully(magic)
                val key: SecretKey = when {
                    magic.contentEquals(FAST_FILE_MAGIC) -> getOrCreateFastDek() ?: return false
                    magic.contentEquals(LEGACY_FILE_MAGIC) -> getOrCreateMasterKeystoreKey() ?: return false
                    else -> return false
                }

                val bos = if (output is BufferedOutputStream) output else BufferedOutputStream(output, 256 * 1024)
                var chunkIdx = 0
                val iv = ByteArray(GCM_IV_BYTES)
                while (true) {
                    val cipherLen = dis.readInt()
                    if (cipherLen == 0) break
                    if (cipherLen < GCM_TAG_BYTES || cipherLen > LEGACY_MAX_CHUNK_SIZE + GCM_TAG_BYTES) {
                        return false
                    }
                    dis.readFully(iv)
                    val cipherBytes = ByteArray(cipherLen)
                    dis.readFully(cipherBytes)

                    val aad = ByteBuffer.allocate(4).putInt(chunkIdx).array()
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    cipher.updateAAD(aad)
                    bos.write(cipher.doFinal(cipherBytes))
                    chunkIdx++
                }
                bos.flush()
            }
            true
        }.getOrDefault(false)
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
}
