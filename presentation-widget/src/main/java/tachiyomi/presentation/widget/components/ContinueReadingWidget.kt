package tachiyomi.presentation.widget.components

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import tachiyomi.core.common.Constants
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR
import tachiyomi.presentation.widget.ContinueReading

@Composable
internal fun ContinueReadingWidget(
    item: ContinueReading.Item,
    cover: Bitmap?,
    contentColor: ColorProvider,
    modifier: GlanceModifier = GlanceModifier,
) {
    val context = LocalContext.current
    val intent = Intent(context, Class.forName(Constants.MAIN_ACTIVITY)).apply {
        action = Constants.CONTINUE_READING
        putExtra(Constants.MANGA_EXTRA, item.mangaId)
        putExtra(Constants.CHAPTER_EXTRA, item.chapterId)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)

        // https://issuetracker.google.com/issues/238793260
        addCategory(item.chapterId.toString())
    }
    Row(
        modifier = modifier
            .clickable(actionStartActivity(intent))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UpdatesMangaCover(cover = cover)
        Column(modifier = GlanceModifier.defaultWeight().padding(start = 12.dp)) {
            Text(
                text = context.stringResource(MR.strings.label_continue_reading),
                style = TextStyle(color = contentColor, fontSize = 12.sp),
                maxLines = 1,
            )
            Text(
                text = item.title,
                style = TextStyle(color = contentColor, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 2,
            )
            Text(
                text = item.progress,
                style = TextStyle(color = contentColor, fontSize = 12.sp),
                maxLines = 1,
            )
        }
    }
}
