package dev.david.tessel.platform.account

import org.json.JSONObject
import java.time.Instant

/** Read-only fixture contract for the proposed rankings UI. The shipped app has no configured origin. */
internal data class RankingsPreview(val endsAt: Instant, val entries: List<Entry>) {
    data class Entry(val rank: Int, val alias: String, val stage: Int, val score: Long)

    companion object {
        fun parse(source: JSONObject): RankingsPreview? = runCatching {
            require(source.getString("revision") == "0.2" && source.getBoolean("test"))
            require(!source.optBoolean("rewardsEnabled"))
            val array = source.getJSONArray("entries")
            require(array.length() <= 50)
            val rows = List(array.length()) { index ->
                val row = array.getJSONObject(index)
                val rank = row.getInt("rank")
                val alias = row.getString("alias")
                val stage = row.getInt("stage")
                val score = row.getLong("score")
                require(rank in 1..1_000_000 && stage in 0..50 && score >= 0)
                require(alias.length in 1..28 && alias.all { it.isLetterOrDigit() || it in " _-" })
                Entry(rank, alias, stage, score)
            }
            require(rows.zipWithNext().all { (first, next) -> first.rank < next.rank })
            RankingsPreview(Instant.parse(source.getString("endsAt")), rows)
        }.getOrNull()
    }
}
