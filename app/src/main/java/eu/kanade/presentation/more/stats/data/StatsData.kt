package eu.kanade.presentation.more.stats.data

sealed interface StatsData {

    data class Overview(
        val libraryMangaCount: Int,
        val completedMangaCount: Int,
        val totalReadDuration: Long,
    ) : StatsData

    data class Titles(
        val globalUpdateItemCount: Int,
        val startedMangaCount: Int,
        val localMangaCount: Int,
    ) : StatsData

    data class Chapters(
        val totalChapterCount: Int,
        val readChapterCount: Int,
        val downloadCount: Int,
    ) : StatsData

    /**
     * @param genres the ones that were read the longest, most first.
     * @param durationPerHour the reading time in each hour of the day, or empty when nothing was read.
     */
    data class Habits(
        val genres: List<Genre>,
        val durationPerHour: List<Long>,
    ) : StatsData {
        data class Genre(val name: String, val readDuration: Long)
    }

    data class Trackers(
        val trackedTitleCount: Int,
        val meanScore: Double,
        val trackerCount: Int,
    ) : StatsData
}
