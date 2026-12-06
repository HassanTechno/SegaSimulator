package ir.segasim.ui

import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import ir.segasim.R
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay

/*
 * تایمینگ اندازه‌گیری‌شده از ویدیوی مرجع، با شروع صدا = ۰:
 *   حرکت دیده‌شده: ~۰.۳۳–۰.۷۰ ثانیه => ~۰.۱۴–۰.۵۱ ثانیه بعد از شروع صدا
 *   بخش شنیدنی صدا: ~۱.۸۳ ثانیه (فایل ۴.۱ ثانیه‌ای دنباله‌ی سکوت دارد)
 *
 * بنابراین ۱۵۰ / ۴۳۰ / ۵۰۰ میلی‌ثانیه با دقت یک فریم ۳۰fps درست است.
 * نگه‌داشت تا ۲۲۰۰ms و بعد محو ۳۰۰ms؛ کل اسپلش ۲۵۰۰ms.
 */
private const val LEAD_IN_MS = 150L
private const val ZOOM_MS = 280L
private const val ALPHA_MS = 150L
private const val SETTLE_MS = 70L
private const val HOLD_MS = 1_700L
private const val FADE_OUT_MS = 300L

/**
 * اسپلش تمام‌صفحه‌ی سفید با لوگویی که از دور به سمت دوربین می‌آید.
 *
 * منابع لازم:
 *  - res/drawable/app_logo.png
 *  - res/raw/splash_sound.mp3
 *
 * اگر صدا نبود یا پخش نشد، انیمیشن مستقل ادامه می‌دهد و در پایان
 * [onFinished] صدا زده می‌شود؛ Activity یک تور اطمینان هم دارد.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val currentOnFinished by rememberUpdatedState(onFinished)

    val scale = remember { Animatable(0.05f) }
    val alpha = remember { Animatable(0f) }

    val player =
        remember {
            runCatching { MediaPlayer.create(context, R.raw.splash_sound) }.getOrNull()
        }

    DisposableEffect(player) {
        onDispose {
            runCatching { player?.release() }
        }
    }

    LaunchedEffect(player) {
        // صدا از همان لحظه شروع می‌شود؛ ۱۵۰ms اول صفحه سفید می‌ماند.
        runCatching { player?.start() }

        delay(LEAD_IN_MS)

        // پرواز سریع به سمت دوربین، بعد یک نشست کوتاه.
        val zoomEasing = CubicBezierEasing(0.15f, 0.85f, 0.25f, 1f)

        listOf(
            async {
                scale.animateTo(
                    targetValue = 1.08f,
                    animationSpec = tween(ZOOM_MS.toInt(), easing = zoomEasing),
                )
            },
            async {
                alpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(ALPHA_MS.toInt()),
                )
            },
        ).awaitAll()

        // نشست کوچک: 1.08 -> 1.0 بین ۴۳۰ms و ۵۰۰ms.
        scale.animateTo(
            targetValue = 1f,
            animationSpec = tween(SETTLE_MS.toInt()),
        )

        // نگه‌داشت تا بخش شنیدنی صدای کوتاه تمام شود.
        delay(HOLD_MS)

        alpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(FADE_OUT_MS.toInt()),
        )
        currentOnFinished()
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.app_logo),
            contentDescription = null,
            modifier =
                Modifier
                    .size(220.dp)
                    .graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                        this.alpha = alpha.value
                    },
        )
    }
}
