package dev.david.tessel.platform.account

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.net.URL
import java.security.cert.Certificate
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArenaClientTest {
    private val token = "local_test_session_bearer"

    @Test fun capturedStagingRequestsAndResponsesMatch() = runBlocking {
        val create = fixture("profile_create")
        val profile = client(create).profile("docs-demo")
        assertEquals("PLR-6Z9193JQEC", profile.playerId)
        assertEquals(profile, client(fixture("profile_reread")).profile())
        assertEquals(profile, client(fixture("profile_lookup")).lookup(profile.playerId))

        val leaderboard = client(fixture("leaderboard_weekly_easy_solo")).leaderboard("weekly", "easy", "solo")
        assertEquals(1, leaderboard.totalPlayers)
        assertEquals(leaderboard.entries.single(), leaderboard.self)
        assertEquals(2500L, leaderboard.entries.single().score)
        assertEquals(Instant.parse("2026-12-14T00:00:00Z"), leaderboard.period.endsAt)
        assertEquals(Instant.ofEpochSecond(1797008504), leaderboard.generatedAt)

        val competitions = client(fixture("competitions_current")).competitions()
        assertEquals(setOf("weekly", "monthly"), competitions.current.keys)
        assertEquals(Instant.ofEpochSecond(1797008504), competitions.serverTime)
        assertTrue(competitions.recentFinalized.isEmpty())
        assertFalse(client(fixture("rewards_listing")).rewards().rewardsEnabled)
    }

    @Test fun finalResultsAndStatusFailures() = runBlocking {
        val open = fixture("competition_results_open_period")
        assertEquals(409, (runCatching { client(open).results("2026-W50") }.exceptionOrNull() as ArenaException).status)
        val finalized = fixture("leaderboard_weekly_easy_solo").getJSONObject("response").getJSONObject("period")
            .put("status", "finalized")
        val boards = JSONObject()
        for (difficulty in arenaDifficulties) for (mode in arenaModes) {
            boards.put("$difficulty/$mode", JSONObject("""{"total_players":0,"entries":[]}"""))
        }
        open.put("response_status", 200).put("response", JSONObject().put("period", finalized).put("boards", boards))
        assertEquals(8, client(open).results("2026-W50").boards.size)

        val expired = fixture("profile_reread").put("response_status", 401)
        assertEquals(401, (runCatching { client(expired).profile() }.exceptionOrNull() as ArenaException).status)
        val redirect = fixture("profile_reread").put("response_status", 302)
        assertEquals(302, (runCatching { client(redirect).profile() }.exceptionOrNull() as ArenaException).status)
    }

    @Test fun failsClosedWithoutConfiguredHttpsAndAccountsSession() = runBlocking {
        for (origin in listOf("", "http://localhost", "https://x.test@outside.test", "https://x.test/../other", "https://x.test/x?query")) {
            val client = ArenaClient(memory(token), origin) { error("Unconfigured client opened a connection") }
            assertFalse(client.configured)
            assertTrue(runCatching { client.profile() }.isFailure)
        }
        val signedOut = ArenaClient(memory(null), "https://arena.example.test") { error("Signed-out client opened a connection") }
        assertFalse(signedOut.signedIn())
        assertEquals(401, (runCatching { signedOut.profile() }.exceptionOrNull() as ArenaException).status)
        val invalidSession = ArenaClient(memory("bad\r\nheader"), "https://arena.example.test") { error("Invalid session opened a connection") }
        assertEquals("Invalid accounts session", runCatching { invalidSession.profile() }.exceptionOrNull()?.message)
    }

    @Test fun rejectsRewardActivationAndUnexpectedBoardData() = runBlocking {
        val paid = fixture("rewards_listing")
        paid.getJSONObject("response").put("rewards_enabled", true)
        assertTrue(runCatching { client(paid).rewards() }.isFailure)
        val wrongBoard = fixture("leaderboard_weekly_easy_solo")
        wrongBoard.getJSONObject("response").put("mode", "multiplayer")
        assertTrue(runCatching { client(wrongBoard).leaderboard("weekly", "easy", "solo") }.isFailure)
        val unrecognizedVerification = fixture("leaderboard_weekly_easy_solo")
        unrecognizedVerification.getJSONObject("response").put("verification_level", "verified")
        assertTrue(runCatching { client(unrecognizedVerification).leaderboard("weekly", "easy", "solo") }.isFailure)
    }

    private fun fixture(name: String): JSONObject {
        val data = checkNotNull(javaClass.getResourceAsStream("/arena-v1-staging-fixtures.json"))
            .bufferedReader().use { JSONObject(it.readText()) }.getJSONArray("requests")
        return (0 until data.length()).map(data::getJSONObject).first { it.getString("name") == name }
    }

    private fun memory(token: String?) = object : SessionStorage {
        override fun read(): String? = token
        override fun write(value: String) = error("Arena must not write the session")
        override fun clear() = error("Arena must not clear the accounts session")
    }

    private fun client(example: JSONObject) = ArenaClient(memory(token), "https://arena.example.test/staging/") { url ->
        assertEquals("https://arena.example.test/staging" + example.getString("path"), url.toString())
        object : HttpsURLConnection(url) {
            val posted = ByteArrayOutputStream()
            override fun getOutputStream() = posted
            override fun getResponseCode(): Int {
                assertEquals(example.getString("method"), requestMethod)
                assertEquals("application/json", getRequestProperty("Content-Type"))
                assertEquals("Bearer $token", getRequestProperty("Authorization"))
                assertFalse(instanceFollowRedirects)
                assertEquals(example.getJSONObject("request_body").toString(), JSONObject(posted.toString("UTF-8")).toString())
                return example.getInt("response_status")
            }
            override fun getInputStream() = example.getJSONObject("response").toString().byteInputStream()
            override fun getCipherSuite() = "fixture"
            override fun getLocalCertificates(): Array<Certificate>? = null
            override fun getServerCertificates(): Array<Certificate>? = null
            override fun usingProxy() = false
            override fun connect() = Unit
            override fun disconnect() = Unit
        }
    }
}
