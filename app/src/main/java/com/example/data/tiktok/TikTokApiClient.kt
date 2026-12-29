package com.example.data.tiktok

import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection

class TikTokApiException(
    override val message: String,
    val httpCode: Int = 0,
    val errorCode: String = "",
    val isRateLimited: Boolean = false,
    val isTokenExpired: Boolean = false,
    val isAuditRequired: Boolean = false
) : Exception(message)

data class TikTokTokenResponse(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long,
    val openId: String,
    val scope: String
)

data class TikTokUserProfile(
    val openId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String
)

data class TikTokCreatorInfo(
    val creatorNickname: String,
    val privacyLevelOptions: List<String>,
    val maxVideoPostDurationSec: Int
)

data class TikTokPublishResult(
    val publishId: String,
    val modeUsed: TikTokPostingMode,
    val statusNote: String
)

/**
 * Official TikTok Login Kit OAuth v2 (PKCE S256) and Content Posting API v2 client.
 * Never fakes uploads, never uses bots/scraping, and never stores user passwords.
 */
object TikTokApiClient {

    private const val AUTH_URL = "https://www.tiktok.com/v2/auth/authorize/"
    private const val TOKEN_URL = "https://open.tiktokapis.com/v2/oauth/token/"
    private const val REVOKE_URL = "https://open.tiktokapis.com/v2/oauth/revoke/"
    private const val USER_INFO_URL =
        "https://open.tiktokapis.com/v2/user/info/?fields=open_id,display_name,avatar_url,username"
    private const val CREATOR_INFO_URL =
        "https://open.tiktokapis.com/v2/post/publish/creator_info/query/"
    private const val PHOTO_INIT_URL =
        "https://open.tiktokapis.com/v2/post/publish/content/init/"
    private const val PUBLISH_STATUS_URL =
        "https://open.tiktokapis.com/v2/post/publish/status/fetch/"

    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000

    fun generateCsrfState(): String {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun generatePkceVerifier(): String {
        val bytes = ByteArray(48)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun computePkceChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun buildAuthorizeUri(
        clientKey: String,
        state: String,
        codeVerifier: String,
        redirectUri: String = TikTokLimits.REDIRECT_URI,
        scope: String = TikTokLimits.REQUIRED_SCOPES
    ): Uri {
        val challenge = computePkceChallenge(codeVerifier)
        return Uri.parse(AUTH_URL).buildUpon()
            .appendQueryParameter("client_key", clientKey)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", scope)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
    }

    suspend fun exchangeCodeForToken(
        clientKey: String,
        clientSecret: String,
        code: String,
        codeVerifier: String,
        redirectUri: String = TikTokLimits.REDIRECT_URI
    ): TikTokTokenResponse = withContext(Dispatchers.IO) {
        val form = formEncode(
            "client_key" to clientKey,
            "client_secret" to clientSecret,
            "code" to code,
            "grant_type" to "authorization_code",
            "redirect_uri" to redirectUri,
            "code_verifier" to codeVerifier
        )
        val (httpCode, body) = executeRequest(
            urlStr = TOKEN_URL,
            method = "POST",
            contentType = "application/x-www-form-urlencoded",
            body = form
        )
        parseTokenResponse(httpCode, body)
    }

    suspend fun refreshAccessToken(
        clientKey: String,
        clientSecret: String,
        refreshToken: String
    ): TikTokTokenResponse = withContext(Dispatchers.IO) {
        val form = formEncode(
            "client_key" to clientKey,
            "client_secret" to clientSecret,
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken
        )
        val (httpCode, body) = executeRequest(
            urlStr = TOKEN_URL,
            method = "POST",
            contentType = "application/x-www-form-urlencoded",
            body = form
        )
        parseTokenResponse(httpCode, body)
    }

    suspend fun revokeToken(
        clientKey: String,
        clientSecret: String,
        token: String
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val form = formEncode(
                "client_key" to clientKey,
                "client_secret" to clientSecret,
                "token" to token
            )
            val (httpCode, _) = executeRequest(
                urlStr = REVOKE_URL,
                method = "POST",
                contentType = "application/x-www-form-urlencoded",
                body = form
            )
            httpCode in 200..299
        }.getOrDefault(false)
    }

    suspend fun fetchUserInfo(accessToken: String): TikTokUserProfile = withContext(Dispatchers.IO) {
        val (httpCode, body) = executeRequest(
            urlStr = USER_INFO_URL,
            method = "GET",
            bearerToken = accessToken
        )
        val json = parseJsonOrThrow(httpCode, body)
        val err = json.optJSONObject("error")
        val errCode = err?.optString("code").orEmpty()
        if (httpCode !in 200..299 || (errCode.isNotEmpty() && errCode != "ok")) {
            throw buildApiException(httpCode, errCode, err?.optString("message").orEmpty())
        }
        val user = json.optJSONObject("data")?.optJSONObject("user")
            ?: throw TikTokApiException("TikTok user profile response was empty.", httpCode)
        TikTokUserProfile(
            openId = user.optString("open_id"),
            displayName = user.optString("display_name").ifBlank { "TikTok Creator" },
            username = user.optString("username"),
            avatarUrl = user.optString("avatar_url")
        )
    }

    suspend fun queryCreatorInfo(accessToken: String): TikTokCreatorInfo = withContext(Dispatchers.IO) {
        val (httpCode, body) = executeRequest(
            urlStr = CREATOR_INFO_URL,
            method = "POST",
            contentType = "application/json; charset=UTF-8",
            bearerToken = accessToken,
            body = "{}"
        )
        val json = parseJsonOrThrow(httpCode, body)
        val err = json.optJSONObject("error")
        val errCode = err?.optString("code").orEmpty()
        if (httpCode !in 200..299 || (errCode.isNotEmpty() && errCode != "ok")) {
            throw buildApiException(httpCode, errCode, err?.optString("message").orEmpty())
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        val privacyArr = data.optJSONArray("privacy_level_options")
        val options = buildList {
            if (privacyArr != null) {
                for (i in 0 until privacyArr.length()) {
                    add(privacyArr.optString(i))
                }
            }
        }
        TikTokCreatorInfo(
            creatorNickname = data.optString("creator_nickname"),
            privacyLevelOptions = options,
            maxVideoPostDurationSec = data.optInt("max_video_post_duration_sec", 0)
        )
    }

    /**
     * Submits a photo carousel via TikTok Content Posting API v2.
     * Note: TikTok requires publicly reachable, domain-verified HTTPS URLs (PULL_FROM_URL).
     */
    suspend fun initPhotoPost(
        accessToken: String,
        photoUrls: List<String>,
        title: String,
        description: String,
        mode: TikTokPostingMode,
        auditApproved: Boolean,
        aiGeneratedLabel: Boolean
    ): TikTokPublishResult = withContext(Dispatchers.IO) {
        if (photoUrls.size !in TikTokLimits.MIN_PHOTOS..TikTokLimits.MAX_PHOTOS) {
            throw TikTokApiException(
                "TikTok allows ${TikTokLimits.MIN_PHOTOS} to ${TikTokLimits.MAX_PHOTOS} photos per carousel (got ${photoUrls.size})."
            )
        }
        val nonHttps = photoUrls.firstOrNull { !it.startsWith("https://") }
        if (nonHttps != null) {
            throw TikTokApiException(
                "TikTok's official photo API requires verified HTTPS image URLs (PULL_FROM_URL). Configure your Verified Media Base URL in TikTok Setup."
            )
        }

        // Enforce audit gate strictly: never attempt public DIRECT_POST without approval
        val effectiveMode = if (mode == TikTokPostingMode.DIRECT && auditApproved) {
            TikTokPostingMode.DIRECT
        } else {
            TikTokPostingMode.DRAFT
        }
        val postModeValue = if (effectiveMode == TikTokPostingMode.DIRECT) "DIRECT_POST" else "MEDIA_UPLOAD"

        val postInfo = JSONObject().apply {
            put("title", title.take(TikTokLimits.MAX_TITLE_LENGTH))
            put("description", description.take(TikTokLimits.MAX_CAPTION_LENGTH))
            put("auto_add_music", true)
            if (effectiveMode == TikTokPostingMode.DIRECT) {
                put("privacy_level", "PUBLIC_TO_EVERYONE")
                put("disable_comment", false)
                put("is_aigc", aiGeneratedLabel)
            }
        }

        val sourceInfo = JSONObject().apply {
            put("source", "PULL_FROM_URL")
            put("photo_cover_index", 0)
            put("photo_images", JSONArray(photoUrls))
        }

        val payload = JSONObject().apply {
            put("media_type", "PHOTO")
            put("post_mode", postModeValue)
            put("post_info", postInfo)
            put("source_info", sourceInfo)
        }

        val (httpCode, body) = executeRequest(
            urlStr = PHOTO_INIT_URL,
            method = "POST",
            contentType = "application/json; charset=UTF-8",
            bearerToken = accessToken,
            body = payload.toString()
        )
        val json = parseJsonOrThrow(httpCode, body)
        val err = json.optJSONObject("error")
        val errCode = err?.optString("code").orEmpty()
        if (httpCode !in 200..299 || (errCode.isNotEmpty() && errCode != "ok")) {
            throw buildApiException(httpCode, errCode, err?.optString("message").orEmpty())
        }

        val publishId = json.optJSONObject("data")?.optString("publish_id").orEmpty()
        if (publishId.isBlank()) {
            throw TikTokApiException("TikTok accepted the request but returned no publish_id.", httpCode)
        }

        val statusNote = if (effectiveMode == TikTokPostingMode.DIRECT) {
            "Submitted for public Direct Post ($publishId)"
        } else {
            "Uploaded to TikTok Drafts/Inbox ($publishId). Open TikTok to add product link and post."
        }
        TikTokPublishResult(publishId = publishId, modeUsed = effectiveMode, statusNote = statusNote)
    }

    suspend fun fetchPublishStatus(
        accessToken: String,
        publishId: String
    ): String = withContext(Dispatchers.IO) {
        val payload = JSONObject().put("publish_id", publishId).toString()
        val (httpCode, body) = executeRequest(
            urlStr = PUBLISH_STATUS_URL,
            method = "POST",
            contentType = "application/json; charset=UTF-8",
            bearerToken = accessToken,
            body = payload
        )
        val json = parseJsonOrThrow(httpCode, body)
        val err = json.optJSONObject("error")
        val errCode = err?.optString("code").orEmpty()
        if (httpCode !in 200..299 || (errCode.isNotEmpty() && errCode != "ok")) {
            throw buildApiException(httpCode, errCode, err?.optString("message").orEmpty())
        }
        json.optJSONObject("data")?.optString("status").orEmpty().ifBlank { "PROCESSING" }
    }

    private fun parseTokenResponse(httpCode: Int, body: String): TikTokTokenResponse {
        val json = parseJsonOrThrow(httpCode, body)
        if (httpCode !in 200..299 || json.has("error")) {
            val errCode = json.optString("error")
            val errDesc = json.optString("error_description").ifBlank { json.optString("message") }
            throw buildApiException(httpCode, errCode, errDesc)
        }
        val access = json.optString("access_token")
        if (access.isBlank()) {
            throw TikTokApiException("TikTok OAuth response did not include an access_token.", httpCode)
        }
        return TikTokTokenResponse(
            accessToken = access,
            refreshToken = json.optString("refresh_token"),
            expiresInSeconds = json.optLong("expires_in", 86400L),
            openId = json.optString("open_id"),
            scope = json.optString("scope")
        )
    }

    private fun parseJsonOrThrow(httpCode: Int, body: String): JSONObject {
        if (body.isBlank()) {
            throw TikTokApiException("Empty response from TikTok (HTTP $httpCode).", httpCode)
        }
        return runCatching { JSONObject(body) }.getOrElse {
            throw TikTokApiException("Unexpected response from TikTok (HTTP $httpCode).", httpCode)
        }
    }

    private fun buildApiException(httpCode: Int, errCode: String, rawMsg: String): TikTokApiException {
        val codeLc = errCode.lowercase()
        val msgLc = rawMsg.lowercase()
        val isRate = httpCode == 429 ||
            "rate_limit" in codeLc ||
            "spam_risk" in codeLc ||
            "too_many" in codeLc ||
            "rate limit" in msgLc
        val isExpired = httpCode == 401 ||
            "access_token_invalid" in codeLc ||
            "invalid_grant" in codeLc ||
            "token_expired" in codeLc ||
            "expired" in msgLc
        val isAudit = "unaudited_client" in codeLc ||
            "not_audited" in codeLc ||
            "audit" in msgLc ||
            "scope_not_authorized" in codeLc

        val friendly = when {
            isAudit -> "TikTok app is not audited for public Direct Post yet. Keep Draft Mode until audit is approved. ($errCode)"
            isRate -> "TikTok rate or daily posting limit hit. Remaining items will be rescheduled for the next window. ($errCode)"
            isExpired -> "TikTok session expired. Reconnect your account — your posting queue is kept intact."
            "url_ownership_unverified" in codeLc ->
                "Image hosting domain is not verified in your TikTok Developer Portal yet. Verify the HTTPS domain in Setup."
            rawMsg.isNotBlank() -> "$rawMsg${if (errCode.isNotBlank()) " ($errCode)" else ""}"
            else -> "TikTok API error (HTTP $httpCode${if (errCode.isNotBlank()) ", $errCode" else ""})."
        }

        return TikTokApiException(
            message = friendly,
            httpCode = httpCode,
            errorCode = errCode,
            isRateLimited = isRate,
            isTokenExpired = isExpired,
            isAuditRequired = isAudit
        )
    }

    private fun executeRequest(
        urlStr: String,
        method: String,
        contentType: String? = null,
        bearerToken: String? = null,
        body: String? = null
    ): Pair<Int, String> {
        val conn = (URL(urlStr).openConnection() as HttpsURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
            if (!contentType.isNullOrBlank()) {
                setRequestProperty("Content-Type", contentType)
            }
            if (body != null) {
                doOutput = true
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            } else ""
            return code to text
        } finally {
            conn.disconnect()
        }
    }

    private fun formEncode(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
}
