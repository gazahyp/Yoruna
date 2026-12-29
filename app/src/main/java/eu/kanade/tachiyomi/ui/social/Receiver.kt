package eu.kanade.tachiyomi.ui.social

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import eu.kanade.tachiyomi.util.system.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import java.io.IOException
import java.io.InputStream

/** The ways in which something from a friend comes in. */
internal class Receiver(val scan: () -> Unit, val pickPicture: () -> Unit, val openFile: () -> Unit)

/** Opens the screen that fits to what came in. */
@Composable
internal fun rememberReceiver(): Receiver {
    val context = LocalContext.current
    val navigator = LocalNavigator.currentOrThrow
    val scope = rememberCoroutineScope()

    fun receive(read: suspend () -> SharedComics?) {
        scope.launch {
            val received = try {
                read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN, e)
                null
            }
            if (received == null) context.toast(MR.strings.social_unknown) else open(context, navigator, received)
        }
    }

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        // Null when the user went back
        val text = result.contents ?: return@rememberLauncherForActivityResult
        receive { SharedComics.parse(text) }
    }
    val pictures = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picture ->
        if (picture != null) receive { QrCodes.read(context, picture)?.let(SharedComics::parse) }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file != null) receive { SharedComics.parse(context.readFile(file)) }
    }
    val prompt = stringResource(MR.strings.social_scan_prompt)

    fun start(action: () -> Unit) {
        try {
            action()
        } catch (_: ActivityNotFoundException) {
            context.toast(MR.strings.social_failed)
        }
    }
    return Receiver(
        scan = {
            start {
                scanner.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt(prompt)
                        .setBeepEnabled(false)
                        .setOrientationLocked(false),
                )
            }
        },
        pickPicture = { start { pictures.launch("image/*") } },
        openFile = { start { files.launch(arrayOf("*/*")) } },
    )
}

private suspend fun open(context: Context, navigator: Navigator, received: SharedComics) {
    if (received.isTaste) {
        navigator.push(TasteResultScreen(received.toText()))
    } else {
        context.appGraph.sharedLibrary.keep(received)
        navigator.push(AddListScreen())
    }
}

private const val MAX_FILE = 2 * 1024 * 1024

private suspend fun Context.readFile(file: Uri): ByteArray = withContext(Dispatchers.IO) {
    contentResolver.openInputStream(file)?.use { it.readAtMost(MAX_FILE) } ?: throw IOException("Cannot open")
}

/** A file that somebody chose by mistake can be a whole film. */
private fun InputStream.readAtMost(size: Int): ByteArray {
    val buffer = ByteArray(size + 1)
    var count = 0
    while (count < buffer.size) {
        val read = read(buffer, count, buffer.size - count)
        if (read < 0) return buffer.copyOf(count)
        count += read
    }
    throw IOException("Too big")
}
