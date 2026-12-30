package tachiyomi.domain.category.model

/** A comic in a category, with what is needed to recognize it by its id or by its place in the source. */
data class CategoryManga(
    val mangaId: Long,
    val source: Long,
    val url: String,
)
