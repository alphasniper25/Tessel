package dev.david.tessel.platform.update

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class TestReleaseChannelTest {
    @Test fun matchingChannelUsesIntegerBuildCodeAndPublishedMetadata() {
        val json = metadata(UpdateChannel.EXPERIMENTAL, 101).put("body", "Experimental test changes")
        val release = TestReleaseChannel.newerRelease(json, UpdateChannel.EXPERIMENTAL, 99)!!

        assertEquals(101L, release.code)
        assertEquals("Experimental test changes", release.notes)
        assertEquals(42L, release.bytes)
        assertEquals("a".repeat(64), release.sha256)
        assertNull(TestReleaseChannel.newerRelease(json, UpdateChannel.EXPERIMENTAL, 101))
        assertNull(TestReleaseChannel.newerRelease(json, UpdateChannel.EXPERIMENTAL, 102))
        assertNotNull(TestReleaseChannel.newerRelease(metadata(UpdateChannel.STABLE, 110), UpdateChannel.STABLE, 101))
    }

    @Test fun rejectsDraftsWrongChannelsAndAmbiguousArtifacts() {
        val draft = metadata(UpdateChannel.STABLE, 101).put("draft", true)
        val experimental = metadata(UpdateChannel.EXPERIMENTAL, 101)
        val wrongStability = metadata(UpdateChannel.STABLE, 101).put("prerelease", true)
        val multiple = metadata(UpdateChannel.STABLE, 101)
        multiple.getJSONArray("assets").put(asset(UpdateChannel.STABLE, 102))

        for (invalid in listOf(draft, experimental, wrongStability, multiple)) {
            assertThrows(IOException::class.java) { TestReleaseChannel.newerRelease(invalid, UpdateChannel.STABLE, 90) }
        }
        val onlyOtherArtifacts = metadata(UpdateChannel.STABLE, 101)
            .put("assets", JSONArray().put(asset(UpdateChannel.EXPERIMENTAL, 101)))
        assertNull(TestReleaseChannel.newerRelease(onlyOtherArtifacts, UpdateChannel.STABLE, 90))
    }

    @Test fun requiresDigestAndExactTrustedAssetUrl() {
        val noDigest = asset(UpdateChannel.EXPERIMENTAL, 101).apply { remove("digest") }
        val foreign = asset(UpdateChannel.EXPERIMENTAL, 101).put("browser_download_url", "https://example.test/other.apk")
        val empty = asset(UpdateChannel.EXPERIMENTAL, 101).put("size", 0)
        val invalidCode = asset(UpdateChannel.EXPERIMENTAL, 9_999_999_999)
        for (invalid in listOf(noDigest, foreign, empty, invalidCode)) {
            val response = metadata(UpdateChannel.EXPERIMENTAL, 101).put("assets", JSONArray().put(invalid))
            assertThrows(IOException::class.java) { TestReleaseChannel.newerRelease(response, UpdateChannel.EXPERIMENTAL, 90) }
        }
        assertTrue(TestReleaseChannel.trustedAssetRedirect(URI("https://release-assets.githubusercontent.com/apk?signature=example")))
        assertFalse(TestReleaseChannel.trustedAssetRedirect(URI("http://release-assets.githubusercontent.com/apk")))
        assertFalse(TestReleaseChannel.trustedAssetRedirect(URI("https://release-assets.githubusercontent.com.example.test/apk")))
        assertFalse(TestReleaseChannel.trustedAssetRedirect(URI("https://attacker@release-assets.githubusercontent.com/apk")))
    }

    @Test fun downloadedApkMustMatchPackageExpectedBuildAndPermanentSigner() {
        val channel = UpdateChannel.EXPERIMENTAL
        val release = TestReleaseChannel.newerRelease(metadata(channel, 101), channel, 90)!!
        val pkg = TestReleaseChannel.PACKAGE
        val cert = TestReleaseChannel.SIGNER_SHA256
        assertTrue(TestReleaseChannel.matchesApk(pkg, 101, cert, release, 90))
        assertFalse(TestReleaseChannel.matchesApk("com.kreatonik.tessel", 101, cert, release, 90))
        assertFalse(TestReleaseChannel.matchesApk(pkg, 100, cert, release, 90))
        assertFalse(TestReleaseChannel.matchesApk(pkg, 101, cert, release, 101))
        assertFalse(TestReleaseChannel.matchesApk(pkg, 101, null, release, 90))
        assertFalse(TestReleaseChannel.matchesApk(pkg, 101, "0".repeat(64), release, 90))
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            sha256("abc".toByteArray()),
        )
    }

    private fun metadata(channel: UpdateChannel, code: Long) = JSONObject()
        .put("tag_name", "tessel-test-${channel.slug}")
        .put("draft", false)
        .put("prerelease", channel == UpdateChannel.EXPERIMENTAL)
        .put("assets", JSONArray().put(asset(channel, code)))

    private fun asset(channel: UpdateChannel, code: Long): JSONObject {
        val name = "TESSEL-test-${channel.slug}-$code.apk"
        return JSONObject().put("name", name).put("state", "uploaded")
            .put("size", 42).put("digest", "sha256:${"A".repeat(64)}")
            .put("browser_download_url", "https://github.com/alphasniper25/Tessel/releases/download/tessel-test-${channel.slug}/$name")
    }
}
