package eu.kanade.presentation.more.settings.screen.about

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.domain.ui.UiPreferences
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.more.AppUpdateCard
import eu.kanade.presentation.more.LogoHeader
import eu.kanade.presentation.more.MenuGroup
import eu.kanade.presentation.more.ReleaseNotes
import eu.kanade.presentation.more.WhatsNewCard
import eu.kanade.presentation.more.settings.widget.SwitchPreferenceWidget
import eu.kanade.presentation.more.settings.widget.TextPreferenceWidget
import eu.kanade.presentation.util.LocalBackPress
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.rememberIs24HourSystem
import eu.kanade.tachiyomi.BuildConfig
import eu.kanade.tachiyomi.ui.more.NewUpdateScreen
import eu.kanade.tachiyomi.util.lang.toDateTimestampString
import eu.kanade.tachiyomi.util.system.copyToClipboard
import eu.kanade.tachiyomi.util.system.isFossBuildType
import eu.kanade.tachiyomi.util.system.isNightlyBuildType
import eu.kanade.tachiyomi.util.system.updaterEnabled
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.ScrollbarLazyColumn
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.io.IOException
import java.util.Locale
import kotlin.time.Instant

object AboutScreen : Screen() {

    @Composable
    override fun Content() {
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val handleBack = LocalBackPress.current
        val navigator = LocalNavigator.currentOrThrow
        val crashLogUtil = remember { context.appGraph.crashLogUtil }
        val checker = remember { context.appGraph.updateChecker }
        val downloader = remember { context.appGraph.updateDownloader }
        val notes by produceState(emptyList<ReleaseNotes>()) { value = readNotes(context) }
        val is24HourSystem = rememberIs24HourSystem()

        Scaffold(
            topBar = { scrollBehavior ->
                AppBar(
                    title = stringResource(MR.strings.pref_category_about),
                    navigateUp = if (handleBack != null) handleBack::invoke else null,
                    scrollBehavior = scrollBehavior,
                )
            },
        ) { contentPadding ->
            ScrollbarLazyColumn(
                contentPadding = contentPadding,
            ) {
                item { LogoHeader() }

                if (updaterEnabled) {
                    item {
                        val status by checker.status.collectAsState()
                        val release by checker.available.collectAsState()
                        val download by downloader.state.collectAsState()
                        AppUpdateCard(
                            status = status,
                            release = release,
                            download = download,
                            onCheck = {
                                scope.launch {
                                    try {
                                        checker.checkForUpdate(forceCheck = true)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        // The card says that it failed
                                        logcat(LogPriority.ERROR, e)
                                    }
                                }
                            },
                            onDownload = { downloader.start(it.version, it.downloadLink) },
                            onCancelDownload = downloader::cancel,
                            onInstall = { downloader.install(it.version, it.downloadLink) },
                            onOpen = { navigator.push(NewUpdateScreen(it)) },
                        )
                    }
                }

                item { WhatsNewCard(notes = notes, installedVersion = BuildConfig.VERSION_NAME.substringBefore('-')) }

                item {
                    MenuGroup {
                        if (updaterEnabled) {
                            val autoDownload = remember { context.appGraph.basePreferences.autoDownloadAppUpdate }
                            val isAutoDownload by autoDownload.collectAsState()
                            SwitchPreferenceWidget(
                                title = stringResource(MR.strings.pref_auto_download_app_update),
                                subtitle = stringResource(MR.strings.pref_auto_download_app_update_summary),
                                checked = isAutoDownload,
                                onCheckedChanged = autoDownload::set,
                            )
                        }

                        TextPreferenceWidget(
                            title = stringResource(MR.strings.version),
                            // Keyed on the system 12/24h setting, which can change while the app is backgrounded.
                            // Date/time prefs only change in Appearance, which recreates this screen on return.
                            subtitle = remember(is24HourSystem) { getVersionName(withBuildDate = true) },
                            onPreferenceClick = {
                                val deviceInfo = crashLogUtil.getDebugInfo()
                                context.copyToClipboard("Debug information", deviceInfo)
                            },
                        )

                        TextPreferenceWidget(
                            title = stringResource(MR.strings.licenses),
                            onPreferenceClick = { navigator.push(OpenSourceLicensesScreen()) },
                        )
                    }
                }
            }
        }
    }

    /** The changelog that is packed in the app. It has the installed version and all older ones. */
    private suspend fun readNotes(context: Context): List<ReleaseNotes> = withContext(Dispatchers.IO) {
        try {
            ReleaseNotes.parse(context.assets.open("changelog.md").bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            logcat(LogPriority.ERROR, e)
            emptyList()
        }
    }

    fun getVersionName(withBuildDate: Boolean): String {
        return when {
            BuildConfig.DEBUG -> {
                "Debug ${BuildConfig.COMMIT_SHA}".let {
                    if (withBuildDate) {
                        "$it (${getFormattedBuildTime()})"
                    } else {
                        it
                    }
                }
            }
            isNightlyBuildType -> {
                "Nightly r${BuildConfig.COMMIT_COUNT}".let {
                    if (withBuildDate) {
                        "$it (${BuildConfig.COMMIT_SHA}, ${getFormattedBuildTime()})"
                    } else {
                        "$it (${BuildConfig.COMMIT_SHA})"
                    }
                }
            }
            else -> {
                "${if (isFossBuildType) "FOSS " else ""}v${BuildConfig.VERSION_NAME}".let {
                    if (withBuildDate) {
                        "$it (${getFormattedBuildTime()})"
                    } else {
                        it
                    }
                }
            }
        }
    }

    internal fun getFormattedBuildTime(): String {
        return try {
            val context = Injekt.get<Context>()
            val uiPreferences = context.appGraph.uiPreferences
            Instant.parse(BuildConfig.BUILD_TIME)
                .toLocalDateTime(TimeZone.currentSystemDefault())
                .toDateTimestampString(
                    UiPreferences.dateTimeFormat(
                        uiPreferences.dateFormat.get(),
                        uiPreferences.timeFormat.get(),
                        Locale.getDefault(),
                        DateFormat.is24HourFormat(context),
                    ),
                )
        } catch (_: Exception) {
            BuildConfig.BUILD_TIME
        }
    }
}
