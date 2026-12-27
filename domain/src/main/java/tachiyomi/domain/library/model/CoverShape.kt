package tachiyomi.domain.library.model

/** Shape of the covers in the library and in the catalogs, as width divided by height. */
enum class CoverShape(val ratio: Float) {
    TALL(9f / 16f),
    BOOK(2f / 3f),
    WIDE(4f / 5f),
    SQUARE(1f),
}
