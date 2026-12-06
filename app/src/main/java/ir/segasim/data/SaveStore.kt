package ir.segasim.data

import android.content.Context
import java.io.File
import java.util.Locale

/**
 * ذخیره‌ی سریع Save State در حافظه‌ی خصوصی برنامه.
 *
 * هر فایل یک هدر کوچک SGS1 دارد تا فایل خراب/مال نسخه‌ی دیگر اشتباهی
 * به هسته داده نشود. کلید فایل از نام بازی + اندازه‌ی ROM ساخته می‌شود.
 */
class SaveStore(
    context: Context,
) {
    private val dir = File(context.filesDir, "savestates").apply { if (!exists()) mkdirs() }
    private val sramDir = File(context.filesDir, "sram").apply { if (!exists()) mkdirs() }

    fun keyFor(
        title: String,
        romSize: Int,
    ): String {
        val base =
            title
                .lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}._-]+"), "_")
                .trim('_', '.')
                .take(48)
                .ifBlank { "game" }
        return "${base}_$romSize"
    }

    fun save(
        key: String,
        state: ByteArray,
    ): Boolean {
        return try {
            val target = File(dir, "$key.state")
            val tmp = File(dir, "$key.tmp")
            tmp.outputStream().use { out ->
                out.write(MAGIC)
                out.write(state)
            }
            if (target.exists() && !target.delete()) {
                false
            } else {
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun load(key: String): ByteArray? {
        return try {
            val file = File(dir, "$key.state")
            if (!file.exists()) {
                null
            } else {
                val bytes = file.readBytes()
                if (bytes.size > MAGIC.size &&
                    bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)
                ) {
                    bytes.copyOfRange(MAGIC.size, bytes.size)
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun has(key: String): Boolean = File(dir, "$key.state").exists()

    /** SRAM باتری‌خور بازی؛ مسیر جدا تا Save State و ذخیره‌ی داخل بازی قاطی نشوند. */
    fun saveSram(
        key: String,
        data: ByteArray,
    ): Boolean {
        return try {
            val target = File(sramDir, "$key.srm")
            val tmp = File(sramDir, "$key.tmp")
            tmp.writeBytes(data)
            if (target.exists() && !target.delete()) {
                false
            } else {
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun loadSram(key: String): ByteArray? =
        try {
            val file = File(sramDir, "$key.srm")
            if (!file.exists() || file.length() <= 0L) null else file.readBytes()
        } catch (_: Exception) {
            null
        }

    fun delete(key: String) {
        runCatching {
            File(dir, "$key.state").delete()
            File(dir, "$key.tmp").delete()
            File(sramDir, "$key.srm").delete()
            File(sramDir, "$key.tmp").delete()
        }
    }

    private companion object {
        val MAGIC = "SGS1".toByteArray()
    }
}
