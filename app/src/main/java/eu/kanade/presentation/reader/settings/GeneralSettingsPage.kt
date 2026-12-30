package eu.kanade.presentation.reader.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences
import eu.kanade.tachiyomi.ui.reader.setting.ReaderPreferences.OneHandedMode
import eu.kanade.tachiyomi.ui.reader.setting.ReaderSettingsViewModel
import eu.kanade.tachiyomi.ui.reader.setting.ReadingMode
import eu.kanade.tachiyomi.util.system.hasDisplayCutout
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.CheckboxItem
import tachiyomi.presentation.core.components.SettingsChipRow
import tachiyomi.presentation.core.components.SettingsItemsPaddings
import tachiyomi.presentation.core.components.SliderItem
import tachiyomi.presentation.core.components.material.FilterChip
import tachiyomi.presentation.core.components.material.padding
import tachiyomi.presentation.core.i18n.pluralStringResource
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import java.util.Locale

private val themes = listOf(
    MR.strings.black_background to 1,
    MR.strings.gray_background to 2,
    MR.strings.white_background to 0,
    MR.strings.automatic_background to 3,
)

/** The languages of most comics. The settings of the app have all of them. */
private val comicLanguages = listOf("", "ja", "ko", "zh", "en")

private val flashColors = listOf(
    MR.strings.pref_flash_style_black to ReaderPreferences.FlashColor.BLACK,
    MR.strings.pref_flash_style_white to ReaderPreferences.FlashColor.WHITE,
    MR.strings.pref_flash_style_white_black to ReaderPreferences.FlashColor.WHITE_BLACK,
)

@Composable
internal fun ColumnScope.GeneralPage(viewModel: ReaderSettingsViewModel) {
    val readerTheme by viewModel.preferences.readerTheme.collectAsState()

    val flashPageState by viewModel.preferences.flashOnPageChange.collectAsState()

    val flashMillisPref = viewModel.preferences.flashDurationMillis
    val flashMillis by flashMillisPref.collectAsState()

    val flashIntervalPref = viewModel.preferences.flashPageInterval
    val flashInterval by flashIntervalPref.collectAsState()

    val flashColorPref = viewModel.preferences.flashColor
    val flashColor by flashColorPref.collectAsState()

    val isTranslating by viewModel.preferences.translatePages.collectAsState()
    if (isTranslating) TranslationSettings(viewModel)

    SettingsChipRow(MR.strings.pref_reader_theme) {
        themes.map { (labelRes, value) ->
            FilterChip(
                selected = readerTheme == value,
                onClick = { viewModel.preferences.readerTheme.set(value) },
                label = { Text(stringResource(labelRes)) },
            )
        }
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_show_page_number),
        pref = viewModel.preferences.showPageNumber,
    )

    val oneHandedMode by viewModel.preferences.oneHandedMode.collectAsState()
    SettingsChipRow(MR.strings.one_handed) {
        OneHandedMode.entries.forEach {
            FilterChip(
                selected = oneHandedMode == it,
                onClick = { viewModel.preferences.oneHandedMode.set(it) },
                label = { Text(stringResource(it.titleRes)) },
            )
        }
    }

    val verticalNavigatorModes by viewModel.preferences.verticalNavigator.collectAsState()

    SettingsChipRow(MR.strings.pref_vertical_navigator) {
        ReadingMode.entries.filter { it != ReadingMode.DEFAULT }.forEach { mode ->
            FilterChip(
                selected = verticalNavigatorModes.contains(mode),
                onClick = {
                    val newModes = if (verticalNavigatorModes.contains(mode)) {
                        verticalNavigatorModes - mode
                    } else {
                        verticalNavigatorModes + mode
                    }
                    viewModel.preferences.verticalNavigator.set(newModes)
                },
                label = { Text(stringResource(mode.stringRes)) },
            )
        }
    }

    if (verticalNavigatorModes.isNotEmpty()) {
        val verticalNavigatorHeightPref = viewModel.preferences.verticalNavigatorHeight
        val verticalNavigatorHeight by verticalNavigatorHeightPref.collectAsState()

        if (oneHandedMode == OneHandedMode.OFF) {
            CheckboxItem(
                label = stringResource(MR.strings.pref_webtoon_vertical_navigator_on_left),
                pref = viewModel.preferences.verticalNavigatorOnLeft,
            )
        }

        SliderItem(
            label = stringResource(MR.strings.pref_vertical_navigator_height),
            value = verticalNavigatorHeight,
            valueRange = 65..100,
            steps = 6,
            onChange = { verticalNavigatorHeightPref.set(it) },
        )
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_fullscreen),
        pref = viewModel.preferences.fullscreen,
    )

    val isFullscreen by viewModel.preferences.fullscreen.collectAsState()
    if (LocalActivity.current?.hasDisplayCutout() == true && isFullscreen) {
        CheckboxItem(
            label = stringResource(MR.strings.pref_cutout_short),
            pref = viewModel.preferences.drawUnderCutout,
        )
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_keep_screen_on),
        pref = viewModel.preferences.keepScreenOn,
    )

    CheckboxItem(
        label = stringResource(MR.strings.pref_read_with_long_tap),
        pref = viewModel.preferences.readWithLongTap,
    )

    CheckboxItem(
        label = stringResource(MR.strings.pref_always_show_chapter_transition),
        pref = viewModel.preferences.alwaysShowChapterTransition,
    )

    CheckboxItem(
        label = stringResource(MR.strings.pref_skip_promo_pages),
        pref = viewModel.preferences.skipPromoPages,
    )

    val hiddenPages by viewModel.hiddenPagesFlow.collectAsState()
    if (hiddenPages > 0) {
        Row(
            modifier = Modifier.padding(horizontal = SettingsItemsPaddings.Horizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = pluralStringResource(MR.plurals.promo_pages_hidden, hiddenPages, hiddenPages),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = viewModel.onShowHiddenPages) { Text(stringResource(MR.strings.promo_pages_show)) }
        }
    }

    CheckboxItem(
        label = stringResource(MR.strings.pref_page_transitions),
        pref = viewModel.preferences.pageTransitions,
    )

    CheckboxItem(
        label = stringResource(MR.strings.pref_flash_page),
        pref = viewModel.preferences.flashOnPageChange,
    )
    if (flashPageState) {
        SliderItem(
            value = flashMillis / ReaderPreferences.MILLI_CONVERSION,
            valueRange = 1..15,
            label = stringResource(MR.strings.pref_flash_duration),
            valueString = stringResource(MR.strings.pref_flash_duration_summary, flashMillis),
            onChange = { flashMillisPref.set(it * ReaderPreferences.MILLI_CONVERSION) },
            pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        SliderItem(
            value = flashInterval,
            valueRange = 1..10,
            label = stringResource(MR.strings.pref_flash_page_interval),
            valueString = pluralStringResource(MR.plurals.pref_pages, flashInterval, flashInterval),
            onChange = {
                flashIntervalPref.set(it)
            },
            pillColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        SettingsChipRow(MR.strings.pref_flash_with) {
            flashColors.map { (labelRes, value) ->
                FilterChip(
                    selected = flashColor == value,
                    onClick = { flashColorPref.set(value) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
        }
    }
}

@Composable
private fun TranslationSettings(viewModel: ReaderSettingsViewModel) {
    val preferences = viewModel.preferences
    var showGlossary by rememberSaveable { mutableStateOf(false) }
    if (showGlossary) GlossaryDialog(preferences, onDismissRequest = { showGlossary = false })
    val progress by viewModel.chapterTranslationFlow.collectAsState()
    FlowRow(
        modifier = Modifier.padding(horizontal = SettingsItemsPaddings.Horizontal),
        horizontalArrangement = Arrangement.spacedBy(MaterialTheme.padding.small),
    ) {
        OutlinedButton(
            onClick = if (progress == null) viewModel.onTranslateChapter else viewModel.onStopChapterTranslation,
        ) {
            Text(
                progress?.let { stringResource(MR.strings.translate_chapter_stop, it.done, it.total) }
                    ?: stringResource(MR.strings.translate_chapter),
            )
        }
        OutlinedButton(onClick = { showGlossary = true }) {
            Text(stringResource(MR.strings.pref_translate_glossary))
        }
    }
    val language by preferences.translateFrom.collectAsState()
    SettingsChipRow(MR.strings.pref_translate_from) {
        // One that was chosen in the settings of the app belongs here too
        (comicLanguages + language).distinct().forEach { tag ->
            FilterChip(
                selected = language == tag,
                onClick = { preferences.translateFrom.set(tag) },
                label = {
                    Text(
                        if (tag.isEmpty()) {
                            stringResource(MR.strings.translate_from_automatic)
                        } else {
                            Locale.forLanguageTag(tag).let { it.getDisplayName(it) }.replaceFirstChar(Char::uppercase)
                        },
                    )
                },
            )
        }
    }
    val engine by preferences.translateEngine.collectAsState()
    SettingsChipRow(MR.strings.pref_translate_engine) {
        ReaderPreferences.TranslateEngine.entries.forEach {
            FilterChip(
                selected = engine == it,
                onClick = { preferences.translateEngine.set(it) },
                label = { Text(stringResource(it.titleRes)) },
            )
        }
    }
    val size by preferences.translateTextSize.collectAsState()
    SettingsChipRow(MR.strings.pref_translate_text_size) {
        ReaderPreferences.TranslateTextSize.entries.forEach {
            FilterChip(
                selected = size == it,
                onClick = { preferences.translateTextSize.set(it) },
                label = { Text(stringResource(it.titleRes)) },
            )
        }
    }
    CheckboxItem(
        label = stringResource(MR.strings.pref_translate_casual),
        pref = preferences.translateCasual,
    )
}
