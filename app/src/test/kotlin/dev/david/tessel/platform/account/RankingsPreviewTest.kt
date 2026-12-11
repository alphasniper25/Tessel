package dev.david.tessel.platform.account

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RankingsPreviewTest {
    private fun fixture() = JSONObject(
        """{"revision":"0.2","test":true,"rewardsEnabled":false,"endsAt":"2026-12-14T00:00:00Z",
            "entries":[{"rank":1,"alias":"Player One","stage":12,"score":840}]}"""
    )

    @Test fun labeledFixtureCanBeDisplayed() {
        val preview = checkNotNull(RankingsPreview.parse(fixture()))
        assertEquals(RankingsPreview.Entry(1, "Player One", 12, 840), preview.entries.single())
    }

    @Test fun unsupportedLiveRewardAndMalformedBoardsAreRejected() {
        for ((key, value) in listOf(
            "revision" to "1", "test" to false, "rewardsEnabled" to true, "endsAt" to "Unknown"
        )) {
            assertNull(key, RankingsPreview.parse(fixture().put(key, value)))
        }
    }
}
