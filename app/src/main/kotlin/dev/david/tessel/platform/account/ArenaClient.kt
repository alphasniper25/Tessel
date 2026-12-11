package dev.david.tessel.platform.account

import android.content.Context
import dev.david.tessel.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection

internal class ArenaException(val status: Int) : IOException("Arena HTTP $status")

/** TESSEL Arena v1 staging. Only the accounts session bearer is sent to the configured HTTPS path. */
internal class ArenaClient(
    private val vault: SessionStorage,
    originText: String,
    private val connect: (URL) -> HttpsURLConnection = { it.openConnection() as HttpsURLConnection },
) {
    constructor(context: Context) : this(SessionVault(context.applicationContext), BuildConfig.ARENA_ORIGIN)

    private val base = runCatching {
        URI(originText).takeIf { uri ->
            uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
                uri.query == null && uri.fragment == null && (uri.port == -1 || uri.port in 1..65535) &&
                uri.rawPath.matches(Regex("(?:/[A-Za-z0-9_-]+)*/?"))
        }?.toString()?.trimEnd('/')
    }.getOrNull()
    val configured: Boolean get() = base != null

    suspend fun signedIn(): Boolean = withContext(Dispatchers.IO) { vault.read() != null }

    suspend fun profile(displayName: String? = null): ArenaProfile {
        val body = JSONObject()
        if (displayName != null) {
            val name = displayName.trim().uppercase(Locale.ROOT)
            require(arenaName.matches(name)) { "Use 3–20 letters, digits, underscores or hyphens" }
            body.put("display_name", name)
        }
        return ArenaProfile.parse(request("profile", body))
    }

    suspend fun lookup(playerId: String): ArenaProfile {
        require(arenaPlayerId.matches(playerId))
        return ArenaProfile.parse(request("profile/lookup", JSONObject().put("player_id", playerId)))
    }

    suspend fun leaderboard(board: String, difficulty: String, mode: String): ArenaLeaderboard {
        require(board in arenaBoards && difficulty in arenaDifficulties && mode in arenaModes)
        val response = request("leaderboard", JSONObject().put("board", board).put("difficulty", difficulty).put("mode", mode))
        require(response.get("board") == board && response.get("difficulty") == difficulty && response.get("mode") == mode)
        return ArenaLeaderboard.parse(response).also { require(it.period.kind == board) }
    }

    suspend fun competitions(): ArenaCompetitions = ArenaCompetitions.parse(request("competitions"))

    suspend fun results(periodKey: String): ArenaResults {
        require(arenaPeriodKey.matches(periodKey))
        return ArenaResults.parse(request("competitions/results", JSONObject().put("period_key", periodKey)))
            .also { require(it.period.key == periodKey) }
    }

    suspend fun rewards(): ArenaRewards {
        val response = request("rewards")
        val level = response.get("verification_level")
        require(level == "test" && response.get("rewards_enabled") == false &&
            response.getJSONArray("entitlements").length() == 0)
        return ArenaRewards("test", false)
    }

    private suspend fun request(action: String, body: JSONObject = JSONObject()): JSONObject = withContext(Dispatchers.IO) {
        val endpoint = checkNotNull(base) { "Arena staging endpoint required" }
        val bearer = vault.read() ?: throw ArenaException(401)
        check(bearer.matches(Regex("[A-Za-z0-9_-]{16,256}"))) { "Invalid accounts session" }
        val connection = connect(URI("$endpoint/v1/$action").toURL())
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 8000
            connection.readTimeout = 12000
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $bearer")
            val payload = body.toString().toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            val status = connection.responseCode
            if (status !in 200..299) throw ArenaException(status)
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val data = StringBuilder()
                val buffer = CharArray(2048)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (data.length + count > 256 * 1024) throw IOException("Arena response too large")
                    data.append(buffer, 0, count)
                }
                JSONObject(data.toString())
            }
        } finally {
            connection.disconnect()
        }
    }
}
