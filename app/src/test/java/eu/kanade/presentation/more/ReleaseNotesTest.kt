package eu.kanade.presentation.more

import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.io.File

class ReleaseNotesTest {

    @Test
    fun `Every version keeps its own list`() {
        val changelog = """
            # Catatan perubahan

            Riwayat lama ada di [catatan Mihon](https://example.org).

            - Bukan bagian dari sebuah versi

            ## 1.3.0

            - Satu
            - Dua

            ## 1.2.0

            - Tiga
        """.trimIndent()

        ReleaseNotes.parse(changelog) shouldBe listOf(
            notes("1.3.0", "Satu", "Dua"),
            notes("1.2.0", "Tiga"),
        )
    }

    @Test
    fun `Windows line ends make no difference`() {
        ReleaseNotes.parse("# Judul\r\n\r\n## 1.0.0\r\n\r\n- Satu\r\n- Dua\r\n") shouldBe
            listOf(notes("1.0.0", "Satu", "Dua"))
    }

    @Test
    fun `A version without a list is left out`() {
        ReleaseNotes.parse("## 1.1.0\n\n## 1.0.0\n- Satu") shouldBe listOf(notes("1.0.0", "Satu"))
    }

    @Test
    fun `Only the list of the notes on GitHub is shown`() {
        val info = """
            **Baru di 1.3.0**

            - Komik serupa lebih akurat
            - **Unduhan** lebih kecil, lihat [halaman ini](https://example.org)
            - Baris yang
              dilanjutkan

            **Pilih berkas:** `Yoruna-arm64-v8a.apk` untuk hampir semua HP.
        """.trimIndent()

        ReleaseNotes.sections(info).single() shouldBe ReleaseNotes.Section(
            null,
            listOf(
                "Komik serupa lebih akurat",
                "Unduhan lebih kecil, lihat halaman ini",
                "Baris yang dilanjutkan",
            ),
        )
        ReleaseNotes.sections("Tanpa daftar").shouldBeEmpty()
    }

    @Test
    fun `The headings are kept and a download link is not shown`() {
        val info = """
            # 🌙 YORUNA 1.6.0

            ## ✨ NEW

            - Kartu komik

            ## 📌 CATATAN

            - Perlu internet

            📥 Unduh: https://example.org

            by Gaza
        """.trimIndent()

        ReleaseNotes.sections(info) shouldBe listOf(
            ReleaseNotes.Section("✨ NEW", listOf("Kartu komik")),
            ReleaseNotes.Section("📌 CATATAN", listOf("Perlu internet")),
        )
        ReleaseNotes.parse("## 1.6.0\n\n### ✨ NEW\n\n- Satu\n\n### 🔧 FIXED\n\n- Dua").single().sections
            .map { it.title } shouldBe listOf("✨ NEW", "🔧 FIXED")
    }

    @Test
    fun `The changelog of the project can be read`() {
        val changelog = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "CHANGELOG.md") }
            .first { it.exists() }
            .readText()

        val notes = ReleaseNotes.parse(changelog)
        notes.shouldNotBeEmpty()
        notes.last().version shouldBe "1.0.0"
    }

    private fun notes(version: String, vararg points: String) =
        ReleaseNotes(version, listOf(ReleaseNotes.Section(null, points.toList())))
}
