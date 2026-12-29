package eu.kanade.tachiyomi.ui.social

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.decoder.ImageDecoder

object QrCodes {
    private const val SIZE = 900
    private const val MAX_SIDE = 1600

    /** Black on white, in every theme, because some cameras cannot read it the other way around. */
    suspend fun draw(text: String): Bitmap = withContext(Dispatchers.Default) {
        val hints = mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to 3)
        val code = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, SIZE, SIZE, hints)
        val pixels = IntArray(code.width * code.height) { index ->
            if (code.get(index % code.width, index / code.width)) Color.BLACK else Color.WHITE
        }
        createBitmap(code.width, code.height).apply { setPixels(pixels, 0, code.width, 0, 0, code.width, code.height) }
    }

    /** The text of the QR code in a picture that a friend sent, or null when there is none. */
    suspend fun read(context: Context, picture: Uri): String? = withContext(Dispatchers.IO) {
        val decoder = context.contentResolver.openInputStream(picture)?.use { ImageDecoder.newInstance(it) }
            ?: return@withContext null
        val bitmap = try {
            val longest = maxOf(decoder.width, decoder.height)
            var sample = 1
            while (longest / sample > MAX_SIDE) sample *= 2
            decoder.decode(sampleSize = sample)
        } finally {
            decoder.recycle()
        } ?: return@withContext null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        try {
            MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
        } catch (_: ReaderException) {
            null
        }
    }
}
