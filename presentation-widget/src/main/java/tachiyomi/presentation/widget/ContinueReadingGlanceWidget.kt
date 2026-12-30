package tachiyomi.presentation.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.zacsweers.metro.HasMemberInjections
import dev.zacsweers.metro.Inject
import eu.kanade.tachiyomi.core.security.SecurityPreferences
import kotlinx.coroutines.flow.map
import mihon.core.metro.metroGraph
import mihon.presentation.widget.di.PresentationWidgetGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.widget.components.ContinueReadingWidget
import tachiyomi.presentation.widget.components.LockedWidget
import tachiyomi.presentation.widget.util.appWidgetBackgroundRadius
import tachiyomi.presentation.widget.util.loadWidgetCover

/** One tap goes back to the page where the user stopped reading. */
@HasMemberInjections
class ContinueReadingGlanceWidget : GlanceAppWidget() {

    @Inject private lateinit var continueReading: ContinueReading

    @Inject private lateinit var preferences: SecurityPreferences

    @SuppressLint("RestrictedApi")
    private val foreground = ColorProvider(R.color.appwidget_on_secondary_container)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        context.metroGraph<PresentationWidgetGraph>().inject(this)
        val locked = preferences.useAuthenticator.get()
        val modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.appwidget_background))
            .appWidgetBackground()
            .appWidgetBackgroundRadius()

        provideContent {
            // If app lock enabled, don't do anything
            if (locked) {
                LockedWidget(foreground = foreground, modifier = modifier)
                return@provideContent
            }

            val flow = remember {
                continueReading.subscribe().map { Content(it, it?.let { item -> context.loadWidgetCover(item.cover) }) }
            }
            val content by flow.collectAsState(initial = null)
            val item = content?.item
            if (item != null) {
                ContinueReadingWidget(
                    item = item,
                    cover = content?.cover,
                    contentColor = foreground,
                    modifier = modifier,
                )
            } else {
                Box(modifier = modifier, contentAlignment = Alignment.Center) {
                    if (content == null) {
                        CircularProgressIndicator(color = foreground)
                    } else {
                        Text(
                            text = context.stringResource(MR.strings.information_no_recent_manga),
                            style = TextStyle(color = foreground),
                        )
                    }
                }
            }
        }
    }

    private class Content(val item: ContinueReading.Item?, val cover: Bitmap?)
}
