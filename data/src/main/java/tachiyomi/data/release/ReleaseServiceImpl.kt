package tachiyomi.data.release

import android.os.Build
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import logcat.LogPriority
import okhttp3.Request
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.release.interactor.GetApplicationRelease
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService
import java.io.IOException

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class ReleaseServiceImpl(
    private val networkService: NetworkHelper,
    private val json: Json,
) : ReleaseService {

    override suspend fun latest(arguments: GetApplicationRelease.Arguments): Release? {
        val release = withContext(Dispatchers.IO) {
            try {
                fromApi(arguments.repository)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e) { "GitHub API did not answer, reading the release page" }
                fromPage(arguments.repository)
            }
        }

        val downloadLink = getDownloadLink(release = release, isFoss = arguments.isFoss) ?: return null

        return Release(
            version = release.version,
            info = release.info.substringBeforeLast("<!-->").replace(gitHubUsernameMentionRegex) { mention ->
                "[${mention.value}](https://github.com/${mention.value.substring(1)})"
            },
            releaseLink = release.releaseLink,
            downloadLink = downloadLink,
        )
    }

    private suspend fun fromApi(repository: String): GithubRelease = with(json) {
        networkService.client
            .newCall(GET("https://api.github.com/repos/$repository/releases/latest"))
            .awaitSuccess()
            .parseAs<GithubRelease>()
    }

    private suspend fun fromPage(repository: String): GithubRelease {
        val releases = "https://github.com/$repository/releases"
        // The address of the newest release is enough, so the page itself is not downloaded
        val newest = networkService.client
            .newCall(Request.Builder().url("$releases/latest").head().build())
            .awaitSuccess()
            .use { it.request.url.toString() }
        val tag = GithubReleasePage.tag(newest) ?: throw IOException("No release found at $newest")
        val assets = GithubReleasePage.assets(read("$releases/expanded_assets/$tag"), repository)
        val notes = try {
            GithubReleasePage.notes(read("$releases.atom"), tag)
        } catch (e: IOException) {
            // An update without its notes is better than no update
            logcat(LogPriority.WARN, e)
            ""
        }
        return GithubRelease(version = tag, info = notes, releaseLink = "$releases/tag/$tag", assets = assets)
    }

    private suspend fun read(url: String): String =
        networkService.client.newCall(GET(url)).awaitSuccess().use { it.body.string() }

    private fun getDownloadLink(release: GithubRelease, isFoss: Boolean): String? {
        // A release can hold other files too.
        val map = release.assets.filter { it.name.endsWith(".apk") }.associate { asset ->
            BUILD_TYPES.find { "-$it" in asset.name } to asset.downloadLink
        }

        return if (!isFoss) {
            Build.SUPPORTED_ABIS.firstNotNullOfOrNull { map[it] } ?: map[null]
        } else {
            map[FOSS]
        }
    }

    companion object {
        private const val FOSS = "foss"
        private val BUILD_TYPES = listOf(FOSS, "arm64-v8a", "armeabi-v7a", "x86_64", "x86")

        /**
         * Regular expression that matches a mention to a valid GitHub username, like it's
         * done in GitHub Flavored Markdown. It follows these constraints:
         *
         * - Alphanumeric with single hyphens (no consecutive hyphens)
         * - Cannot begin or end with a hyphen
         * - Max length of 39 characters
         *
         * Reference: https://stackoverflow.com/a/30281147
         */
        private val gitHubUsernameMentionRegex = """\B@([a-z0-9](?:-(?=[a-z0-9])|[a-z0-9]){0,38}(?<=[a-z0-9]))"""
            .toRegex(RegexOption.IGNORE_CASE)
    }
}
