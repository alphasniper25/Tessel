package dev.david.tessel.platform.dev

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class GameplayTelemetryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun consentBoundariesAndExportUseOnlyAnonymousCampaignId() = runBlocking {
        val recorder = GameplayTelemetry(context)
        recorder.deleteRetained()
        val campaign = UUID.randomUUID()
        recorder.begin(campaign, false, 1, 0, emptyMap())
        assertFalse(recorder.recording)
        assertNull(recorder.export())

        recorder.enable(true)
        recorder.setRate(10)
        recorder.begin(campaign, false, 1, 0, mapOf("gear" to listOf(mapOf("type" to "saw"))))
        recorder.event("checkpoint", 2, 100)
        recorder.finish("save_exit")
        recorder.begin(campaign, true, 2, 101, emptyMap())
        recorder.event("stage_clear", 2, 140)
        recorder.finish("victory")
        val archive = requireNotNull(recorder.export())
        ZipFile(archive).use { zip ->
            val segments = zip.entries().asSequence().map { entry ->
                zip.getInputStream(entry).bufferedReader().useLines { lines -> lines.map { JSONObject(it) }.toList() }
            }.toList()
            assertEquals(2, segments.size)
            assertEquals(1, segments.map { it.first().getString("run") }.distinct().size)
            assertEquals(setOf("start", "resume"), segments.map { it.first().getString("event") }.toSet())
            assertEquals(setOf("save_exit", "victory"),
                segments.map { it.last().getJSONObject("data").getString("outcome") }.toSet())
            assertTrue(segments.flatten().none { it.toString().contains(campaign.toString()) })
            for (segment in segments) assertEquals(listOf(1, 2, 3), segment.map { it.getInt("seq") })
        }
        assertTrue(recorder.deleteRetained())
        assertNull(recorder.export())
    }

    @Test fun incompleteFileKeepsItsValidPrefixAndGetsTerminalMarker() = runBlocking {
        val run = UUID.randomUUID()
        val segment = UUID.randomUUID()
        val writer = GameplayTelemetry(context)
        writer.deleteRetained()
        val directory = File(context.filesDir, "telemetry").also { it.mkdirs() }
        val suffix = JSONObject().put("schema", 1).put("run", run).put("segment", segment).put("seq", 1)
            .put("event", "start").put("stage", 1).put("tick", 0).put("at_ms", 0).put("data", JSONObject())
        File(directory, "${run}_${segment}.jsonl").writeText("$suffix\n{\"seq\":")
        val recovered = GameplayTelemetry(context)
        val archive = requireNotNull(recovered.export())
        ZipFile(archive).use { zip ->
            val lines = zip.getInputStream(zip.entries().nextElement()).bufferedReader().readLines()
            assertEquals(2, lines.size)
            assertEquals("start", JSONObject(lines.first()).getString("event"))
            val end = JSONObject(lines.last())
            assertEquals(2, end.getInt("seq"))
            assertEquals("incomplete", end.getJSONObject("data").getString("outcome"))
        }
        recovered.deleteRetained()
        Unit
    }
}
