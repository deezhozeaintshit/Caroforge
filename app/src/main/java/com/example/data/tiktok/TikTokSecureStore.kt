package com.example.data.tiktok

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts TikTok developer credentials (Client Key, Client Secret) and OAuth tokens
 * using Android Keystore AES-256-GCM. Secrets are never hard-coded and never returned
 * to the UI after saving.
 */
class TikTokSecureStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun putEncrypted(key: String, plainText: String) {
        if (plainText.isBlank()) {
            prefs.edit().remove(key).apply()
            return
        }
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val packed = ByteArray(1 + iv.size + ct.size)
        packed[0] = iv.size.toByte()
        System.arraycopy(iv, 0, packed, 1, iv.size)
        System.arraycopy(ct, 0, packed, 1 + iv.size, ct.size)
        prefs.edit().putString(key, Base64.encodeToString(packed, Base64.NO_WRAP)).apply()
    }

    private fun getDecrypted(key: String): String? {
        val encoded = prefs.getString(key, null) ?: return null
        return runCatching {
            val packed = Base64.decode(encoded, Base64.NO_WRAP)
            val ivLen = packed[0].toInt() and 0xFF
            val iv = packed.copyOfRange(1, 1 + ivLen)
            val ct = packed.copyOfRange(1 + ivLen, packed.size)
            val cipher = Cipher.getInstance(AES_GCM)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    // ---------- Developer Credentials (write-only from UI) ----------

    fun saveCredentials(
        clientKey: String?,
        clientSecret: String?,
        verifiedMediaBaseUrl: String?,
        auditStatus: TikTokAuditStatus
    ) {
        if (!clientKey.isNullOrBlank()) putEncrypted(K_CLIENT_KEY, clientKey.trim())
        if (!clientSecret.isNullOrBlank()) putEncrypted(K_CLIENT_SECRET, clientSecret.trim())
        val editor = prefs.edit().putString(K_AUDIT_STATUS, auditStatus.name)
        if (verifiedMediaBaseUrl != null) {
            editor.putString(K_MEDIA_BASE_URL, verifiedMediaBaseUrl.trim().trimEnd('/'))
        }
        editor.apply()
    }

    fun getClientKey(): String? = getDecrypted(K_CLIENT_KEY)
    fun getClientSecret(): String? = getDecrypted(K_CLIENT_SECRET)
    fun getVerifiedMediaBaseUrl(): String = prefs.getString(K_MEDIA_BASE_URL, "").orEmpty()
    fun getAuditStatus(): TikTokAuditStatus =
        TikTokAuditStatus.fromName(prefs.getString(K_AUDIT_STATUS, TikTokAuditStatus.NOT_SUBMITTED.name))

    fun setAuditStatus(status: TikTokAuditStatus) {
        prefs.edit().putString(K_AUDIT_STATUS, status.name).apply()
    }

    fun clearCredentials() {
        prefs.edit()
            .remove(K_CLIENT_KEY)
            .remove(K_CLIENT_SECRET)
            .apply()
    }

    // ---------- OAuth PKCE & CSRF state ----------

    fun savePendingOAuth(state: String, codeVerifier: String) {
        putEncrypted(K_OAUTH_STATE, state)
        putEncrypted(K_CODE_VERIFIER, codeVerifier)
    }

    fun getPendingOAuthState(): String? = getDecrypted(K_OAUTH_STATE)
    fun getPendingCodeVerifier(): String? = getDecrypted(K_CODE_VERIFIER)

    fun clearPendingOAuth() {
        prefs.edit().remove(K_OAUTH_STATE).remove(K_CODE_VERIFIER).apply()
    }

    // ---------- OAuth Tokens & Connected Account ----------

    fun saveTokens(
        accessToken: String,
        refreshToken: String,
        expiresInSeconds: Long,
        openId: String,
        scope: String
    ) {
        putEncrypted(K_ACCESS_TOKEN, accessToken)
        if (refreshToken.isNotBlank()) putEncrypted(K_REFRESH_TOKEN, refreshToken)
        val expiresAt = System.currentTimeMillis() + (expiresInSeconds.coerceAtLeast(60L) * 1000L)
        prefs.edit()
            .putLong(K_EXPIRES_AT, expiresAt)
            .putString(K_OPEN_ID, openId)
            .putString(K_SCOPES, scope)
            .apply()
    }

    fun saveAccountProfile(displayName: String, username: String, avatarUrl: String) {
        prefs.edit()
            .putString(K_DISPLAY_NAME, displayName)
            .putString(K_USERNAME, username)
            .putString(K_AVATAR_URL, avatarUrl)
            .apply()
    }

    fun getAccessToken(): String? = getDecrypted(K_ACCESS_TOKEN)
    fun getRefreshToken(): String? = getDecrypted(K_REFRESH_TOKEN)
    fun getExpiresAtMs(): Long = prefs.getLong(K_EXPIRES_AT, 0L)
    fun isTokenExpired(): Boolean {
        val exp = getExpiresAtMs()
        if (exp == 0L) return true
        return System.currentTimeMillis() >= (exp - 5 * 60 * 1000L)
    }

    fun clearTokensAndProfile() {
        prefs.edit()
            .remove(K_ACCESS_TOKEN)
            .remove(K_REFRESH_TOKEN)
            .remove(K_EXPIRES_AT)
            .remove(K_OPEN_ID)
            .remove(K_SCOPES)
            .remove(K_DISPLAY_NAME)
            .remove(K_USERNAME)
            .remove(K_AVATAR_URL)
            .apply()
    }

    fun readAccountState(): TikTokAccountState {
        val hasKey = !getClientKey().isNullOrBlank()
        val hasSecret = !getClientSecret().isNullOrBlank()
        val hasToken = !getAccessToken().isNullOrBlank()
        val mediaUrl = getVerifiedMediaBaseUrl()
        val expired = hasToken && isTokenExpired() && getRefreshToken().isNullOrBlank()

        return TikTokAccountState(
            hasClientKey = hasKey,
            hasClientSecret = hasSecret,
            hasVerifiedMediaBaseUrl = mediaUrl.startsWith("https://"),
            verifiedMediaBaseUrl = mediaUrl,
            isConnected = hasToken,
            isTokenExpired = expired,
            displayName = prefs.getString(K_DISPLAY_NAME, "").orEmpty(),
            username = prefs.getString(K_USERNAME, "").orEmpty(),
            avatarUrl = prefs.getString(K_AVATAR_URL, "").orEmpty(),
            grantedScopes = prefs.getString(K_SCOPES, "").orEmpty(),
            tokenExpiresAtMs = getExpiresAtMs(),
            auditStatus = getAuditStatus()
        )
    }

    fun getPreferredMode(): TikTokPostingMode =
        TikTokPostingMode.fromName(prefs.getString(K_POSTING_MODE, TikTokPostingMode.DRAFT.name))

    fun setPreferredMode(mode: TikTokPostingMode) {
        prefs.edit().putString(K_POSTING_MODE, mode.name).apply()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "carouselforge_tiktok_aes_key"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val PREFS_NAME = "carouselforge_tiktok_secure"

        private const val K_CLIENT_KEY = "enc_client_key"
        private const val K_CLIENT_SECRET = "enc_client_secret"
        private const val K_OAUTH_STATE = "enc_oauth_state"
        private const val K_CODE_VERIFIER = "enc_code_verifier"
        private const val K_ACCESS_TOKEN = "enc_access_token"
        private const val K_REFRESH_TOKEN = "enc_refresh_token"

        private const val K_EXPIRES_AT = "token_expires_at"
        private const val K_OPEN_ID = "open_id"
        private const val K_SCOPES = "scopes"
        private const val K_DISPLAY_NAME = "display_name"
        private const val K_USERNAME = "username"
        private const val K_AVATAR_URL = "avatar_url"
        private const val K_AUDIT_STATUS = "audit_status"
        private const val K_MEDIA_BASE_URL = "media_base_url"
        private const val K_POSTING_MODE = "posting_mode"
    }
}
