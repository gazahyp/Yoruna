package eu.kanade.tachiyomi.network.adblock

/** Ad filter written in Rust (see `rust/src/ads.rs`). A filter that was opened once is never closed. */
internal object NativeAds {

    val isAvailable = runCatching { System.loadLibrary("kacacore") }.isSuccess

    /** Turns filter lists into one file for [open]. */
    @JvmStatic
    external fun compile(lists: Array<String>, target: String): Boolean

    /** Returns 0 for a file that has to be compiled again. */
    @JvmStatic
    external fun open(file: String): Long

    @JvmStatic
    external fun blocks(filter: Long, url: String, page: String, kinds: String): Boolean

    /** One selector per line. [names] are the classes and ids of the page, as `.name` and `#name`. */
    @JvmStatic
    external fun selectors(filter: Long, page: String, names: String?): String?

    @JvmStatic
    external fun isSameSite(a: String, b: String): Boolean
}
