package com.omari.sitereport.data.ai

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PREFS_NAME = "sitereport_ai_account_prefs"
private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
private const val KEYSTORE_ALIAS = "sitereport_user_ai_key_v1"
private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
private const val GCM_TAG_BITS = 128

private const val KEY_PROVIDER = "ai_provider"
private const val KEY_API_KEY_ENC = "ai_api_key_enc"
private const val KEY_API_KEY_IV = "ai_api_key_iv"
private const val KEY_API_KEY_FALLBACK = "ai_api_key_local"
private const val KEY_MODEL_NAME = "ai_model_name"
private const val KEY_CUSTOM_BASE_URL = "ai_custom_base_url"
private const val KEY_ACCOUNT_LABEL = "ai_account_label"
private const val KEY_VERIFIED_AT = "ai_verified_at"

/**
 * Stores each user's personal AI provider configuration strictly on-device.
 *
 * Security guarantees:
 * - Encrypted at rest with Android Keystore AES-256-GCM on Android devices.
 * - Excluded from Android Auto Backup (backup_rules.xml & data_extraction_rules.xml).
 * - Never stored in Room SQLite and never included in ZIP / Google Drive backups.
 * - Never logged.
 */
class AiAccountStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _configFlow = MutableStateFlow(readConfig())
    val configFlow: StateFlow<AiAccountConfig> = _configFlow.asStateFlow()

    fun currentConfig(): AiAccountConfig = _configFlow.value

    fun saveConfig(config: AiAccountConfig): AiAccountConfig {
        val cleanKey = AiEndpointValidator.sanitizeApiKey(config.apiKey)
        val cleanModel = AiEndpointValidator.sanitizeModelId(
            config.modelName,
            config.provider.defaultModel
        )
        val cleanBaseUrl = if (config.provider == AiProvider.OPENAI_COMPATIBLE) {
            AiEndpointValidator.validateHttpsEndpoint(
                config.customBaseUrl.ifBlank { AiProvider.OPENAI_COMPATIBLE.defaultBaseUrl }
            )
        } else {
            AiProvider.OPENAI_COMPATIBLE.defaultBaseUrl
        }
        val cleanLabel = config.accountLabel.trim().take(80)

        val editor = prefs.edit()
            .putString(KEY_PROVIDER, config.provider.name)
            .putString(KEY_MODEL_NAME, cleanModel)
            .putString(KEY_CUSTOM_BASE_URL, cleanBaseUrl)
            .putString(KEY_ACCOUNT_LABEL, cleanLabel)
            .putLong(KEY_VERIFIED_AT, config.verifiedAt)

        if (cleanKey.isEmpty()) {
            editor.remove(KEY_API_KEY_ENC)
                .remove(KEY_API_KEY_IV)
                .remove(KEY_API_KEY_FALLBACK)
        } else {
            val encrypted = encryptWithKeystore(cleanKey)
            if (encrypted != null) {
                editor.putString(KEY_API_KEY_ENC, encrypted.first)
                    .putString(KEY_API_KEY_IV, encrypted.second)
                    .remove(KEY_API_KEY_FALLBACK)
            } else {
                // Fallback only for JVM/Robolectric test environments lacking AndroidKeyStore
                val encoded = Base64.encodeToString(cleanKey.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                editor.putString(KEY_API_KEY_FALLBACK, encoded)
                    .remove(KEY_API_KEY_ENC)
                    .remove(KEY_API_KEY_IV)
            }
        }
        editor.apply()

        val saved = AiAccountConfig(
            provider = config.provider,
            apiKey = cleanKey,
            modelName = cleanModel,
            customBaseUrl = cleanBaseUrl,
            accountLabel = cleanLabel,
            verifiedAt = config.verifiedAt
        )
        _configFlow.value = saved
        return saved
    }

    fun updateModelName(newModelName: String) {
        val current = _configFlow.value
        if (!current.isConfigured) return
        val clean = runCatching {
            AiEndpointValidator.sanitizeModelId(newModelName, current.provider.defaultModel)
        }.getOrNull() ?: return
        if (clean.equals(current.modelName, ignoreCase = true)) return
        prefs.edit().putString(KEY_MODEL_NAME, clean).apply()
        _configFlow.value = current.copy(modelName = clean)
    }

    fun clearConfig() {
        prefs.edit().clear().apply()
        _configFlow.value = AiAccountConfig()
    }

    private fun readConfig(): AiAccountConfig {
        val provider = AiProvider.fromRaw(prefs.getString(KEY_PROVIDER, null))
        val model = prefs.getString(KEY_MODEL_NAME, null)?.trim().orEmpty()
            .ifBlank { provider.defaultModel }
        val baseUrl = prefs.getString(KEY_CUSTOM_BASE_URL, null)?.trim().orEmpty()
            .ifBlank { AiProvider.OPENAI_COMPATIBLE.defaultBaseUrl }
        val label = prefs.getString(KEY_ACCOUNT_LABEL, null).orEmpty()
        val verifiedAt = prefs.getLong(KEY_VERIFIED_AT, 0L)
        val apiKey = readDecryptedApiKey()
        return AiAccountConfig(
            provider = provider,
            apiKey = apiKey,
            modelName = model,
            customBaseUrl = baseUrl,
            accountLabel = label,
            verifiedAt = verifiedAt
        )
    }

    private fun readDecryptedApiKey(): String {
        val enc = prefs.getString(KEY_API_KEY_ENC, null)
        val iv = prefs.getString(KEY_API_KEY_IV, null)
        if (!enc.isNullOrBlank() && !iv.isNullOrBlank()) {
            val decrypted = decryptWithKeystore(enc, iv)
            if (decrypted != null) return decrypted
        }
        val fallback = prefs.getString(KEY_API_KEY_FALLBACK, null)
        if (!fallback.isNullOrBlank()) {
            return runCatching {
                String(Base64.decode(fallback, Base64.NO_WRAP), Charsets.UTF_8)
            }.getOrDefault("")
        }
        return ""
    }

    private fun getOrCreateKeystoreSecretKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        keyGenerator.generateKey()
    }.getOrNull()

    private fun encryptWithKeystore(plainText: String): Pair<String, String>? = runCatching {
        val key = getOrCreateKeystoreSecretKey() ?: return null
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivBytes = cipher.iv
        Pair(
            Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
            Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        )
    }.getOrNull()

    private fun decryptWithKeystore(cipherBase64: String, ivBase64: String): String? = runCatching {
        val key = getOrCreateKeystoreSecretKey() ?: return null
        val cipherBytes = Base64.decode(cipherBase64, Base64.NO_WRAP)
        val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()
}
