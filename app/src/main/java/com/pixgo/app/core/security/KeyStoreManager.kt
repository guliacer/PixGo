package com.pixgo.app.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.pixgo.app.core.logging.AppLogger
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class KeyStoreManager @Inject constructor(
    private val context: Context,
    private val appLogger: AppLogger
) {
    private val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private val TRANSFORMATION = "AES/GCM/NoPadding"
    private val TAG_SIZE = 128

    // 懒加载 KeyStore，避免在 Hilt Singleton 构造期同步阻塞主线程（ANR 风险）
    private val keyStore: KeyStore? by lazy {
        try {
            KeyStore.getInstance(KEYSTORE_PROVIDER).apply {
                load(null)
            }.also {
                appLogger.info("KeyStoreManager", "Android KeyStore initialized successfully")
            }
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Failed to initialize KeyStore: ${e.message}")
            null
        }
    }



    fun initialize(): Boolean {
        return keyStore != null
    }



    fun getOrCreateKey(alias: String): SecretKey? {
        return try {
            val store = keyStore ?: run {
                appLogger.error("KeyStoreManager", "KeyStore not initialized")
                return null
            }


            if (store.containsAlias(alias)) {
                val entry = store.getEntry(alias, null) as? KeyStore.SecretKeyEntry
                val key = entry?.secretKey
                if (key != null) {
                    appLogger.debug("KeyStoreManager", "Existing key loaded for alias: $alias")
                    return key
                }
            }


            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                KEYSTORE_PROVIDER
            )

            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .setRandomizedEncryptionRequired(true)
                .build()

            keyGenerator.init(spec)
            val key = keyGenerator.generateKey()

            appLogger.info("KeyStoreManager", "New key created for alias: $alias")
            key
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Failed to get or create key: ${e.message}")
            null
        }
    }



    fun encryptData(data: ByteArray, alias: String): EncryptedData? {
        val key = getOrCreateKey(alias) ?: return null

        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv

            val cipherOutput = cipher.doFinal(data)

            val ciphertext = cipherOutput.copyOfRange(0, cipherOutput.size - TAG_SIZE / 8)
            val tag = cipherOutput.copyOfRange(cipherOutput.size - TAG_SIZE / 8, cipherOutput.size)

            appLogger.debug("KeyStoreManager", "Data encrypted successfully with alias: $alias")
            EncryptedData(ciphertext, iv, tag)
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Encryption failed: ${e.message}")
            null
        }
    }



    fun decryptData(encryptedData: EncryptedData, alias: String): ByteArray? {
        val key = getOrCreateKey(alias) ?: return null

        return try {
            val cipherOutput = encryptedData.ciphertext + encryptedData.tag
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val gcmSpec = GCMParameterSpec(TAG_SIZE, encryptedData.iv)
            cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)

            val plaintext = cipher.doFinal(cipherOutput)
            appLogger.debug("KeyStoreManager", "Data decrypted successfully with alias: $alias")
            plaintext
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Decryption failed: ${e.message}")
            null
        }
    }



    fun deleteKey(alias: String): Boolean {
        return try {
            val store = keyStore ?: return false
            if (store.containsAlias(alias)) {
                store.deleteEntry(alias)
                appLogger.info("KeyStoreManager", "Key deleted for alias: $alias")
                true
            } else {
                appLogger.warning("KeyStoreManager", "Key not found for alias: $alias")
                false
            }
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Failed to delete key: ${e.message}")
            false
        }
    }



    fun hasKey(alias: String): Boolean {
        return try {
            keyStore?.containsAlias(alias) ?: false
        } catch (e: Exception) {
            appLogger.error("KeyStoreManager", "Failed to check key existence: ${e.message}")
            false
        }
    }

    companion object {


        const val ALIAS_ENCRYPTION_KEY = "pixgo_encryption_key"
        const val ALIAS_FTP_CREDENTIALS = "pixgo_ftp_credentials"
        const val ALIAS_GALLERY_OIDC = "pixgo_gallery_oidc_v1"
    }
}
