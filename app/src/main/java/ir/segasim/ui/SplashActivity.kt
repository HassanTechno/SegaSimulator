package ir.segasim.ui

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat

/**
 * اسپلش ورودی: پس‌زمینه‌ی سفید، لوگو با زوم سریع و صدای کوتاه.
 *
 * چرا Compose؟ نسخه‌ی قبلی تصویر ثابت + صدا بود و با ویدیو روی بعضی
 * گوشی‌ها تصویر سیاه می‌ماند. این نسخه با [SplashScreen] روی همان پنجره‌ی
 * سفید اجرا می‌شود و اگر صدا نبود هم انیمیشن را کامل می‌کند.
 *
 * مسیرهای خروج (هر کدام اول اتفاق بیفتد):
 *  • پایان انیمیشن (۲.۵ ثانیه)      → برنامه
 *  • خطای پخش یا نبود فایل صوتی    → ادامه‌ی انیمیشن، سپس برنامه
 *  • تور اطمینان ۶ ثانیه           → برنامه
 */
class SplashActivity : ComponentActivity() {
    private var moved = false
    private val handler = Handler(Looper.getMainLooper())
    private val advance = Runnable { goToApp() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // پس‌زمینه‌ی سفید زیر نوارهای سیستم هم دیده شود و آیکون‌های
        // نوار وضعیت تیره بمانند (وگرنه سفید روی سفید محو می‌شوند).
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat
            .getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = true
        setContent {
            SplashScreen(onFinished = { goToApp() })
        }
        handler.postDelayed(advance, 6_000)
    }

    private fun goToApp() {
        if (moved) return
        moved = true
        handler.removeCallbacks(advance)
        runCatching {
            startActivity(Intent(this, MainActivity::class.java))
        }
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(advance)
        super.onDestroy()
    }
}
