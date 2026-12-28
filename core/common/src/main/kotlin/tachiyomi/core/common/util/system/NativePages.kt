package tachiyomi.core.common.util.system

/**
 * Page cutting and turning written in Rust (see `rust/src/pages.rs`).
 *
 * The result is a lossless PNG, so a page does not lose quality. Every function returns null when Rust cannot
 * read the image, for example AVIF or JPEG XL. The caller then uses Android's own decoder.
 */
internal object NativePages {

    private val isAvailable = runCatching { System.loadLibrary("kacacore") }.isSuccess

    fun splitOrNull(page: ByteArray, right: Boolean): ByteArray? = if (isAvailable) split(page, right) else null

    fun stackOrNull(page: ByteArray, rightFirst: Boolean): ByteArray? =
        if (isAvailable) stack(page, rightFirst) else null

    fun rotateOrNull(page: ByteArray, degrees: Float): ByteArray? =
        if (isAvailable && degrees % 90f == 0f) rotate(page, degrees.toInt()) else null

    @JvmStatic
    private external fun split(page: ByteArray, right: Boolean): ByteArray?

    @JvmStatic
    private external fun stack(page: ByteArray, rightFirst: Boolean): ByteArray?

    @JvmStatic
    private external fun rotate(page: ByteArray, degrees: Int): ByteArray?
}
