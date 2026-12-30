package eu.kanade.tachiyomi.ui.deeplink

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.core.content.IntentCompat
import eu.kanade.tachiyomi.ui.main.MainActivity

/** Takes the comic files that other apps open or share, such as chats and file managers. */
class OpenComicActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val uri = when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> intent.data
        }
        if (uri != null && uri.isFromAnotherApp()) {
            val open = Intent(this, MainActivity::class.java)
                .setAction(MainActivity.INTENT_OPEN_COMIC)
                .setData(uri)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                // This screen is gone before the file is read, so the next one needs the permission too
                startActivity(Intent(open).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (_: SecurityException) {
                // The other app didn't give one. Reading the file then tells what is wrong
                startActivity(open)
            }
        }
        finish()
    }

    /** Else another app could make this one copy its own private files to where all apps can read them. */
    private fun Uri.isFromAnotherApp(): Boolean {
        return scheme == ContentResolver.SCHEME_CONTENT && !authority.orEmpty().startsWith(packageName)
    }
}
