package eu.kanade.tachiyomi.network

import android.annotation.SuppressLint
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/** Makes web pages inside the app use the same DNS server as the rest of the app. */
class WebViewDns internal constructor(
    private val dns: SwitchableDns,
    private val preferences: NetworkPreferences,
) {
    private val mutex = Mutex()
    private var proxy: WebDnsProxy? = null
    private var isApplied = false

    private val usesPhoneDns get() = preferences.dohProvider.get() == DnsOption.SYSTEM_ID

    /** Whether pages now follow the DNS of the phone and could use another one. */
    fun canSwitch(): Boolean = usesPhoneDns && isSupported()

    /** Must finish before a page loads. Does nothing when the setting is still the same. */
    suspend fun apply() = mutex.withLock {
        withContext(Dispatchers.Main.immediate) {
            try {
                val wanted = !usesPhoneDns && isSupported()
                if (wanted != isApplied) {
                    withTimeoutOrNull(APPLY_TIMEOUT) {
                        if (wanted) setProxy(startProxy().port) else clearProxy()
                        isApplied = wanted
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e) { "Failed to set the DNS of web pages" }
            }
        }
    }

    private suspend fun startProxy(): WebDnsProxy {
        return proxy ?: withContext(Dispatchers.IO) { WebDnsProxy(dns) }.also { proxy = it }
    }

    /** Asks the well-known servers at once and picks the quickest for the whole app. Null when none answers. */
    suspend fun switchToFastest(): DnsOption? {
        val fastest = coroutineScope {
            CANDIDATES
                .map { option ->
                    async(Dispatchers.IO) { runCatching { option to dns.measure(option.id) }.getOrNull() }
                }
                .awaitAll()
                .filterNotNull()
                .minByOrNull { it.second }
                ?.first
        } ?: return null
        preferences.dohProvider.set(fastest.id)
        apply()
        return fastest
    }

    // A phone with its own proxy needs that one to get online at all
    private fun isSupported(): Boolean {
        return System.getProperty("https.proxyHost").isNullOrEmpty() &&
            WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)
    }

    @SuppressLint("RequiresFeature")
    private suspend fun setProxy(port: Int) = suspendCancellableCoroutine { continuation ->
        val config = ProxyConfig.Builder()
            .addProxyRule("127.0.0.1:$port", ProxyConfig.MATCH_HTTPS)
            .addDirect()
            .build()
        ProxyController.getInstance().setProxyOverride(config, Runnable::run) { continuation.resume(Unit) }
    }

    @SuppressLint("RequiresFeature")
    private suspend fun clearProxy() = suspendCancellableCoroutine { continuation ->
        ProxyController.getInstance().clearProxyOverride(Runnable::run) { continuation.resume(Unit) }
    }

    private companion object {
        val APPLY_TIMEOUT = 3.seconds
        val CANDIDATES = listOf(
            DnsOption.CLOUDFLARE,
            DnsOption.GOOGLE,
            DnsOption.QUAD9,
            DnsOption.ADGUARD_UNFILTERED,
            DnsOption.DNS_SB,
        )
    }
}
