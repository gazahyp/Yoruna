package tachiyomi.domain.release.interactor

import dev.zacsweers.metro.Inject
import tachiyomi.domain.release.model.Release
import tachiyomi.domain.release.service.ReleaseService

@Inject
class GetApplicationRelease(
    private val service: ReleaseService,
) {
    suspend fun await(arguments: Arguments): Result {
        val release = service.latest(arguments) ?: return Result.NoNewUpdate

        // Check if latest version is different from current version
        val isNewVersion = isNewVersion(
            arguments.isNightly,
            arguments.commitCount,
            arguments.versionName,
            release.version,
        )
        return when {
            isNewVersion -> Result.NewUpdate(release)
            else -> Result.NoNewUpdate
        }
    }

    private fun isNewVersion(
        isNightly: Boolean,
        commitCount: Int,
        versionName: String,
        versionTag: String,
    ): Boolean {
        // Removes prefixes like "r" or "v"
        val newVersion = versionTag.replace("[^\\d.]".toRegex(), "")
        return if (isNightly) {
            // Nightly builds: based on releases in "mihonapp/mihon-preview" repo
            // tagged as something like "r1234"
            newVersion.toInt() > commitCount
        } else {
            // Release builds: tagged as something like "v0.1.2"
            compareVersions(newVersion, versionName.replace("[^\\d.]".toRegex(), "")) > 0
        }
    }

    /** The first part that differs decides, and a missing part counts as 0. */
    private fun compareVersions(first: String, second: String): Int {
        val firstParts = first.split(".").map { it.toIntOrNull() ?: 0 }
        val secondParts = second.split(".").map { it.toIntOrNull() ?: 0 }
        return (0 until maxOf(firstParts.size, secondParts.size))
            .map { firstParts.getOrElse(it) { 0 }.compareTo(secondParts.getOrElse(it) { 0 }) }
            .firstOrNull { it != 0 }
            ?: 0
    }
    data class Arguments(
        val isFoss: Boolean,
        val isNightly: Boolean,
        val commitCount: Int,
        val versionName: String,
        val repository: String,
        val forceCheck: Boolean = false,
    )

    sealed interface Result {
        data class NewUpdate(val release: Release) : Result
        data object NoNewUpdate : Result
        data object OsTooOld : Result
    }
}
