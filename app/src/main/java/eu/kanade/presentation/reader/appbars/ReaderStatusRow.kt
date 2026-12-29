package eu.kanade.presentation.reader.appbars

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.glass.glassEdge
import tachiyomi.presentation.core.i18n.stringResource
import java.util.Date

/**
 * Clock on the left and battery on the right, in the place of the system status bar. The middle stays free for a
 * camera hole.
 */
@Composable
internal fun ReaderStatusRow(backgroundColor: Color, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val statusBar = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val cutout = with(density) { WindowInsets.displayCutout.getTop(this).toDp() }
    val isCornerCutout = hasCutoutInCorner()
    val status by rememberDeviceStatus()

    Row(
        modifier = modifier
            .fillMaxWidth()
            // Never below the icons of the system, and never behind a camera in a corner
            .padding(top = if (statusBar > 0.dp || isCornerCutout) maxOf(statusBar, cutout) else 0.dp)
            .heightIn(min = if (statusBar > 0.dp || isCornerCutout) 0.dp else cutout)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusPill(backgroundColor) {
            Text(
                text = status.time,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
        status.battery?.let { BatteryPill(it, status.isCharging, backgroundColor) }
    }
}

@Composable
private fun BatteryPill(percent: Int, isCharging: Boolean, backgroundColor: Color) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val color by animateColorAsState(
        targetValue = when {
            isCharging -> if (isDark) Color(0xFF6FE08C) else Color(0xFF1B8A3C)
            percent <= LOW_BATTERY -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
        label = "batteryColor",
    )
    val description = stringResource(
        if (isCharging) MR.strings.reader_battery_charging else MR.strings.reader_battery,
        percent,
    )
    StatusPill(
        backgroundColor = backgroundColor,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            text = "$percent%",
            color = color,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        val level = percent / 100f
        // The level rises again and again while power comes in
        val shown = if (isCharging && percent < 100) chargingLevel(level) else remember(level) { fixedLevel(level) }
        Spacer(
            modifier = Modifier
                .size(width = 25.dp, height = 12.dp)
                .drawBehind { drawBattery(shown.value, isCharging, color, backgroundColor.copy(alpha = 1f)) },
        )
    }
}

private fun fixedLevel(level: Float): State<Float> = mutableFloatStateOf(level)

@Composable
private fun chargingLevel(level: Float): State<Float> =
    rememberInfiniteTransition(label = "charging").animateFloat(
        initialValue = level,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "chargingLevel",
    )

@Composable
private fun StatusPill(backgroundColor: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(
        modifier = modifier
            .height(28.dp)
            .clip(CircleShape)
            .background(backgroundColor)
            .glassEdge(CircleShape)
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
    }
}

private fun DrawScope.drawBattery(level: Float, isCharging: Boolean, color: Color, background: Color) {
    val line = 1.4.dp.toPx()
    val tip = 2.dp.toPx()
    val body = Size(size.width - tip - line, size.height)
    val corner = CornerRadius(3.5.dp.toPx())
    drawRoundRect(
        color = color,
        topLeft = Offset(line / 2, line / 2),
        size = Size(body.width - line, body.height - line),
        cornerRadius = corner,
        alpha = 0.6f,
        style = Stroke(line),
    )
    drawRoundRect(
        color = color,
        topLeft = Offset(body.width + line / 2, size.height * 0.32f),
        size = Size(tip, size.height * 0.36f),
        cornerRadius = CornerRadius(tip / 2),
        alpha = 0.6f,
    )
    val gap = line * 1.9f
    drawRoundRect(
        color = color,
        topLeft = Offset(gap, gap),
        size = Size((body.width - gap * 2) * level.coerceIn(0.06f, 1f), body.height - gap * 2),
        cornerRadius = CornerRadius(1.6.dp.toPx()),
    )
    if (!isCharging) return
    // A bolt with an edge in the color of the pill, so it can be read on a full and on an empty battery
    val w = size.height * 0.62f
    val h = size.height * 1.1f
    val x = body.width / 2 - w / 2
    val y = (size.height - h) / 2
    val bolt = Path().apply {
        moveTo(x + w * 0.62f, y)
        lineTo(x, y + h * 0.58f)
        lineTo(x + w * 0.44f, y + h * 0.58f)
        lineTo(x + w * 0.36f, y + h)
        lineTo(x + w, y + h * 0.40f)
        lineTo(x + w * 0.54f, y + h * 0.40f)
        close()
    }
    drawPath(bolt, background, style = Stroke(line * 2))
    drawPath(bolt, color)
}

private data class DeviceStatus(val time: String, val battery: Int?, val isCharging: Boolean)

/** Listens only while the menu is open, so reading costs no battery for this. */
@Composable
private fun rememberDeviceStatus(): State<DeviceStatus> {
    val context = LocalContext.current
    val state = remember {
        val battery = ContextCompat.registerReceiver(
            context,
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        mutableStateOf(DeviceStatus(context.currentTime(), battery?.percent(), battery?.isCharging() == true))
    }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                state.value = if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    state.value.copy(battery = intent.percent(), isCharging = intent.isCharging())
                } else {
                    state.value.copy(time = context.currentTime())
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return state
}

private fun Context.currentTime(): String = DateFormat.getTimeFormat(this).format(Date())

private fun Intent.percent(): Int? {
    val level = getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    return if (level < 0 || scale <= 0) null else level * 100 / scale
}

private fun Intent.isCharging(): Boolean {
    val status = getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    return status == BatteryManager.BATTERY_STATUS_CHARGING ||
        (status == BatteryManager.BATTERY_STATUS_FULL && getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
}

@Composable
private fun hasCutoutInCorner(): Boolean {
    val view = LocalView.current
    // Read again when the cutout moves, such as after a rotation
    val top = WindowInsets.displayCutout.getTop(LocalDensity.current)
    return remember(view, top, view.width) {
        val insets = ViewCompat.getRootWindowInsets(view)?.getInsets(WindowInsetsCompat.Type.displayCutout())
        val holes = ViewCompat.getRootWindowInsets(view)?.displayCutout?.boundingRects.orEmpty()
        insets != null && insets.top > 0 && holes.any {
            it.top < insets.top && (it.left < view.width * 0.3f || it.right > view.width * 0.7f)
        }
    }
}

private const val LOW_BATTERY = 15
