package com.burrowbound.theunseen.game

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.burrowbound.theunseen.BuildConfig
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.TreeMap
import java.util.concurrent.Executors

/**
 * Dependency-free Game Jolt Game API v1.2 Client.
 * Supports:
 * - User Authentication (/users/auth/)
 * - Active Sessions (/sessions/open/, /sessions/ping/, /sessions/close/)
 * - Milestone Trophies (/trophies/add/) — strictly milestone-only, offline-queued
 * - Multiple Scoreboards (/scores/add/) for Specimens Rescued, Enemies Neutralized, Ghost Performance
 * - Cloud Data Storage (/data-store/set/, /data-store/fetch/) for personal progress restore
 *
 * SECURITY (Public Repo Rules):
 * Zero secrets are hardcoded in source. Build-time defaults are read only from gitignored
 * `gamejolt.local.properties` via BuildConfig; users can also configure Game ID, Private Key,
 * Table IDs, Trophy IDs, Username, and Game Token directly inside the in-game Game Jolt menu.
 */
class GameJoltClient(
    private val context: Context,
    private val progression: ProgressionManager
) {
    private val prefs = context.getSharedPreferences("the_unseen_gamejolt_v1", Context.MODE_PRIVATE)
    private val executor = Executors.newSingleThreadExecutor()

    companion object {
        private const val BASE_URL = "https://api.gamejolt.com/api/game/v1_2"
        private const val DATA_KEY_PROGRESS = "the_unseen_progress_v1"
        private const val PING_INTERVAL_SEC = 30f
    }

    // Credentials & dashboard IDs (user-configurable; falls back cleanly to optional gitignored BuildConfig)
    var gameId: String
        get() = prefs.getString("game_id", "")?.ifBlank { BuildConfig.GJ_GAME_ID } ?: BuildConfig.GJ_GAME_ID
        set(v) = prefs.edit().putString("game_id", v.trim()).apply()

    var privateKey: String
        get() = prefs.getString("private_key", "")?.ifBlank { BuildConfig.GJ_PRIVATE_KEY } ?: BuildConfig.GJ_PRIVATE_KEY
        set(v) = prefs.edit().putString("private_key", v.trim()).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(v) = prefs.edit().putString("username", v.trim()).apply()

    var userToken: String
        get() = prefs.getString("user_token", "") ?: ""
        set(v) = prefs.edit().putString("user_token", v.trim()).apply()

    // 3 Scoreboard table IDs
    var tableRescuedId: String
        get() = prefs.getString("table_rescued", "")?.ifBlank { BuildConfig.GJ_TABLE_RESCUED } ?: BuildConfig.GJ_TABLE_RESCUED
        set(v) = prefs.edit().putString("table_rescued", v.trim()).apply()

    var tableNeutralizedId: String
        get() = prefs.getString("table_neutralized", "")?.ifBlank { BuildConfig.GJ_TABLE_NEUTRALIZED } ?: BuildConfig.GJ_TABLE_NEUTRALIZED
        set(v) = prefs.edit().putString("table_neutralized", v.trim()).apply()

    var tableGhostId: String
        get() = prefs.getString("table_ghost", "")?.ifBlank { BuildConfig.GJ_TABLE_GHOST } ?: BuildConfig.GJ_TABLE_GHOST
        set(v) = prefs.edit().putString("table_ghost", v.trim()).apply()

    // Trophy ID mapping (local id -> Game Jolt dashboard trophy_id)
    fun trophyApiId(localId: String): String {
        val stored = prefs.getString("trophy_$localId", "") ?: ""
        if (stored.isNotBlank()) return stored
        return when (localId) {
            "first_contact" -> BuildConfig.GJ_TROPHY_FIRST_CONTACT
            "liberator" -> BuildConfig.GJ_TROPHY_LIBERATOR
            "species_guardian" -> BuildConfig.GJ_TROPHY_SPECIES_GUARDIAN
            "great_escape" -> BuildConfig.GJ_TROPHY_GREAT_ESCAPE
            "unusual_biology" -> BuildConfig.GJ_TROPHY_UNUSUAL_BIOLOGY
            "phantom_subject" -> BuildConfig.GJ_TROPHY_PHANTOM_SUBJECT
            "machine_whisperer" -> BuildConfig.GJ_TROPHY_MACHINE_WHISPERER
            else -> ""
        }
    }

    fun setTrophyApiId(localId: String, apiId: String) {
        prefs.edit().putString("trophy_$localId", apiId.trim()).apply()
    }

    val isAppConfigured: Boolean get() = gameId.isNotBlank() && privateKey.isNotBlank()
    val hasUserCredentials: Boolean get() = username.isNotBlank() && userToken.isNotBlank()
    val isReady: Boolean get() = isAppConfigured && hasUserCredentials

    @Volatile var isAuthenticated: Boolean = false
        private set
    @Volatile var statusText: String = "NOT CONFIGURED"
        private set
    @Volatile var lastSyncText: String = "NEVER"
        private set
    @Volatile var isBusy: Boolean = false
        private set

    private var pingAccumSec = 0f
    private var sessionOpen = false

    init {
        refreshStatusLabel()
        lastSyncText = prefs.getString("last_sync_text", "NEVER") ?: "NEVER"
        if (isReady && isOnline()) {
            authenticateAndSync(silent = true)
        }
    }

    fun refreshStatusLabel() {
        statusText = when {
            !isAppConfigured -> "NEEDS GAME ID & KEY"
            !hasUserCredentials -> "SIGN IN REQUIRED"
            isAuthenticated -> "CONNECTED AS $username"
            !isOnline() -> "OFFLINE — QUEUED"
            else -> "READY TO CONNECT"
        }
    }

    fun saveConfig(
        newGameId: String,
        newPrivateKey: String,
        newUsername: String,
        newUserToken: String,
        newTableRescued: String,
        newTableNeutralized: String,
        newTableGhost: String,
        trophyMap: Map<String, String>
    ) {
        gameId = newGameId
        privateKey = newPrivateKey
        username = newUsername
        userToken = newUserToken
        tableRescuedId = newTableRescued
        tableNeutralizedId = newTableNeutralized
        tableGhostId = newTableGhost
        for ((k, v) in trophyMap) setTrophyApiId(k, v)
        isAuthenticated = false
        sessionOpen = false
        refreshStatusLabel()
    }

    fun signOut() {
        if (sessionOpen && isReady) {
            executor.execute {
                try {
                    signedGet("/sessions/close/", mapOf("username" to username, "user_token" to userToken))
                } catch (_: Exception) {}
                sessionOpen = false
            }
        }
        username = ""
        userToken = ""
        isAuthenticated = false
        sessionOpen = false
        refreshStatusLabel()
    }

    fun tickSession(dt: Float) {
        if (!sessionOpen || !isAuthenticated || !isReady) return
        pingAccumSec += dt
        if (pingAccumSec >= PING_INTERVAL_SEC) {
            pingAccumSec = 0f
            executor.execute {
                if (!isOnline()) return@execute
                try {
                    signedGet("/sessions/ping/", mapOf("username" to username, "user_token" to userToken, "status" to "active"))
                } catch (_: Exception) {}
            }
        }
    }

    fun closeSession() {
        if (!sessionOpen || !isReady) return
        val u = username
        val t = userToken
        sessionOpen = false
        executor.execute {
            try {
                signedGet("/sessions/close/", mapOf("username" to u, "user_token" to t))
            } catch (_: Exception) {}
        }
    }

    fun onTrophyUnlocked(def: TrophyDef) {
        if (!isReady) {
            refreshStatusLabel()
            return
        }
        val apiId = trophyApiId(def.id)
        if (apiId.isBlank()) return
        executor.execute {
            if (!isOnline()) return@execute
            val resp = signedGet(
                "/trophies/add/",
                mapOf("username" to username, "user_token" to userToken, "trophy_id" to apiId)
            )
            if (isSuccess(resp)) {
                progression.markTrophySynced(def.id)
            }
        }
    }

    /** Full bidirectional sync: auth -> session open -> cloud restore & merge -> push trophies, 3 scoreboards, cloud save. */
    fun authenticateAndSync(silent: Boolean = false, onDone: ((String) -> Unit)? = null) {
        if (!isAppConfigured) {
            refreshStatusLabel()
            if (!silent) onDone?.invoke("Set Game ID and Private Key first.")
            return
        }
        if (!hasUserCredentials) {
            refreshStatusLabel()
            if (!silent) onDone?.invoke("Enter your Game Jolt username and Game Token.")
            return
        }
        if (!isOnline()) {
            statusText = "OFFLINE — QUEUED"
            if (!silent) onDone?.invoke("Offline. Progress saved locally.")
            return
        }
        if (isBusy) return
        isBusy = true
        statusText = "SYNCING..."

        executor.execute {
            try {
                // 1. Authenticate user
                val authResp = signedGet("/users/auth/", mapOf("username" to username, "user_token" to userToken))
                if (!isSuccess(authResp)) {
                    isAuthenticated = false
                    statusText = "AUTH FAILED"
                    onDone?.invoke("Sign-in failed. Check username, Game Token, Game ID & Private Key.")
                    return@execute
                }
                isAuthenticated = true

                // 2. Open session
                if (!sessionOpen) {
                    val openResp = signedGet("/sessions/open/", mapOf("username" to username, "user_token" to userToken))
                    if (isSuccess(openResp)) sessionOpen = true
                }

                // 3. Restore & union-merge cloud progress (never overwrites newer local rescues!)
                val fetchResp = signedGet(
                    "/data-store/",
                    mapOf("username" to username, "user_token" to userToken, "key" to DATA_KEY_PROGRESS)
                )
                val cloudData = fetchResp?.optString("data", "") ?: ""
                if (isSuccess(fetchResp) && cloudData.startsWith("{")) {
                    progression.mergeFromCloudJson(cloudData)
                }

                // 4. Push any milestone trophies that are unlocked locally (only milestone trophies!)
                var trophiesPushed = 0
                for (localId in progression.unlockedTrophyIds.toList()) {
                    val apiId = trophyApiId(localId)
                    if (apiId.isBlank()) continue
                    if (localId in progression.pendingTrophySyncIds || !silent) {
                        val tr = signedGet(
                            "/trophies/add/",
                            mapOf("username" to username, "user_token" to userToken, "trophy_id" to apiId)
                        )
                        if (isSuccess(tr)) {
                            progression.markTrophySynced(localId)
                            trophiesPushed++
                        }
                    }
                }

                // 5. Submit all 3 separate Game Jolt scoreboards (descending!)
                var scoresPushed = 0
                if (tableRescuedId.isNotBlank()) {
                    val n = progression.rescuedCount
                    if (submitScore(tableRescuedId, n, "$n / 50 Rescued")) scoresPushed++
                }
                if (tableNeutralizedId.isNotBlank()) {
                    val n = progression.totalNeutralized
                    if (submitScore(tableNeutralizedId, n, "$n Neutralized")) scoresPushed++
                }
                if (tableGhostId.isNotBlank()) {
                    val n = progression.ghostRoomsCount
                    if (submitScore(tableGhostId, n, "$n Rooms Undetected")) scoresPushed++
                }

                // 6. Save merged personal statistics & unique specimen registry to Cloud Data Store
                val payload = progression.toCloudJson()
                signedPost(
                    "/data-store/set/",
                    mapOf(
                        "username" to username,
                        "user_token" to userToken,
                        "key" to DATA_KEY_PROGRESS,
                        "data" to payload
                    )
                )

                val stamp = android.text.format.DateFormat.format("MMM d HH:mm", System.currentTimeMillis()).toString()
                lastSyncText = stamp
                prefs.edit().putString("last_sync_text", stamp).apply()
                statusText = "CONNECTED AS $username"
                onDone?.invoke("Synced ($scoresPushed boards, $trophiesPushed trophies, cloud save updated).")
            } catch (_: Exception) {
                statusText = "SYNC ERROR — RETRY LATER"
                onDone?.invoke("Network error syncing with Game Jolt.")
            } finally {
                isBusy = false
            }
        }
    }

    /** Push updated scoreboards & cloud save asynchronously without nagging the player. */
    fun pushProgressSilently() {
        if (!isReady || !isAuthenticated || !isOnline() || isBusy) return
        executor.execute {
            try {
                if (tableRescuedId.isNotBlank()) {
                    val n = progression.rescuedCount
                    submitScore(tableRescuedId, n, "$n / 50 Rescued")
                }
                if (tableNeutralizedId.isNotBlank()) {
                    val n = progression.totalNeutralized
                    submitScore(tableNeutralizedId, n, "$n Neutralized")
                }
                if (tableGhostId.isNotBlank()) {
                    val n = progression.ghostRoomsCount
                    submitScore(tableGhostId, n, "$n Rooms Undetected")
                }
                signedPost(
                    "/data-store/set/",
                    mapOf(
                        "username" to username,
                        "user_token" to userToken,
                        "key" to DATA_KEY_PROGRESS,
                        "data" to progression.toCloudJson()
                    )
                )
            } catch (_: Exception) {}
        }
    }

    private fun submitScore(tableId: String, sortValue: Int, display: String): Boolean {
        val resp = signedGet(
            "/scores/add/",
            mapOf(
                "username" to username,
                "user_token" to userToken,
                "table_id" to tableId,
                "score" to display,
                "sort" to sortValue.toString()
            )
        )
        return isSuccess(resp)
    }

    private fun isSuccess(resp: JSONObject?): Boolean {
        return resp?.optString("success", "false")?.equals("true", ignoreCase = true) == true
    }

    private fun signedGet(endpoint: String, params: Map<String, String>): JSONObject? {
        val sb = StringBuilder(BASE_URL).append(endpoint).append("?game_id=").append(urlEnc(gameId))
        for ((k, v) in params) {
            sb.append('&').append(k).append('=').append(urlEnc(v))
        }
        val unsignedUrl = sb.toString()
        val signature = md5Hex(unsignedUrl + privateKey)
        val finalUrl = "$unsignedUrl&signature=$signature"

        val conn = (URL(finalUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 8000
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: return null
            JSONObject(body).optJSONObject("response")
        } finally {
            conn.disconnect()
        }
    }

    /** Game Jolt API v1.2 POST signing: base URL + alphabetically sorted raw key+value pairs + privateKey. */
    private fun signedPost(endpoint: String, postParams: Map<String, String>): JSONObject? {
        val baseUrl = "$BASE_URL$endpoint?game_id=${urlEnc(gameId)}"
        val sorted = TreeMap(postParams)
        val sigPayload = StringBuilder(baseUrl)
        val formBody = StringBuilder()
        var first = true
        for ((k, v) in sorted) {
            sigPayload.append(k).append(v)
            if (!first) formBody.append('&')
            first = false
            formBody.append(urlEnc(k)).append('=').append(urlEnc(v))
        }
        sigPayload.append(privateKey)
        val signature = md5Hex(sigPayload.toString())
        val finalUrl = "$baseUrl&signature=$signature"

        val conn = (URL(finalUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 10000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(formBody.toString())
                it.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: return null
            JSONObject(body).optJSONObject("response")
        } finally {
            conn.disconnect()
        }
    }

    private fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun md5Hex(input: String): String {
        val bytes = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v < 16) out.append('0')
            out.append(v.toString(16))
        }
        return out.toString()
    }

    private fun isOnline(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    fun shutdown() {
        closeSession()
        executor.shutdown()
    }
}
