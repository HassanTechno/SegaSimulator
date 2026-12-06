package ir.segasim.data

import android.content.Context
import android.net.Uri
import ir.segasim.catalog.Game
import java.io.FileNotFoundException

/**
 * پیدا کردن فایل ROM برای یک رکورد کاتالوگ.
 *
 * ترتیب جست‌وجو:
 *  1) ROMی که کاربر از «بازی‌های من» اضافه کرده و به این رکورد وصل شده
 *  2) ROMی که با نام استاندارد همان بازی داخل حافظه‌ی برنامه است
 *  3) فایل محلی داخل assets/games/catalog (Apache/مجوزدار یا ROM شخصی)
 *  4) مسیر قدیمی assets/games/premium برای سه نسخه‌ی Streets of Rage
 *
 * هیچ ROM تجاری داخل APK باندل نمی‌شود؛ این کلاس فقط مسیرهای مجاز را
 * بررسی می‌کند و در صورت نبود فایل null برمی‌گرداند.
 */
class RomLibrary(
    private val context: Context,
) {
    private val store = MyGamesStore(context)

    fun findEntry(game: Game): MyGamesStore.Entry? = store.findForGame(game.id, game.romName)

    /** بررسی سریع وجود ROM بدون خواندن کل فایل (برای فعال‌کردن دکمه‌ی شروع). */
    fun hasRom(game: Game): Boolean {
        if (findEntry(game) != null) return true
        game.assetPath?.let { path ->
            for (candidate in candidates(path, game.romName)) {
                if (assetExists(candidate)) return true
            }
        }
        return false
    }

    fun find(game: Game): ByteArray? {
        findEntry(game)?.let { entry ->
            store.readBytes(entry)?.let { return it }
        }
        game.assetPath?.let { path ->
            for (candidate in candidates(path, game.romName)) {
                readAsset(candidate)?.let { return it }
            }
        }
        return null
    }

    fun readEntry(entry: MyGamesStore.Entry): ByteArray? = store.readBytes(entry)

    fun import(
        uri: Uri,
        displayName: String,
        game: Game?,
    ): MyGamesStore.Entry? = store.import(uri, displayName, game?.id)

    fun ensureCatalogLink(
        entry: MyGamesStore.Entry,
        game: Game,
    ) {
        if (entry.catalogId == null) store.setCatalogId(entry, game.id)
    }

    private fun candidates(
        declared: String,
        romName: String,
    ): List<String> {
        val out = LinkedHashSet<String>()
        out += declared
        val stem = declared.substringBeforeLast('.', declared)
        for (ext in arrayOf("md", "bin", "gen", "smd")) out += "$stem.$ext"

        // اگر توسعه‌دهنده فایل را با نام دیگری در پوشه‌ی assets گذاشته باشد.
        for (dir in arrayOf("games/catalog", "games/free", "games/premium")) {
            for (ext in arrayOf("md", "bin", "gen", "smd")) {
                out += "$dir/$romName.$ext"
            }
        }
        // سازگاری با مسیرهای قدیمی نسخه‌ی پیشین پروژه.
        when (romName) {
            "streets_of_rage1" -> out += "games/premium/streets_of_rage_1.md"
            "streets_of_rage2" -> out += "games/premium/streets_of_rage_2.md"
            "streets_of_rage3" -> out += "games/premium/streets_of_rage_3.md"
        }
        return out.toList()
    }

    private fun readAsset(path: String): ByteArray? =
        try {
            context.assets.open(path).use { it.readBytes() }
        } catch (_: FileNotFoundException) {
            null
        } catch (_: Exception) {
            null
        }

    private fun assetExists(path: String): Boolean =
        try {
            context.assets.open(path).use { true }
        } catch (_: Exception) {
            false
        }
}
