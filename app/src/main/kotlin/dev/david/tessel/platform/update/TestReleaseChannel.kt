package dev.david.tessel.platform.update

import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

internal class UpdateFailure(message: String) : IOException(message)

enum class UpdateChannel(val label: String, internal val slug: String) {
    STABLE("Stable", "stable"),
    EXPERIMENTAL("Experimental", "experimental"),
}

class Release internal constructor(
    val code: Long,
    val notes: String,
    val bytes: Long,
    internal val url: URI,
    internal val sha256: String,
)

/** Only the two owner-maintained sideload release tags and their named APKs are eligible. */
internal object TestReleaseChannel {
    const val PACKAGE = "com.kreatonik.tessel.debug"
    const val SIGNER_SHA256 = "9fd3c6ade8dfb2b7d9912f0c6f028d810aed8b9fa5914eee594ee992b91fdc19"
    private const val REPO = "alphasniper25/Tessel"
    private const val MAX_BYTES = 500L * 1024 * 1024
    private val digestPattern = Regex("sha256:([a-fA-F0-9]{64})")

    private fun tag(channel: UpdateChannel) = "tessel-test-${channel.slug}"

    fun endpoint(channel: UpdateChannel) = URI("https://api.github.com/repos/$REPO/releases/tags/${tag(channel)}")

    fun newerRelease(json: JSONObject, channel: UpdateChannel, installedCode: Long): Release? {
        val tag = tag(channel)
        if (json.getString("tag_name") != tag || json.getBoolean("draft") ||
            json.getBoolean("prerelease") != (channel == UpdateChannel.EXPERIMENTAL)
        ) throw UpdateFailure("The GitHub release does not match the selected update channel.")

        val name = Regex("TESSEL-test-${channel.slug}-([1-9][0-9]{0,9})\\.apk")
        val assets = json.getJSONArray("assets")
        val candidates = (0 until assets.length()).map(assets::getJSONObject).filter {
            name.matches(it.getString("name"))
        }
        if (candidates.isEmpty()) return null
        val asset = candidates.singleOrNull() ?: throw UpdateFailure("The update channel has more than one test APK.")
        val filename = asset.getString("name")
        val code = name.matchEntire(filename)!!.groupValues[1].toLong()
        if (code > Int.MAX_VALUE) throw UpdateFailure("The update has an invalid build number.")
        if (code <= installedCode) return null

        val url = URI("https://github.com/$REPO/releases/download/$tag/$filename")
        val bytes = asset.getLong("size")
        val digest = digestPattern.matchEntire(asset.optString("digest"))?.groupValues?.get(1)
        if (digest == null || bytes !in 1..MAX_BYTES || asset.getString("browser_download_url") != url.toString() ||
            asset.getString("state") != "uploaded"
        ) throw UpdateFailure("The update asset is missing trusted download metadata.")

        return Release(code, json.optString("body").trim().take(1_000), bytes, url, digest.lowercase(Locale.ROOT))
    }

    fun trustedAssetRedirect(uri: URI): Boolean =
        uri.scheme == "https" && uri.userInfo == null && uri.port in listOf(-1, 443) && uri.fragment == null &&
            uri.host in listOf("release-assets.githubusercontent.com", "objects.githubusercontent.com")

    fun matchesApk(packageName: String, versionCode: Long, signerSha256: String?, release: Release, installedCode: Long): Boolean =
        packageName == PACKAGE && versionCode == release.code && versionCode > installedCode && signerSha256 == SIGNER_SHA256
}

internal fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).hexSha256()

internal fun ByteArray.hexSha256(): String = joinToString("") { "%02x".format(Locale.ROOT, it) }
