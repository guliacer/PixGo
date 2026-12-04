package com.pixgo.app.core.gallery

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pixgo.app.core.security.EncryptedData
import com.pixgo.app.core.security.KeyStoreManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthState

private val Context.gallerySyncDataStore: DataStore<Preferences> by preferencesDataStore(name = "pixgo_gallery_sync")

@Singleton
class GallerySyncSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val keyStoreManager: KeyStoreManager
) {
    private object Keys {
        val AUTH = stringPreferencesKey("oidc_auth_state_encrypted_v1")
        val DEVICE_ID = stringPreferencesKey("native_device_id")
        val REGISTERED_DEVICE_ID = stringPreferencesKey("gallery_device_id")
        val CURRENT_ACCOUNT_SUBJECT_HASH = stringPreferencesKey("current_account_subject_hash")
        val SELECTED_ACCOUNT_SUBJECT_HASH = stringPreferencesKey("selected_account_subject_hash")
        val SELECTED_PROJECT_ID = stringPreferencesKey("selected_project_id")
        val SELECTED_PROJECT_NAME = stringPreferencesKey("selected_project_name")
        val SELECTED_ALBUM_ID = stringPreferencesKey("selected_album_id")
        val SELECTED_ALBUM_NAME = stringPreferencesKey("selected_album_name")
        val UPLOAD_MODE = stringPreferencesKey("upload_mode")
        val ALLOW_MOBILE = androidx.datastore.preferences.core.booleanPreferencesKey("allow_mobile_uploads")
        val RAW_UPLOAD = androidx.datastore.preferences.core.booleanPreferencesKey("raw_upload_enabled")
    }

    val hasSavedSession: Flow<Boolean> = context.gallerySyncDataStore.data.map { !it[Keys.AUTH].isNullOrBlank() }
    val selectedTarget: Flow<GalleryTarget?> = context.gallerySyncDataStore.data.map { prefs ->
        val projectId = prefs[Keys.SELECTED_PROJECT_ID]
        val albumId = prefs[Keys.SELECTED_ALBUM_ID]
        val accountSubjectHash = prefs[Keys.SELECTED_ACCOUNT_SUBJECT_HASH]
        if (projectId.isNullOrBlank() || albumId.isNullOrBlank() || accountSubjectHash.isNullOrBlank()) null else GalleryTarget(
            projectId = projectId,
            projectName = prefs[Keys.SELECTED_PROJECT_NAME].orEmpty(),
            albumId = albumId,
            albumName = prefs[Keys.SELECTED_ALBUM_NAME].orEmpty(),
            accountSubjectHash = accountSubjectHash
        )
    }
    val rawUploadEnabled: Flow<Boolean> = context.gallerySyncDataStore.data.map { it[Keys.RAW_UPLOAD] ?: false }
    val allowMobileUploads: Flow<Boolean> = context.gallerySyncDataStore.data.map { it[Keys.ALLOW_MOBILE] ?: false }
    val uploadMode: Flow<GalleryUploadMode> = context.gallerySyncDataStore.data.map { prefs ->
        runCatching { GalleryUploadMode.valueOf(prefs[Keys.UPLOAD_MODE] ?: GalleryUploadMode.MANUAL.name) }
            .getOrDefault(GalleryUploadMode.MANUAL)
    }

    suspend fun saveAuthState(state: AuthState) = withContext(Dispatchers.IO) {
        val encrypted = keyStoreManager.encryptData(
            state.jsonSerializeString().toByteArray(Charsets.UTF_8),
            KeyStoreManager.ALIAS_GALLERY_OIDC
        ) ?: error("Gallery session encryption failed")
        val payload = listOf(encrypted.iv, encrypted.ciphertext, encrypted.tag).joinToString(".") {
            Base64.encodeToString(it, Base64.NO_WRAP)
        }
        context.gallerySyncDataStore.edit { it[Keys.AUTH] = payload }
    }

    suspend fun loadAuthState(): AuthState? = withContext(Dispatchers.IO) {
        val payload = context.gallerySyncDataStore.data.first()[Keys.AUTH] ?: return@withContext null
        try {
            val parts = payload.split('.')
            require(parts.size == 3)
            val clear = keyStoreManager.decryptData(
                EncryptedData(
                    ciphertext = Base64.decode(parts[1], Base64.NO_WRAP),
                    iv = Base64.decode(parts[0], Base64.NO_WRAP),
                    tag = Base64.decode(parts[2], Base64.NO_WRAP)
                ),
                KeyStoreManager.ALIAS_GALLERY_OIDC
            ) ?: return@withContext null
            AuthState.jsonDeserialize(clear.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            context.gallerySyncDataStore.edit { it.remove(Keys.AUTH) }
            null
        }
    }

    suspend fun clearSession() {
        context.gallerySyncDataStore.edit {
            it.remove(Keys.AUTH)
            it.remove(Keys.REGISTERED_DEVICE_ID)
            it.remove(Keys.CURRENT_ACCOUNT_SUBJECT_HASH)
        }
    }

    suspend fun saveCurrentAccountSubject(subject: String): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(subject.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        context.gallerySyncDataStore.edit { it[Keys.CURRENT_ACCOUNT_SUBJECT_HASH] = hash }
        return hash
    }

    suspend fun currentAccountSubjectHash(): String? =
        context.gallerySyncDataStore.data.first()[Keys.CURRENT_ACCOUNT_SUBJECT_HASH]

    suspend fun clearSelectedTargetIfAccountChanged(accountSubjectHash: String) {
        context.gallerySyncDataStore.edit { prefs ->
            if (prefs[Keys.SELECTED_ACCOUNT_SUBJECT_HASH] != accountSubjectHash) {
                clearSelectedTarget(prefs)
            }
        }
    }
    suspend fun getOrCreateClientDeviceId(): String {
        val existing = context.gallerySyncDataStore.data.first()[Keys.DEVICE_ID]
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        var result = generated
        context.gallerySyncDataStore.edit { prefs ->
            result = prefs[Keys.DEVICE_ID] ?: generated
            prefs[Keys.DEVICE_ID] = result
        }
        return result
    }

    suspend fun getRegisteredDeviceId(): String? = context.gallerySyncDataStore.data.first()[Keys.REGISTERED_DEVICE_ID]

    suspend fun clearRegisteredDeviceId() {
        context.gallerySyncDataStore.edit { it.remove(Keys.REGISTERED_DEVICE_ID) }
    }

    suspend fun saveRegisteredDeviceId(deviceId: String) {
        context.gallerySyncDataStore.edit { it[Keys.REGISTERED_DEVICE_ID] = deviceId }
    }

    suspend fun setSelectedTarget(target: GalleryTarget) {
        context.gallerySyncDataStore.edit {
            it[Keys.SELECTED_ACCOUNT_SUBJECT_HASH] = target.accountSubjectHash
            it[Keys.SELECTED_PROJECT_ID] = target.projectId
            it[Keys.SELECTED_PROJECT_NAME] = target.projectName
            it[Keys.SELECTED_ALBUM_ID] = target.albumId
            it[Keys.SELECTED_ALBUM_NAME] = target.albumName
        }
    }

    suspend fun clearSelectedTarget() {
        context.gallerySyncDataStore.edit { clearSelectedTarget(it) }
    }

    private fun clearSelectedTarget(preferences: androidx.datastore.preferences.core.MutablePreferences) {
        preferences.remove(Keys.SELECTED_ACCOUNT_SUBJECT_HASH)
        preferences.remove(Keys.SELECTED_PROJECT_ID)
        preferences.remove(Keys.SELECTED_PROJECT_NAME)
        preferences.remove(Keys.SELECTED_ALBUM_ID)
        preferences.remove(Keys.SELECTED_ALBUM_NAME)
    }

    suspend fun setAllowMobileUploads(enabled: Boolean) {
        context.gallerySyncDataStore.edit { it[Keys.ALLOW_MOBILE] = enabled }
    }

    suspend fun setRawUploadEnabled(enabled: Boolean) {
        context.gallerySyncDataStore.edit { it[Keys.RAW_UPLOAD] = enabled }
    }

    suspend fun setUploadMode(mode: GalleryUploadMode) {
        context.gallerySyncDataStore.edit { it[Keys.UPLOAD_MODE] = mode.name }
    }
}

data class GalleryTarget(
    val projectId: String,
    val projectName: String,
    val albumId: String,
    val albumName: String,
    val accountSubjectHash: String
)

enum class GalleryUploadMode { AUTO, WIFI_ONLY, MANUAL }
