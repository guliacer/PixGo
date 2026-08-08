package com.pixgo.app.core.security

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.logging.maskForLog
import java.security.SecureRandom
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class FtpCredentials(
    val username: String = FtpCredentialManager.DEFAULT_USERNAME,
    val password: String = "",
    val port: Int = FtpCredentialManager.DEFAULT_PORT
)

data class FtpCredentialValidation(
    val usernameError: String? = null,
    val passwordError: String? = null,
    val portError: String? = null
) {
    val isValid: Boolean
        get() = usernameError == null && passwordError == null && portError == null

    val firstError: String?
        get() = usernameError ?: passwordError ?: portError
}

interface FtpPasswordCrypto {
    fun encryptPassword(rawPassword: String): EncryptedData?
    fun decryptPassword(encryptedData: EncryptedData): String?
}

class KeyStoreFtpPasswordCrypto @Inject constructor(
    private val keyStoreManager: KeyStoreManager
) : FtpPasswordCrypto {
    override fun encryptPassword(rawPassword: String): EncryptedData? {
        return keyStoreManager.encryptData(
            "$PASSWORD_PAYLOAD_PREFIX$rawPassword".encodeToByteArray(),
            KeyStoreManager.ALIAS_FTP_CREDENTIALS
        )
    }

    override fun decryptPassword(encryptedData: EncryptedData): String? {
        return keyStoreManager.decryptData(
            encryptedData,
            KeyStoreManager.ALIAS_FTP_CREDENTIALS
        )?.decodeToString()?.let { payload ->
            payload.removePrefix(PASSWORD_PAYLOAD_PREFIX)
        }
    }

    private companion object {
        const val PASSWORD_PAYLOAD_PREFIX = "pixgo-ftp-password:v1:"
    }
}

@Singleton
class FtpCredentialManager @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val passwordCrypto: FtpPasswordCrypto,
    private val appLogger: AppLogger
) {
    private object Keys {
        val FTP_USERNAME = stringPreferencesKey("ftp_username")
        val FTP_PASSWORD_LEGACY = stringPreferencesKey("ftp_password")
        val FTP_PASSWORD_CIPHERTEXT = stringPreferencesKey("ftp_password_ciphertext")
        val FTP_PASSWORD_IV = stringPreferencesKey("ftp_password_iv")
        val FTP_PASSWORD_TAG = stringPreferencesKey("ftp_password_tag")
        val FTP_PORT = intPreferencesKey("ftp_port")
    }

    suspend fun getOrGenerateCredentials(): FtpCredentials {
        val preferences = dataStore.data.first()
        val port = normalizePort(preferences[Keys.FTP_PORT])
        val username = normalizeUsername(preferences[Keys.FTP_USERNAME])
        val encryptedPassword = preferences.readEncryptedPassword()
        val legacyPassword = preferences[Keys.FTP_PASSWORD_LEGACY]

        val password = when {
            encryptedPassword != null -> passwordCrypto.decryptPassword(encryptedPassword)
            !legacyPassword.isNullOrBlank() -> legacyPassword
            else -> null
        } ?: generateDefaultPassword()

        val credentials = FtpCredentials(username = username, password = password, port = port)
        val needsRewrite = encryptedPassword == null ||
            !legacyPassword.isNullOrBlank() ||
            preferences[Keys.FTP_USERNAME] != username ||
            preferences[Keys.FTP_PORT] != port

        if (needsRewrite) {
            protectAndSaveCredentials(credentials)
        }

        return credentials
    }

    suspend fun saveCustomCredentials(
        username: String,
        password: String,
        port: Int
    ): FtpCredentials {
        val credentials = FtpCredentials(
            username = username.trim(),
            password = password,
            port = port
        )
        validateCredentials(credentials).firstError?.let { error ->
            throw IllegalArgumentException(error)
        }
        saveCredentials(credentials)
        return credentials
    }

    suspend fun resetCredentials(): FtpCredentials {
        val credentials = FtpCredentials(
            username = DEFAULT_USERNAME,
            password = generateDefaultPassword(),
            port = DEFAULT_PORT
        )
        protectAndSaveCredentials(credentials)
        return credentials
    }

    fun getCredentialsFlow(): Flow<FtpCredentials?> {
        return dataStore.data.map { preferences ->
            val encrypted = preferences.readEncryptedPassword()
            val password = encrypted?.let(passwordCrypto::decryptPassword)
                ?: preferences[Keys.FTP_PASSWORD_LEGACY]
                ?: return@map null
            FtpCredentials(
                username = normalizeUsername(preferences[Keys.FTP_USERNAME]),
                password = password,
                port = normalizePort(preferences[Keys.FTP_PORT])
            )
        }
    }

    suspend fun savePort(port: Int) {
        dataStore.edit { preferences ->
            preferences[Keys.FTP_PORT] = normalizePort(port)
        }
    }

    private suspend fun saveCredentials(credentials: FtpCredentials) {
        val encryptedPassword = passwordCrypto.encryptPassword(credentials.password)
            ?: throw IllegalStateException("Unable to protect FTP password")

        dataStore.edit { preferences ->
            preferences[Keys.FTP_USERNAME] = credentials.username.trim()
            preferences[Keys.FTP_PASSWORD_CIPHERTEXT] = encryptedPassword.ciphertext.toBase64()
            preferences[Keys.FTP_PASSWORD_IV] = encryptedPassword.iv.toBase64()
            preferences[Keys.FTP_PASSWORD_TAG] = encryptedPassword.tag.toBase64()
            preferences[Keys.FTP_PORT] = normalizePort(credentials.port)
            preferences.remove(Keys.FTP_PASSWORD_LEGACY)
        }
        appLogger.info("FtpCredentialManager", "FTP credentials saved for user=${credentials.username.maskForLog()}")
    }

    private suspend fun protectAndSaveCredentials(credentials: FtpCredentials) {
        runCatching {
            saveCredentials(credentials)
        }.onFailure { error ->
            appLogger.warning(
                "FtpCredentialManager",
                "FTP credentials were not persisted because password protection failed: ${error.message.orEmpty()}"
            )
        }
    }

    private fun Preferences.readEncryptedPassword(): EncryptedData? {
        val ciphertext = this[Keys.FTP_PASSWORD_CIPHERTEXT]?.fromBase64OrNull() ?: return null
        val iv = this[Keys.FTP_PASSWORD_IV]?.fromBase64OrNull() ?: return null
        val tag = this[Keys.FTP_PASSWORD_TAG]?.fromBase64OrNull() ?: return null
        return EncryptedData(ciphertext = ciphertext, iv = iv, tag = tag)
    }

    companion object {
        const val DEFAULT_USERNAME = "pixgo_user"
        const val DEFAULT_PORT = 2211

        private const val GENERATED_PASSWORD_LENGTH = 16
        private const val DEFAULT_PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        private val secureRandom = SecureRandom()

        fun generateDefaultPassword(): String {
            return buildString(GENERATED_PASSWORD_LENGTH) {
                repeat(GENERATED_PASSWORD_LENGTH) {
                    append(DEFAULT_PASSWORD_ALPHABET[secureRandom.nextInt(DEFAULT_PASSWORD_ALPHABET.length)])
                }
            }
        }

        fun validateCredentials(credentials: FtpCredentials): FtpCredentialValidation {
            return FtpCredentialValidation(
                usernameError = validateUsername(credentials.username),
                passwordError = null,
                portError = validatePort(credentials.port)
            )
        }

        fun validateUsername(username: String): String? {
            val trimmed = username.trim()
            return when {
                trimmed.isBlank() -> "FTP username is required."
                trimmed.length > 48 -> "FTP username must be 48 characters or fewer."
                trimmed.any { it.isWhitespace() || it == '/' || it == '\\' || it.code < 32 } ->
                    "FTP username cannot contain spaces, path separators, or control characters."
                else -> null
            }
        }

        fun validatePassword(password: String): String? {
            return null
        }

        fun validatePort(port: Int): String? {
            return if (port in 1..65535) null else "FTP port must be between 1 and 65535."
        }

        private fun normalizeUsername(username: String?): String {
            return username?.trim()?.takeIf { validateUsername(it) == null } ?: DEFAULT_USERNAME
        }

        private fun normalizePort(port: Int?): Int {
            return port?.takeIf { validatePort(it) == null } ?: DEFAULT_PORT
        }
    }
}

private fun ByteArray.toBase64(): String = Base64.getEncoder().encodeToString(this)

private fun String.fromBase64OrNull(): ByteArray? {
    return runCatching { Base64.getDecoder().decode(this) }.getOrNull()
}
