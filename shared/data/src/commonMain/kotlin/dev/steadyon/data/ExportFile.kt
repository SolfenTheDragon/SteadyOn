package dev.steadyon.data

import com.ionspin.kotlin.crypto.LibsodiumInitializer
import com.ionspin.kotlin.crypto.aead.AeadCorrupedOrTamperedDataException
import com.ionspin.kotlin.crypto.aead.AuthenticatedEncryptionWithAssociatedData
import com.ionspin.kotlin.crypto.pwhash.PasswordHash
import com.ionspin.kotlin.crypto.pwhash.crypto_pwhash_argon2id_ALG_ARGON2ID13
import com.ionspin.kotlin.crypto.util.LibsodiumRandom
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

const val MIN_PASSPHRASE_LENGTH = 10
internal const val CONTENT_VERSION = 2

/**
 * Everything an export holds. Raise [CONTENT_VERSION] when an older app could misread it.
 *
 * Version 2 adds [limits] and [scheduleSettings]. A file without any is still written as version 1, so an older app can open it.
 */
@Serializable
internal data class ExportContent(
    // The JSON leaves out a value equal to its default, so this must stay 1: older files have no version in them.
    val version: Int = 1,
    val datasetIds: List<String>,
    val habit: HabitRow?,
    val events: List<EventRow>,
    val plans: List<PlanRow>,
    val reasons: List<ReasonRow>,
    val alerts: List<AlertRow>,
    val limits: List<DailyLimitRow> = emptyList(),
    val scheduleSettings: Map<String, String> = emptyMap(),
)

internal sealed interface OpenResult {
    data class Opened(val content: ExportContent) : OpenResult

    /** The two can't be told apart, by design of the encryption. */
    data object WrongPassphraseOrDamaged : OpenResult

    data object NotAnExport : OpenResult

    data object MadeByNewerApp : OpenResult
}

/**
 * Passphrase-encrypted file, using libsodium: Argon2id derives the key and XChaCha20-Poly1305 encrypts.
 *
 * Layout: magic (8 bytes), format (1), Argon2 passes (4), Argon2 memory in bytes (4), salt (16), nonce (24), then
 * ciphertext. The part before the ciphertext is authenticated too, so changing any byte makes opening fail.
 */
@OptIn(ExperimentalUnsignedTypes::class)
internal object ExportFile {
    private val magic = "STEADYON".encodeToByteArray()
    private const val FORMAT: Byte = 1
    private const val SALT = 16
    private const val NONCE = 24
    private const val KEY = 32
    private const val HEADER = 8 + 1 + 4 + 4 + SALT + NONCE
    private const val PASSES = 3
    private const val MEMORY = 64 * 1024 * 1024

    // A crafted file must not be able to exhaust the phone's memory or run for minutes.
    private const val MAX_PASSES = 10
    private const val MAX_MEMORY = 256 * 1024 * 1024

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun seal(content: ExportContent, passphrase: String): ByteArray {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH)
        prepare()
        val salt = LibsodiumRandom.buf(SALT)
        val nonce = LibsodiumRandom.buf(NONCE)
        val header = magic + FORMAT + bytes(PASSES) + bytes(MEMORY) + salt.toByteArray() + nonce.toByteArray()
        val plain = json.encodeToString(content).encodeToByteArray().toUByteArray()
        val key = deriveKey(passphrase, salt, PASSES, MEMORY)
        return header + AuthenticatedEncryptionWithAssociatedData
            .xChaCha20Poly1305IetfEncrypt(plain, header.toUByteArray(), nonce, key).toByteArray()
    }

    suspend fun open(file: ByteArray, passphrase: String): OpenResult {
        if (file.size < magic.size + 1 || !file.copyOf(magic.size).contentEquals(magic)) return OpenResult.NotAnExport
        if (file[magic.size] > FORMAT) return OpenResult.MadeByNewerApp
        if (file.size <= HEADER) return OpenResult.WrongPassphraseOrDamaged
        val passes = int(file, 9)
        val memory = int(file, 13)
        if (passes !in 1..MAX_PASSES || memory !in 8192..MAX_MEMORY) return OpenResult.WrongPassphraseOrDamaged
        prepare()
        val salt = file.copyOfRange(17, 17 + SALT).toUByteArray()
        val nonce = file.copyOfRange(17 + SALT, HEADER).toUByteArray()
        val plain = try {
            AuthenticatedEncryptionWithAssociatedData.xChaCha20Poly1305IetfDecrypt(
                file.copyOfRange(HEADER, file.size).toUByteArray(),
                file.copyOf(HEADER).toUByteArray(),
                nonce,
                deriveKey(passphrase, salt, passes, memory),
            )
        } catch (_: AeadCorrupedOrTamperedDataException) {
            return OpenResult.WrongPassphraseOrDamaged
        }
        return try {
            val content = json.decodeFromString<ExportContent>(plain.toByteArray().decodeToString())
            if (content.version > CONTENT_VERSION) OpenResult.MadeByNewerApp else OpenResult.Opened(content)
        } catch (_: SerializationException) {
            // Correctly decrypted but not understood, so it was written by a different version.
            OpenResult.MadeByNewerApp
        }
    }

    private suspend fun prepare() {
        if (!LibsodiumInitializer.isInitialized()) LibsodiumInitializer.initialize()
    }

    private fun deriveKey(passphrase: String, salt: UByteArray, passes: Int, memory: Int) =
        PasswordHash.pwhash(KEY, passphrase, salt, passes.toULong(), memory, crypto_pwhash_argon2id_ALG_ARGON2ID13)

    private fun bytes(value: Int) = ByteArray(4) { (value ushr (24 - 8 * it)).toByte() }

    private fun int(from: ByteArray, at: Int) = (0..3).fold(0) { acc, i -> (acc shl 8) or (from[at + i].toInt() and 0xFF) }
}
