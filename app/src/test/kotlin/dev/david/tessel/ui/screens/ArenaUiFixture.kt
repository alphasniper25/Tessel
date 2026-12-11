package dev.david.tessel.ui.screens

import dev.david.tessel.platform.account.ArenaClient
import dev.david.tessel.platform.account.SessionStorage
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.cert.Certificate
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.HttpsURLConnection

internal class ArenaUiFixture(
    signedIn: Boolean = true, existingProfile: Boolean = true, origin: String = "https://arena.example.test/fixture",
) {
    companion object {
        const val publicId = "PLR-6Z9193JQEC"
        const val name = "DOCS-DEMO"
        const val bearer = "local_ui_test_accounts_session"
    }

    private val captured = checkNotNull(javaClass.getResourceAsStream("/arena-v1-staging-fixtures.json"))
        .bufferedReader().use { JSONObject(it.readText()) }.getJSONArray("requests")
    private val requests = (0 until captured.length()).associate {
        val example = captured.getJSONObject(it)
        example.getString("name") to example.getJSONObject("response").toString()
    }

    data class Request(val path: String, val body: JSONObject, val authorization: String?)
    val calls = CopyOnWriteArrayList<Request>()

    @Volatile var session: String? = bearer.takeIf { signedIn }
    @Volatile var profileName: String? = name.takeIf { existingProfile }

    val client = ArenaClient(object : SessionStorage {
        override fun read(): String? = session
        override fun write(value: String) = error("Arena cannot modify the account session")
        override fun clear() = error("Arena cannot modify the account session")
    }, origin) { path ->
        object : HttpsURLConnection(path) {
            private val submitted = ByteArrayOutputStream()
            private var response = JSONObject()
            override fun getOutputStream() = submitted
            override fun getResponseCode(): Int {
                val body = JSONObject(submitted.toString("UTF-8"))
                check(requestMethod == "POST")
                check(getRequestProperty("Content-Type") == "application/json")
                val call = Request(path.path.substringAfter("/v1/"), body, getRequestProperty("Authorization"))
                calls.add(call)
                val (status, json) = respond(call)
                response = json
                return status
            }
            override fun getInputStream() = response.toString().byteInputStream()
            override fun getCipherSuite() = "fixture"
            override fun getLocalCertificates(): Array<Certificate>? = null
            override fun getServerCertificates(): Array<Certificate>? = null
            override fun usingProxy() = false
            override fun connect() = Unit
            override fun disconnect() = Unit
        }
    }

    private fun respond(request: Request): Pair<Int, JSONObject> {
        if (request.authorization != "Bearer $bearer") return 401 to JSONObject()
        val body = request.body
        return when (request.path) {
            "profile" -> {
                val requested = body.optString("display_name", "")
                if (requested.isNotEmpty() && profileName == null) profileName = requested
                val alias = profileName ?: return 400 to JSONObject()
                200 to fixture("profile_reread").put("display_name", alias)
            }
            "leaderboard" -> {
                val window = body.getString("board")
                val standings = standings()
                val board = fixture("leaderboard_weekly_easy_solo")
                200 to board.put("board", window).put("difficulty", body.getString("difficulty"))
                    .put("mode", body.getString("mode")).put("period", currentPeriod(window))
                    .put("entries", standings).put("self", standings.getJSONObject(2)).put("total_players", 3)
            }
            "competitions" -> 200 to fixture("competitions_current").put("recent_finalized", JSONArray()
                .put(pastPeriod("weekly")).put(pastPeriod("monthly")))
            "competitions/results" -> {
                val window = if (body.getString("period_key").contains("-W")) "weekly" else "monthly"
                val boards = JSONObject()
                for (difficulty in listOf("easy", "normal", "hard", "impossible")) for (mode in listOf("solo", "multiplayer")) {
                    boards.put("$difficulty/$mode", JSONObject().put("entries", standings()).put("total_players", 3))
                }
                200 to JSONObject().put("period", pastPeriod(window)).put("boards", boards)
            }
            "rewards" -> 200 to fixture("rewards_listing")
            else -> error("UI accessed an unexpected Arena route")
        }
    }

    private fun fixture(name: String) = JSONObject(requests.getValue(name))

    private fun currentPeriod(kind: String) = fixture("competitions_current").getJSONObject("current").getJSONObject(kind)

    private fun pastPeriod(kind: String): JSONObject {
        val current = currentPeriod(kind)
        val start = current.getLong("starts_at")
        val key = if (kind == "weekly") "2026-W49" else "2026-11"
        return current.put("key", key).put("status", "finalized").put("ends_at", start)
            .put("starts_at", start - (if (kind == "weekly") 7 else 30) * 86_400L)
    }

    private fun standings() = JSONArray()
        .put(JSONObject("""{"rank":1,"player_id":"PLR-0000000001","display_name":"VECTOR","score":52140,"stage":24}"""))
        .put(JSONObject("""{"rank":2,"player_id":"PLR-0000000002","display_name":"NEXUS","score":39100,"stage":21}"""))
        .put(fixture("leaderboard_weekly_easy_solo").getJSONObject("self").put("rank", 3))
}
