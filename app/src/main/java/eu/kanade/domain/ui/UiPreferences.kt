package eu.kanade.domain.ui

import android.text.format.DateFormat
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.ui.model.AppTheme
import eu.kanade.domain.ui.model.TabletUiMode
import eu.kanade.domain.ui.model.ThemeMode
import eu.kanade.domain.ui.model.TimeFormat
import logcat.LogPriority
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.core.common.preference.getEnum
import tachiyomi.core.common.util.system.logcat
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

@Inject
@SingleIn(AppScope::class)
class UiPreferences(
    preferenceStore: PreferenceStore,
) {

    val themeMode: Preference<ThemeMode> = preferenceStore.getEnum("pref_theme_mode_key", ThemeMode.DARK)

    val appTheme: Preference<AppTheme> = preferenceStore.getEnum("pref_app_theme", AppTheme.KACA_MALAM)

    val themeDarkAmoled: Preference<Boolean> = preferenceStore.getBoolean("pref_theme_dark_amoled_key", false)

    val themeSceneMotion: Preference<Boolean> = preferenceStore.getBoolean("theme_scene_motion", true)

    val themeBlur: Preference<Boolean> = preferenceStore.getBoolean("theme_blur", true)

    /** Leaves out what only looks nice and costs work: moving scenery, blur, bounces and sharper covers. */
    val lightMode: Preference<Boolean> = preferenceStore.getBoolean("light_mode", false)

    val relativeTime: Preference<Boolean> = preferenceStore.getBoolean("relative_time_v2", true)

    val dateFormat: Preference<String> = preferenceStore.getString("app_date_format", "")

    val timeFormat: Preference<TimeFormat> = preferenceStore.getEnum("app_time_format", TimeFormat.FOLLOW_LANGUAGE)

    val tabletUiMode: Preference<TabletUiMode> = preferenceStore.getEnum("tablet_ui_mode", TabletUiMode.AUTOMATIC)

    val imagesInDescription: Preference<Boolean> = preferenceStore.getBoolean("pref_render_images_description", true)

    val musicBubble: Preference<Boolean> = preferenceStore.getBoolean("music_bubble", true)

    /** Where the music bubble is, as a part of the free width and height: 0 is left or top, 1 is right or bottom. */
    val musicBubbleX: Preference<Float> = preferenceStore.getFloat("music_bubble_x", 1f)
    val musicBubbleY: Preference<Float> = preferenceStore.getFloat("music_bubble_y", 0.7f)

    /** In percent of what the phone plays. */
    val musicVolume: Preference<Int> = preferenceStore.getInt("music_volume", 100)
    val musicRepeat: Preference<Boolean> = preferenceStore.getBoolean("music_repeat", false)
    val musicAdBlock: Preference<Boolean> = preferenceStore.getBoolean("music_ad_block", true)
    val musicLyrics: Preference<Boolean> = preferenceStore.getBoolean("music_lyrics", false)

    /** 0 is no goal. */
    val readingGoalMinutes: Preference<Int> = preferenceStore.getInt("reading_goal_minutes", 0)

    /** See [ReadingGoal]. */
    val readingDays: Preference<String> = preferenceStore.getString("reading_days", "")

    /** The most days in a row that reached the goal. */
    val readingRecord: Preference<Int> = preferenceStore.getInt("reading_record", 0)

    /** The name on cards and lists that the user shares. */
    val socialName: Preference<String> = preferenceStore.getString("social_name", "")

    /** See [eu.kanade.domain.manga.SecretManga]. */
    val secretManga: Preference<Set<String>> = preferenceStore.getStringSet("secret_manga", emptySet())

    /** See [eu.kanade.tachiyomi.ui.journal.StorySoFar]. */
    val storySoFar: Preference<Boolean> = preferenceStore.getBoolean("story_so_far", true)

    /** See [eu.kanade.tachiyomi.ui.journal.AutoShelf]. */
    val autoShelves: Preference<Boolean> = preferenceStore.getBoolean("library_auto_shelves", true)

    /** See [eu.kanade.tachiyomi.data.library.ChapterDigest]. */
    val chapterDigest: Preference<Boolean> = preferenceStore.getBoolean("chapter_digest_daily", false)
    val chapterDigestHour: Preference<Int> = preferenceStore.getInt("chapter_digest_hour", 19)

    companion object {
        fun dateFormat(format: String, locale: Locale): DateTimeFormatter = when (format) {
            "" -> DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(locale)
            else -> DateTimeFormatter.ofPattern(format, locale)
        }

        fun timeFormat(timeFormat: TimeFormat, locale: Locale, is24HourSystem: Boolean): DateTimeFormatter {
            val use24Hours = when (timeFormat) {
                TimeFormat.FOLLOW_LANGUAGE -> {
                    return DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
                }

                TimeFormat.FOLLOW_SYSTEM -> is24HourSystem
                TimeFormat.HOURS_24 -> true
                TimeFormat.HOURS_12 -> false
            }

            val skeleton = if (use24Hours) "Hm" else "hm"
            val pattern = DateFormat.getBestDateTimePattern(locale, skeleton)
            return try {
                DateTimeFormatter.ofPattern(pattern, locale)
            } catch (e: IllegalArgumentException) {
                val fallbackPattern = if (use24Hours) "HH:mm" else "h:mm a"
                logcat(LogPriority.ERROR, e) {
                    "Failed to apply best pattern ('$pattern'), falling back to '$fallbackPattern'"
                }
                DateTimeFormatter.ofPattern(fallbackPattern, locale)
            }
        }

        fun dateTimeFormat(
            dateFormat: String,
            timeFormat: TimeFormat,
            locale: Locale,
            is24HourSystem: Boolean,
        ): DateTimeFormatter {
            return DateTimeFormatterBuilder()
                .append(dateFormat(dateFormat, locale))
                .appendLiteral(' ')
                .append(timeFormat(timeFormat, locale, is24HourSystem))
                .toFormatter(locale)
        }
    }
}
