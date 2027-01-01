package eu.kanade.presentation.more.settings.screen

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.data.library.LibraryUpdateWorker
import eu.kanade.tachiyomi.data.updater.AppUpdateCheckWorker
import eu.kanade.tachiyomi.util.system.powerManager
import eu.kanade.tachiyomi.util.system.toast
import eu.kanade.tachiyomi.util.system.updaterEnabled
import eu.kanade.tachiyomi.util.system.workManager
import kotlinx.coroutines.launch
import mihon.app.di.appGraph
import tachiyomi.domain.library.service.LibraryPreferences.Companion.DEVICE_ONLY_ON_WIFI
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

/** What makes the app lighter, and when it tells the user about something new. */
object SettingsLightScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_light

    @Composable
    override fun getPreferences(): List<Preference> = listOf(getLightGroup(), getNotificationGroup())

    @Composable
    private fun getLightGroup(): Preference.PreferenceGroup {
        val graph = LocalContext.current.appGraph
        val uiPreferences = graph.uiPreferences
        val isLight by uiPreferences.lightMode.collectAsState()

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_group_light),
            preferenceItems = listOf(
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.lightMode,
                    title = stringResource(MR.strings.pref_light_mode),
                    subtitle = stringResource(MR.strings.pref_light_mode_summary),
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.themeSceneMotion,
                    title = stringResource(MR.strings.pref_theme_scene_motion),
                    subtitle = stringResource(MR.strings.pref_theme_scene_motion_summary),
                    visible = !isLight,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = uiPreferences.themeBlur,
                    title = stringResource(MR.strings.pref_theme_blur),
                    subtitle = stringResource(MR.strings.pref_theme_blur_summary),
                    visible = !isLight,
                ),
                Preference.PreferenceItem.SwitchPreference(
                    preference = graph.libraryPreferences.autoClearChapterCache,
                    title = stringResource(MR.strings.pref_auto_clear_chapter_cache),
                    subtitle = stringResource(MR.strings.pref_auto_clear_chapter_cache_summary),
                ),
            ),
        )
    }

    @Composable
    private fun getNotificationGroup(): Preference.PreferenceGroup {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val graph = context.appGraph
        val libraryPreferences = graph.libraryPreferences
        val interval by libraryPreferences.autoUpdateInterval.collectAsState()
        val restrictions by libraryPreferences.autoUpdateDeviceRestrictions.collectAsState()

        // The user changes both in the settings of the phone and then comes back
        var isAllowed by remember { mutableStateOf(context.canNotify()) }
        var isUnlimited by remember { mutableStateOf(context.runsInBackground()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            isAllowed = context.canNotify()
            isUnlimited = context.runsInBackground()
        }

        return Preference.PreferenceGroup(
            title = stringResource(MR.strings.pref_group_notifications),
            preferenceItems = listOf(
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_notifications_allowed),
                    subtitle = stringResource(
                        if (isAllowed) {
                            MR.strings.pref_notifications_allowed_on
                        } else {
                            MR.strings.pref_notifications_allowed_off
                        },
                    ),
                    onClick = {
                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        context.openSettings(intent)
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_background_allowed),
                    subtitle = stringResource(
                        if (isUnlimited) {
                            MR.strings.pref_background_allowed_on
                        } else {
                            MR.strings.pref_background_allowed_off
                        },
                    ),
                    onClick = {
                        if (isUnlimited) {
                            context.toast(MR.strings.pref_background_allowed_on)
                        } else {
                            @SuppressLint("BatteryLife")
                            val intent = Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                "package:${context.packageName}".toUri(),
                            )
                            context.openSettings(intent)
                        }
                    },
                ),
                SettingsLibraryScreen.getUpdateIntervalPreference(libraryPreferences),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_update_network),
                    subtitle = stringResource(
                        if (DEVICE_ONLY_ON_WIFI in restrictions) {
                            MR.strings.pref_update_network_wifi
                        } else {
                            MR.strings.pref_update_network_any
                        },
                    ),
                    visible = interval > 0,
                    onClick = {
                        val isWifiOnly = DEVICE_ONLY_ON_WIFI in restrictions
                        libraryPreferences.autoUpdateDeviceRestrictions.set(
                            if (isWifiOnly) restrictions - DEVICE_ONLY_ON_WIFI else restrictions + DEVICE_ONLY_ON_WIFI,
                        )
                        // After the preference has changed
                        ContextCompat.getMainExecutor(context).execute { LibraryUpdateWorker.setupTask(context) }
                    },
                ),
                *SettingsLibraryScreen.getDigestPreferences().toTypedArray(),
                Preference.PreferenceItem.SwitchPreference(
                    preference = graph.basePreferences.notifyAppUpdate,
                    title = stringResource(MR.strings.pref_notify_app_update),
                    subtitle = stringResource(MR.strings.pref_notify_app_update_summary),
                    visible = updaterEnabled,
                    onValueChanged = {
                        AppUpdateCheckWorker.setupTask(context, it)
                        true
                    },
                ),
                Preference.PreferenceItem.TextPreference(
                    title = stringResource(MR.strings.pref_check_chapters_now),
                    subtitle = stringResource(MR.strings.pref_check_chapters_now_summary),
                    onClick = {
                        scope.launch {
                            val isStarted = LibraryUpdateWorker.startNow(context.workManager)
                            context.toast(
                                if (isStarted) MR.strings.updating_library else MR.strings.update_already_running,
                            )
                        }
                    },
                ),
            ),
        )
    }

    private fun Context.canNotify() = NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun Context.runsInBackground() = powerManager.isIgnoringBatteryOptimizations(packageName)

    private fun Context.openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast(MR.strings.battery_optimization_setting_activity_not_found)
        }
    }
}
