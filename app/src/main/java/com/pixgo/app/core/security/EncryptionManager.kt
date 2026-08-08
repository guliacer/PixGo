package com.pixgo.app.core.security

import com.pixgo.app.core.logging.AppLogger
import javax.inject.Inject
import javax.inject.Singleton

data class EncryptedData(
    val ciphertext: ByteArray,
    val iv: ByteArray,
    val tag: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EncryptedData) return false
        return ciphertext.contentEquals(other.ciphertext) &&
            iv.contentEquals(other.iv) &&
            tag.contentEquals(other.tag)
    }

    override fun hashCode(): Int {
        var result = ciphertext.contentHashCode()
        result = 31 * result + iv.contentHashCode()
        result = 31 * result + tag.contentHashCode()
        return result
    }
}

@Singleton
class EncryptionManager @Inject constructor(
    private val keyStoreManager: KeyStoreManager,
    private val appLogger: AppLogger
) {
    fun initialize(keyAlias: String = KeyStoreManager.ALIAS_ENCRYPTION_KEY): Boolean {
        return try {
            val key = keyStoreManager.getOrCreateKey(keyAlias)
            if (key != null) {
                appLogger.info("EncryptionManager", "Initialized with KeyStore key: $keyAlias")
                true
            } else {
                appLogger.error("EncryptionManager", "Failed to get KeyStore key: $keyAlias")
                false
            }
        } catch (error: Exception) {
            appLogger.error("EncryptionManager", "Initialization failed: ${error.message}")
            false
        }
    }

    fun encrypt(
        plaintext: ByteArray,
        keyAlias: String = KeyStoreManager.ALIAS_ENCRYPTION_KEY
    ): EncryptedData? {
        return keyStoreManager.encryptData(plaintext, keyAlias)
    }

    fun decrypt(
        encryptedData: EncryptedData,
        keyAlias: String = KeyStoreManager.ALIAS_ENCRYPTION_KEY
    ): ByteArray? {
        return keyStoreManager.decryptData(encryptedData, keyAlias)
    }

    fun isInitialized(keyAlias: String = KeyStoreManager.ALIAS_ENCRYPTION_KEY): Boolean {
        return keyStoreManager.hasKey(keyAlias)
    }
}
