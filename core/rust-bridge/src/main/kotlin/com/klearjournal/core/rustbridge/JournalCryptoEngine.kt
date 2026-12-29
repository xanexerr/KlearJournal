package com.klearjournal.core.rustbridge

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uniffi.journal_core.decryptBackupFile as rustDecryptBackupFile
import uniffi.journal_core.encryptBackupFile as rustEncryptBackupFile
import uniffi.journal_core.engineVersion as rustEngineVersion

interface JournalCryptoEngine {
    val engineName: String
    val isNativeRust: Boolean

    suspend fun encryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long

    suspend fun decryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long
}

object JournalCryptoEngineFactory {
    fun create(): JournalCryptoEngine {
        return runCatching {
            val ver = rustEngineVersion()
            NativeRustJournalCryptoEngine(ver)
        }.getOrElse {
            UnsupportedFallbackCryptoEngine(it.message ?: "Native Rust library unavailable")
        }
    }
}

private class NativeRustJournalCryptoEngine(
    override val engineName: String,
) : JournalCryptoEngine {
    override val isNativeRust: Boolean = true

    override suspend fun encryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long =
        withContext(Dispatchers.IO) {
            rustEncryptBackupFile(inputPath, outputPath, passphrase)
        }

    override suspend fun decryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long =
        withContext(Dispatchers.IO) {
            rustDecryptBackupFile(inputPath, outputPath, passphrase)
        }
}

private class UnsupportedFallbackCryptoEngine(
    private val reason: String,
) : JournalCryptoEngine {
    override val engineName: String = "unavailable"
    override val isNativeRust: Boolean = false

    override suspend fun encryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long =
        error("Rust crypto engine unavailable: $reason")

    override suspend fun decryptBackupFile(inputPath: String, outputPath: String, passphrase: String): Long =
        error("Rust crypto engine unavailable: $reason")
}
