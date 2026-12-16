package com.movra.android.td

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.movra.android.BuildConfig
import org.drinkless.tdlib.TdApi
import java.io.File
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Thrown when `api.id`/`api.hash` are missing from `local.properties`. */
class MissingApiCredentialsException(
    message: String = "api_id/api_hash missing: set them in android/local.properties " +
        "(copy from local.properties.example and get keys at https://my.telegram.org)"
) : IllegalStateException(message)

/** Everything TDLib needs to start; built by [TdConfigFactory]. */
data class TdConfig(
    val apiId: Int,
    val apiHash: String,
    val databaseDirectory: File,
    val filesDirectory: File,
    val databaseEncryptionKey: ByteArray,
    val systemLanguageCode: String,
    val deviceModel: String = "Android",
    val applicationVersion: String = "2.1.0"
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TdConfig) return false
        return apiId == other.apiId &&
            apiHash == other.apiHash &&
            databaseDirectory == other.databaseDirectory &&
            filesDirectory == other.filesDirectory &&
            databaseEncryptionKey.contentEquals(other.databaseEncryptionKey) &&
            systemLanguageCode == other.systemLanguageCode &&
            deviceModel == other.deviceModel &&
            applicationVersion == other.applicationVersion
    }

    override fun hashCode(): Int {
        var result = apiId
        result = 31 * result + apiHash.hashCode()
        result = 31 * result + databaseDirectory.hashCode()
        result = 31 * result + filesDirectory.hashCode()
        result = 31 * result + databaseEncryptionKey.contentHashCode()
        result = 31 * result + systemLanguageCode.hashCode()
        result = 31 * result + deviceModel.hashCode()
        result = 31 * result + applicationVersion.hashCode()
        return result
    }

    fun toTdApiParameters(): TdApi.SetTdlibParameters = TdApi.SetTdlibParameters().apply {
        useTestDc = false
        databaseDirectory = this@TdConfig.databaseDirectory.absolutePath
        filesDirectory = this@TdConfig.filesDirectory.absolutePath
        databaseEncryptionKey = this@TdConfig.databaseEncryptionKey
        useFileDatabase = true
        useChatInfoDatabase = true
        useMessageDatabase = true
        useSecretChats = false
        apiId = this@TdConfig.apiId
        apiHash = this@TdConfig.apiHash
        systemLanguageCode = this@TdConfig.systemLanguageCode
        deviceModel = this@TdConfig.deviceModel
        systemVersion = Build.VERSION.RELEASE ?: ""
        applicationVersion = this@TdConfig.applicationVersion
    }
}

object TdConfigFactory {

    /** Pure core (unit-testable). Throws when credentials are missing. */
    fun fromValues(
        apiId: Int,
        apiHash: String,
        dbDir: File,
        filesDir: File,
        key: ByteArray,
        lang: String,
        deviceModel: String = "Android",
        appVersion: String = "2.1.0"
    ): TdConfig {
        if (apiId == 0 || apiHash.isBlank()) throw MissingApiCredentialsException()
        return TdConfig(
            apiId = apiId,
            apiHash = apiHash,
            databaseDirectory = dbDir,
            filesDirectory = filesDir,
            databaseEncryptionKey = key,
            systemLanguageCode = lang,
            deviceModel = deviceModel,
            applicationVersion = appVersion
        )
    }

    fun create(context: Context): TdConfig {
        val base = context.filesDir
        val dbDir = File(base, "tdlib")
        val filesDir = File(base, "tdlib-files")
        val key = try {
            DatabaseKey.getOrCreate(context)
        } catch (e: Exception) {
            // Keystore key lost/invalidated (e.g. restored prefs without the
            // key): quarantine the undecryptable database and start fresh
            // instead of crash-looping on every launch.
            context.getSharedPreferences("tdlib_prefs", Context.MODE_PRIVATE).edit().clear().apply()
            dbDir.deleteRecursively()
            filesDir.deleteRecursively()
            DatabaseKey.getOrCreate(context)
        }
        dbDir.mkdirs()
        filesDir.mkdirs()
        return fromValues(
            apiId = BuildConfig.API_ID,
            apiHash = BuildConfig.API_HASH,
            dbDir = dbDir,
            filesDir = filesDir,
            key = key,
            lang = Locale.getDefault().toLanguageTag(),
            deviceModel = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android",
            appVersion = BuildConfig.VERSION_NAME
        )
    }
}

/**
 * The TDLib database key is generated once, encrypted with an AndroidKeyStore
 * AES key, and stored (ciphertext only) in private preferences.
 */
private object DatabaseKey {

    private const val ALIAS = "movra_tdlib_db_key"
    private const val PREFS = "tdlib_prefs"
    private const val KEY_DATA = "db_key_enc"
    private const val KEY_IV = "db_key_iv"

    fun getOrCreate(context: Context): ByteArray {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val encodedData = prefs.getString(KEY_DATA, null)
        val encodedIv = prefs.getString(KEY_IV, null)
        val secretKey = getOrCreateKeyStoreKey()

        if (encodedData != null && encodedIv != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                secretKey,
                GCMParameterSpec(128, Base64.decode(encodedIv, Base64.NO_WRAP))
            )
            return cipher.doFinal(Base64.decode(encodedData, Base64.NO_WRAP))
        }

        val dbKey = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val encrypted = cipher.doFinal(dbKey)
        prefs.edit()
            .putString(KEY_DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
            .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .apply()
        return dbKey
    }

    private fun getOrCreateKeyStoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
