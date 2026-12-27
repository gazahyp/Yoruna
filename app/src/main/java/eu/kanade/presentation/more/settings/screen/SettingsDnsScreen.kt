package eu.kanade.presentation.more.settings.screen

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.more.settings.Preference
import eu.kanade.tachiyomi.network.DnsOption
import eu.kanade.tachiyomi.util.system.toast
import kotlin.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mihon.app.di.appGraph
import mihon.icons.materialsymbols.MaterialSymbols
import mihon.icons.materialsymbols.roundedfilled.CheckCircle
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.util.collectAsState

object SettingsDnsScreen : SearchableSettings {

    @ReadOnlyComposable
    @Composable
    override fun getTitleRes() = MR.strings.pref_category_dns

    @Composable
    override fun getPreferences(): List<Preference> {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val networkPreferences = remember { context.appGraph.networkPreferences }
        val networkHelper = remember { context.appGraph.networkHelper }

        val selectedId by networkPreferences.dohProvider.collectAsState()
        val customUrl by networkPreferences.customDnsUrl.collectAsState()
        val results = remember { mutableStateMapOf<Int, Result<Duration>>() }
        var testing by remember { mutableStateOf(false) }
        val fastestId = if (testing) {
            null
        } else {
            results.mapNotNull { (id, result) -> result.getOrNull()?.let { id to it } }.minByOrNull { it.second }?.first
        }

        @Composable
        fun option(id: Int, title: String, description: String): Preference.PreferenceItem<out Any, out Any> {
            val result = results[id]
            val measured = result?.fold(
                onSuccess = {
                    val time = stringResource(MR.strings.dns_answer_time, it.inWholeMilliseconds)
                    if (id == fastestId) "$time, ${stringResource(MR.strings.dns_fastest)}" else time
                },
                onFailure = { stringResource(MR.strings.dns_unreachable) },
            )
            return Preference.PreferenceItem.TextPreference(
                title = title,
                subtitle = listOfNotNull(description, measured).joinToString("\n"),
                widget = {
                    if (id == selectedId) {
                        Icon(
                            imageVector = MaterialSymbols.RoundedFilled.CheckCircle,
                            contentDescription = stringResource(MR.strings.selected),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    } else if (testing && result == null && id != DnsOption.SYSTEM_ID) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                },
                onClick = { networkPreferences.dohProvider.set(id) },
            )
        }

        @Composable
        fun group(group: DnsOption.Group, title: String): Preference.PreferenceGroup {
            return Preference.PreferenceGroup(
                title = title,
                preferenceItems = DnsOption.entries
                    .filter { it.group == group }
                    .map { option(it.id, it.label, it.description()) },
            )
        }

        val hasCustom = DnsOption.parseCustomUrl(customUrl) != null
        return listOf(
            Preference.PreferenceItem.InfoPreference(stringResource(MR.strings.dns_info)),
            Preference.PreferenceItem.TextPreference(
                title = stringResource(MR.strings.dns_test),
                subtitle = stringResource(if (testing) MR.strings.dns_testing else MR.strings.dns_test_summary),
                onClick = {
                    if (!testing) {
                        testing = true
                        results.clear()
                        scope.launch {
                            try {
                                coroutineScope {
                                    val ids = DnsOption.entries.map { it.id } +
                                        listOfNotNull(DnsOption.CUSTOM_ID.takeIf { hasCustom })
                                    ids.forEach { id ->
                                        launch {
                                            results[id] = withContext(Dispatchers.IO) {
                                                try {
                                                    Result.success(networkHelper.measureDns(id))
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    Result.failure(e)
                                                }
                                            }
                                        }
                                    }
                                }
                            } finally {
                                testing = false
                            }
                        }
                    }
                },
            ),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.dns_group_default),
                preferenceItems = listOf(
                    option(
                        DnsOption.SYSTEM_ID,
                        stringResource(MR.strings.dns_system),
                        stringResource(MR.strings.dns_system_summary),
                    ),
                ),
            ),
            group(DnsOption.Group.GENERAL, stringResource(MR.strings.dns_group_general)),
            group(DnsOption.Group.AD_BLOCKING, stringResource(MR.strings.dns_group_ads)),
            group(DnsOption.Group.MALWARE_BLOCKING, stringResource(MR.strings.dns_group_malware)),
            group(DnsOption.Group.ASIA, stringResource(MR.strings.dns_group_asia)),
            Preference.PreferenceGroup(
                title = stringResource(MR.strings.dns_group_custom),
                preferenceItems = listOfNotNull(
                    if (hasCustom) {
                        option(DnsOption.CUSTOM_ID, stringResource(MR.strings.dns_custom), customUrl)
                    } else {
                        null
                    },
                    Preference.PreferenceItem.EditTextPreference(
                        preference = networkPreferences.customDnsUrl,
                        title = stringResource(MR.strings.dns_custom_address),
                        subtitle = stringResource(MR.strings.dns_custom_address_summary),
                        onValueChanged = { text ->
                            val valid = DnsOption.parseCustomUrl(text) != null
                            if (valid) {
                                networkPreferences.dohProvider.set(DnsOption.CUSTOM_ID)
                            } else {
                                context.toast(MR.strings.dns_custom_invalid)
                            }
                            valid
                        },
                    ),
                ),
            ),
        )
    }

    @Composable
    private fun DnsOption.description(): String = stringResource(
        when (this) {
            DnsOption.CLOUDFLARE -> MR.strings.dns_desc_cloudflare
            DnsOption.GOOGLE -> MR.strings.dns_desc_google
            DnsOption.QUAD9 -> MR.strings.dns_desc_quad9
            DnsOption.ADGUARD_UNFILTERED -> MR.strings.dns_desc_adguard
            DnsOption.OPENDNS -> MR.strings.dns_desc_opendns
            DnsOption.DNS_SB -> MR.strings.dns_desc_dnssb
            DnsOption.CONTROL_D -> MR.strings.dns_desc_controld
            DnsOption.MULLVAD -> MR.strings.dns_desc_mullvad
            DnsOption.NJALLA -> MR.strings.dns_desc_njalla
            DnsOption.ADGUARD_ADS -> MR.strings.dns_desc_ads
            DnsOption.CONTROL_D_ADS -> MR.strings.dns_desc_ads
            DnsOption.MULLVAD_ADS -> MR.strings.dns_desc_ads
            DnsOption.CLOUDFLARE_SECURITY -> MR.strings.dns_desc_malware
            DnsOption.ALIDNS -> MR.strings.dns_desc_china
            DnsOption.DNSPOD -> MR.strings.dns_desc_china
            DnsOption.QUAD101 -> MR.strings.dns_desc_taiwan
            DnsOption.SHECAN -> MR.strings.dns_desc_iran
        },
    )
}
