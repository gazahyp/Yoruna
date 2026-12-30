package tachiyomi.presentation.widget.util

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.core.graphics.drawable.toBitmap
import coil3.annotation.ExperimentalCoilApi
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Precision
import coil3.size.Scale
import coil3.transform.RoundedCornersTransformation
import eu.kanade.tachiyomi.util.system.dpToPx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.presentation.widget.R
import tachiyomi.presentation.widget.components.CoverHeight
import tachiyomi.presentation.widget.components.CoverWidth

/** The picture for [cover], in the size that widgets show it. */
@OptIn(ExperimentalCoilApi::class)
internal suspend fun Context.loadWidgetCover(cover: MangaCover): Bitmap? = withContext(Dispatchers.Default) {
    val request = ImageRequest.Builder(this@loadWidgetCover)
        .data(cover)
        .memoryCachePolicy(CachePolicy.DISABLED)
        .precision(Precision.EXACT)
        .size(CoverWidth.value.toInt().dpToPx, CoverHeight.value.toInt().dpToPx)
        .scale(Scale.FILL)
        .let {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                it.transformations(RoundedCornersTransformation(resources.getDimension(R.dimen.appwidget_inner_radius)))
            } else {
                it // Handled by system
            }
        }
        .build()
    imageLoader.execute(request).image?.asDrawable(resources)?.toBitmap()
}
