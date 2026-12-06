package ir.segasim.catalog

import android.content.Context
import java.io.FileNotFoundException

/**
 * تقلب‌های یک بازی از فایل `.cht` (همان قالب اپ «سگا استیشن»).
 *
 * هر رکورد:
 *   cheat0_desc = "جان نامحدود"
 *   cheat0_code = "FFFE12:0009"
 *   cheat0_enable = false
 *
 * کدهای ناقص (مثل FFFE10:xxyy) در فهرست دیده می‌شوند ولی قابل فعال‌سازی
 * نیستند تا هسته با کد نامعتبر تماس نگیرد.
 */
data class Cheat(
    val index: Int,
    val description: String,
    val code: String,
    val valid: Boolean,
    val enabledByDefault: Boolean = false,
)

object CheatRepository {
    private val lineRegex = Regex("""^\s*cheat(\d+)_(desc|code|enable)\s*=\s*(.*?)\s*$""")

    fun load(
        context: Context,
        game: Game?,
    ): List<Cheat> {
        val asset = game?.cheatAsset ?: return emptyList()
        val text =
            try {
                context.assets
                    .open(asset)
                    .bufferedReader(Charsets.UTF_8)
                    .use { it.readText() }
            } catch (_: FileNotFoundException) {
                return emptyList()
            } catch (_: Exception) {
                return emptyList()
            }
        return parse(text)
    }

    fun parse(text: String): List<Cheat> {
        data class Row(
            var desc: String = "",
            var code: String = "",
            var enabled: Boolean = false,
        )

        val rows = HashMap<Int, Row>()
        text.lineSequence().forEach { raw ->
            val match = lineRegex.find(raw) ?: return@forEach
            val index = match.groupValues[1].toIntOrNull() ?: return@forEach
            val key = match.groupValues[2]
            val value = unquote(match.groupValues[3])
            val row = rows.getOrPut(index) { Row() }
            when (key) {
                "desc" -> row.desc = value
                "code" -> row.code = value
                "enable" -> row.enabled = value.equals("true", ignoreCase = true)
            }
        }
        return rows
            .toSortedMap()
            .map { (index, row) ->
                Cheat(
                    index = index,
                    description = row.desc.ifBlank { "تقلب ${index + 1}" },
                    code = row.code,
                    valid = isValidCode(row.code),
                    enabledByDefault = row.enabled,
                )
            }.filter { it.code.isNotBlank() }
    }

    /** کدهایی که هسته می‌تواند بخواند: یک یا چند patch با + جدا شده‌اند. */
    fun isValidCode(code: String): Boolean {
        if (code.isBlank()) return false
        return code.split('+').all { part ->
            val c = part.trim()
            PAR_PATTERN.matches(c) || GG_PATTERN.matches(c)
        }
    }

    private fun unquote(raw: String): String {
        val value = raw.trim()
        if (value.length >= 2 && value.first() == '"' && value.last() == '"') {
            return value.substring(1, value.length - 1)
        }
        return value
    }

    private val PAR_PATTERN = Regex("^[0-9A-Fa-f]{6}:[0-9A-Fa-f]{4}$")
    private val GG_PATTERN = Regex("^[0-9A-Za-z]{4}-[0-9A-Za-z]{4,5}$")
}
