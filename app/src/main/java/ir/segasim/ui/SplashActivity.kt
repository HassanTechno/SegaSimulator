package ir.segasim.ui

import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import ir.segasim.R

/**
 * اسپلش ورودی: تصویر ثابت تمام‌صفحه + صدای کوتاه اختصاصی.
 *
 * چرا دیگر VideoView نیست؟ روی برخی گوشی‌ها لایه‌ی ویدیو فقط صدا پخش
 * می‌کرد و تصویر سیاه می‌ماند. این نسخه تصویر JPEG داخل assets را
 * تضمینی نشان می‌دهد و صدای استخراج‌شده از همان ویدیو را جدا پخش می‌کند.
 *
 * مسیرهای خروج (هر کدام اول اتفاق بیفتد):
 *  • پایان صدا                     → برنامه
 *  • خطای پخش/نبود فایل صوتی       → برنامه
 *  • تور اطمینان ۱۲ ثانیه           → برنامه
 */
class SplashActivity : android.app.Activity() {
    private var moved = false
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val advance = Runnable { goToApp() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
            WindowManager.LayoutParams.FLAG_FULLSCREEN,
        )

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)

        val image = ImageView(this)
        image.setBackgroundColor(Color.BLACK)
        image.scaleType = ImageView.ScaleType.FIT_CENTER
        runCatching {
            assets.open("splash/sega.jpg").use { BitmapFactory.decodeStream(it) }
        }.getOrNull()?.let(image::setImageBitmap)

        root.addView(
            image,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        setContentView(root)

        player =
            runCatching {
                MediaPlayer.create(this, R.raw.splash_audio)?.apply {
                    setOnCompletionListener { goToApp() }
                    setOnErrorListener { _, _, _ ->
                        goToApp()
                        true
                    }
                    start()
                }
            }.getOrNull()

        // اگر پخش صدا به هر دلیلی شروع نشد، بیشتر از چند ثانیه معطل نکن.
        handler.postDelayed(advance, if (player != null) 12_000 else 4_000)
    }

    private fun goToApp() {
        if (moved) return
        moved = true
        handler.removeCallbacks(advance)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching {
            startActivity(android.content.Intent(this, MainActivity::class.java))
        }
        finish()
    }

    override fun onDestroy() {
        handler.removeCallbacks(advance)
        runCatching { player?.release() }
        player = null
        super.onDestroy()
    }
}
