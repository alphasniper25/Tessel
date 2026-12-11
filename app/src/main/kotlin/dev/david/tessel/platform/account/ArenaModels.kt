package dev.david.tessel.platform.account

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

internal val arenaBoards = listOf("weekly", "monthly")
internal val arenaDifficulties = listOf("easy", "normal", "hard", "impossible")
internal val arenaModes = listOf("solo", "multiplayer")
internal val arenaPlayerId = Regex("PLR-[0-9A-Z]{10}")
internal val arenaName = Regex("[A-Z0-9_-]{3,20}")
internal val arenaPeriodKey = Regex("[0-9]{4}-(?:W[0-9]{2}|[0-9]{2})")

internal data class ArenaProfile(val playerId: String, val displayName: String) {
    companion object {
        fun parse(source: JSONObject): ArenaProfile {
            val id = source.get("player_id") as String
            val name = source.get("display_name") as String
            require(arenaPlayerId.matches(id) && arenaName.matches(name))
            return ArenaProfile(id, name)
        }
    }
}

internal data class ArenaPeriod(
    val key: String,
    val kind: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val status: String,
) {
    companion object {
        fun parse(source: JSONObject): ArenaPeriod {
            val key = source.get("key") as String
            val kind = source.get("kind") as String
            val status = source.get("status") as String
            val startsAt = source.instant("starts_at")
            val endsAt = source.instant("ends_at")
            require(kind in arenaBoards && status in listOf("open", "finalized") && startsAt < endsAt)
            require(arenaPeriodKey.matches(key) && (key.contains("-W") == (kind == "weekly")))
            require(source.get("verification_level") == "test")
            return ArenaPeriod(key, kind, startsAt, endsAt, status)
        }
    }
}

internal data class ArenaEntry(val rank: Int, val playerId: String, val displayName: String, val score: Long, val stage: Int) {
    companion object {
        fun parse(source: JSONObject): ArenaEntry {
            val profile = ArenaProfile.parse(source)
            val rank = source.nonnegativeInt("rank")
            val score = source.integer("score")
            val stage = source.nonnegativeInt("stage")
            require(rank > 0 && score >= 0 && stage <= 65535)
            return ArenaEntry(rank, profile.playerId, profile.displayName, score, stage)
        }
    }
}

internal data class ArenaStandings(val totalPlayers: Int, val entries: List<ArenaEntry>) {
    companion object {
        fun parse(source: JSONObject): ArenaStandings {
            val total = source.nonnegativeInt("total_players")
            val entries = source.getJSONArray("entries").objects(100, ArenaEntry::parse)
            require(entries.size <= total && entries.withIndex().all { (index, row) -> row.rank == index + 1 })
            require(entries.map { it.playerId }.distinct().size == entries.size)
            return ArenaStandings(total, entries)
        }
    }
}

internal data class ArenaLeaderboard(
    val period: ArenaPeriod,
    val entries: List<ArenaEntry>,
    val self: ArenaEntry?,
    val totalPlayers: Int,
    val generatedAt: Instant? = null,
) {
    companion object {
        fun parse(source: JSONObject): ArenaLeaderboard {
            val period = ArenaPeriod.parse(source.getJSONObject("period"))
            require(source.get("verification_level") == "test")
            val expectedSource = if (period.status == "open") "client_reported_unverified" else "finalized"
            require(source.get("score_source") == expectedSource)
            val standings = ArenaStandings.parse(source)
            require(source.has("self"))
            val self = if (source.isNull("self")) null else ArenaEntry.parse(source.getJSONObject("self"))
            require(self == null || self.rank <= standings.totalPlayers)
            if (self != null && self.rank <= standings.entries.size) require(standings.entries[self.rank - 1] == self)
            val generatedAt = if (source.isNull("generated_at")) null else source.instant("generated_at")
            return ArenaLeaderboard(period, standings.entries, self, standings.totalPlayers, generatedAt)
        }
    }
}

internal data class ArenaCompetitions(
    val current: Map<String, ArenaPeriod>,
    val recentFinalized: List<ArenaPeriod>,
    val serverTime: Instant,
) {
    companion object {
        fun parse(source: JSONObject): ArenaCompetitions {
            require(source.get("rewards_enabled") == false && source.get("verification_level") == "test")
            val current = source.getJSONObject("current")
            val periods = arenaBoards.associateWith { key ->
                ArenaPeriod.parse(current.getJSONObject(key)).also { require(it.kind == key) }
            }
            val recent = source.getJSONArray("recent_finalized").objects(8, ArenaPeriod::parse)
            require(recent.all { it.status == "finalized" })
            return ArenaCompetitions(periods, recent, source.instant("server_time"))
        }
    }
}

internal data class ArenaResults(val period: ArenaPeriod, val boards: Map<String, ArenaStandings>) {
    companion object {
        fun parse(source: JSONObject): ArenaResults {
            val period = ArenaPeriod.parse(source.getJSONObject("period"))
            require(period.status == "finalized")
            val boards = source.getJSONObject("boards")
            val standings = buildMap {
                for (difficulty in arenaDifficulties) for (mode in arenaModes) {
                    val key = "$difficulty/$mode"
                    put(key, ArenaStandings.parse(boards.getJSONObject(key)))
                }
            }
            return ArenaResults(period, standings)
        }
    }
}

internal data class ArenaRewards(val verificationLevel: String, val rewardsEnabled: Boolean)

private fun JSONObject.integer(key: String): Long = when (val value = get(key)) {
    is Int -> value.toLong()
    is Long -> value
    else -> throw IllegalArgumentException("Invalid Arena integer")
}

private fun JSONObject.nonnegativeInt(key: String): Int =
    integer(key).also { require(it in 0..Int.MAX_VALUE.toLong()) }.toInt()

private fun JSONObject.instant(key: String): Instant = Instant.ofEpochSecond(integer(key))

private fun <T> JSONArray.objects(max: Int, parse: (JSONObject) -> T): List<T> {
    require(length() <= max)
    return List(length()) { index -> parse(getJSONObject(index)) }
}
