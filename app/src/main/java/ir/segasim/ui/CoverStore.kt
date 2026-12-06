package ir.segasim.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * کاورهای کاتالوگ با کش حافظه‌ای. هر کاور ۳۶۰×۴۳۲ است؛ کش ۱۶ مگابایتی
 * برای حدود ۱۰۰ کاور کافی است و هنگام اسکرول شبکه‌ی جدیدی نمی‌سازد.
 */
object CoverStore {
    private val cache =
        object : LruCache<String, Bitmap>(16 * 1024) {
            override fun sizeOf(
                key: String,
                value: Bitmap,
            ): Int = (value.byteCount / 1024).coerceAtLeast(1)
        }

    fun load(
        context: Context,
        path: String,
    ): Bitmap? {
        cache.get(path)?.let { return it }
        return try {
            val options =
                BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
            val bitmap =
                context.assets.open(path).use { input ->
                    BitmapFactory.decodeStream(input, null, options)
                } ?: return null
            cache.put(path, bitmap)
            bitmap
        } catch (_: Exception) {
            null
        }
    }
}

@Composable
fun rememberCover(path: String?): ImageBitmap? {
    val context = LocalContext.current
    val state =
        produceState<ImageBitmap?>(initialValue = null, path) {
            value =
                if (path == null) {
                    null
                } else {
                    withContext(Dispatchers.IO) {
                        CoverStore.load(context, path)?.asImageBitmap()
                    }
                }
        }
    return state.value
}
