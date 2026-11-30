package org.opencult.scale.core.database.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Arrays
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedBackupEnvelope(
    val magic: String = OpenCultBackupCrypto.MAGIC_ENCRYPTED,
    val formatVersion: Int = OpenCultBackupCrypto.FORMAT_VERSION,
    val cipher: String = OpenCultBackupCrypto.CIPHER_LABEL,
    val kdf: String = OpenCultBackupCrypto.KDF_LABEL,
    val kdfIterations: Int = OpenCultBackupCrypto.KDF_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val ciphertextBase64: String,
)

@Serializable
internal data class VerifiedBackupInner(
    val payloadSha256Hex: String,
    val bundleJson: String,
)

/**
 * Cross-device passphrase cryptography for OpenCult `.opencult` exports (`INV-61`).
 * Uses PBKDF2WithHmacSHA256 (310,000 iterations) + AES-256-GCM with explicit AAD and
 * constant-time inner SHA-256 verification. Never relies on device-bound Keystore keys so
 * backups remain portable across phone upgrades and factory resets.
 */
object OpenCultBackupCrypto {

    const val MAGIC_ENCRYPTED = "OPENCULT_BACKUP"
    const val MAGIC_PLAIN = "OPENCULT_PLAIN_BACKUP"
    const val FORMAT_VERSION = 2
    const val CIPHER_LABEL = "AES-256-GCM"
    const val KDF_LABEL = "PBKDF2WithHmacSHA256"
    const val KDF_ITERATIONS = 310_000
    const val KEY_BITS = 256
    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val MIN_PASSPHRASE_LENGTH = 6

    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private val AAD_BYTES = "OPENCULT_BACKUP_V2".toByteArray(Charsets.UTF_8)
    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun sha256Hex(text: String): String = sha256Hex(text.toByteArray(Charsets.UTF_8))

    fun encryptJsonPayload(
        bundleJson: String,
        passphrase: String,
        iterations: Int = KDF_ITERATIONS,
    ): String {
        val trimmed = passphrase
        require(trimmed.length >= MIN_PASSPHRASE_LENGTH) {
            "Backup passphrase must be at least $MIN_PASSPHRASE_LENGTH characters."
        }
        require(iterations in 100_000..2_000_000) {
            "Invalid PBKDF2 iteration count."
        }

        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val inner = VerifiedBackupInner(
            payloadSha256Hex = sha256Hex(bundleJson),
            bundleJson = bundleJson,
        )
        val innerBytes = json.encodeToString(inner).toByteArray(Charsets.UTF_8)

        val keyBytes = deriveAesKey(trimmed, salt, iterations)
        val ciphertext = try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.ENCRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(AAD_BYTES)
            cipher.doFinal(innerBytes)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }

        val encoder = Base64.getEncoder()
        val envelope = EncryptedBackupEnvelope(
            kdfIterations = iterations,
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(iv),
            ciphertextBase64 = encoder.encodeToString(ciphertext),
        )
        return json.encodeToString(envelope)
    }

    fun decryptJsonPayload(
        envelopeJson: String,
        passphrase: String,
    ): Result<String> = runCatching {
        require(passphrase.isNotEmpty()) { "Enter the backup passphrase." }
        val envelope = json.decodeFromString(EncryptedBackupEnvelope.serializer(), envelopeJson)
        require(envelope.magic == MAGIC_ENCRYPTED) { "Unsupported backup file header." }
        require(envelope.formatVersion == FORMAT_VERSION) {
            "Unsupported encrypted backup version ${envelope.formatVersion}."
        }
        require(envelope.cipher == CIPHER_LABEL && envelope.kdf == KDF_LABEL) {
            "Unsupported encryption parameters."
        }
        require(envelope.kdfIterations in 100_000..2_000_000) {
            "Rejected unsafe KDF iteration count."
        }

        val decoder = Base64.getDecoder()
        val salt = decoder.decode(envelope.saltBase64)
        val iv = decoder.decode(envelope.ivBase64)
        val ciphertext = decoder.decode(envelope.ciphertextBase64)
        require(salt.size == SALT_BYTES && iv.size == IV_BYTES && ciphertext.size > 16) {
            "Malformed encrypted backup parameters."
        }

        val keyBytes = deriveAesKey(passphrase, salt, envelope.kdfIterations)
        val plaintextBytes = try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(keyBytes, "AES"),
                GCMParameterSpec(GCM_TAG_BITS, iv),
            )
            cipher.updateAAD(AAD_BYTES)
            cipher.doFinal(ciphertext)
        } catch (err: Exception) {
            throw IllegalArgumentException("Incorrect passphrase or corrupted encrypted backup.", err)
        } finally {
            Arrays.fill(keyBytes, 0.toByte())
        }

        val inner = json.decodeFromString(
            VerifiedBackupInner.serializer(),
            String(plaintextBytes, Charsets.UTF_8),
        )
        val actualDigest = sha256Hex(inner.bundleJson).toByteArray(Charsets.UTF_8)
        val expectedDigest = inner.payloadSha256Hex.lowercase().toByteArray(Charsets.UTF_8)
        require(MessageDigest.isEqual(actualDigest, expectedDigest)) {
            "Backup checksum verification failed."
        }
        inner.bundleJson
    }

    private fun deriveAesKey(
        passphrase: String,
        salt: ByteArray,
        iterations: Int,
    ): ByteArray {
        val chars = passphrase.toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
            try {
                SecretKeyFactory.getInstance(KDF_LABEL).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        } finally {
            Arrays.fill(chars, '\u0000')
        }
    }
}
