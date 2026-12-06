package ir.segasim.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import ir.segasim.catalog.Cheat
import ir.segasim.catalog.CheatRepository
import ir.segasim.catalog.GameRegistry
import ir.segasim.catalog.PlayerMode
import ir.segasim.data.SaveStore
import ir.segasim.data.SettingsStore
import ir.segasim.emu.EmulatorEngine
import ir.segasim.gamepad.GamepadLayoutState
import ir.segasim.gamepad.GamepadPad
import ir.segasim.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ShortBuffer

/**
 * صفحه‌ی اجرای بازی:
 *  • ویدیو در بالا (با نرم‌سازی/کشیدگی/خطوط اسکن اختیاری)
 *  • دسته‌ی لمسی ۶ دکمه‌ای یا جوی‌استیک در پایین
 *  • منوی کامل داخل بازی: ادامه، ذخیره، بارگذاری، تقلب، رازها، تنظیمات،
 *    ریست و خروج به صفحه‌ی اصلی
 *  • در نت‌پلی یک دسته (بازیکن ۱ برای میزبان، بازیکن ۲ برای مهمان)
 */
@Composable
fun EmulatorScreen(
    session: PlaySession,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val saveStore = remember { SaveStore(context) }
    val saveKey = remember(session) { saveStore.keyFor(session.title, session.rom.size) }
    val isNet = session.net != null
    val hotSeat = session.mode == PlayerMode.HotSeat && !isNet
    val gamepadSlot = if (hotSeat) "hotseat" else "single"
    val gamepad = remember(gamepadSlot) { GamepadLayoutState(context, gamepadSlot) }

    val catalogGame = remember(session.catalogId) { GameRegistry.find(session.catalogId) }
    val cheats = remember(catalogGame?.id) { CheatRepository.load(context, catalogGame) }

    val frameTick = remember { mutableIntStateOf(0) }
    var desync by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var secretsOpen by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var menuMessage by remember { mutableStateOf("") }
    var enabledCheats by remember(catalogGame?.id) {
        mutableStateOf(cheats.filter { it.valid && it.enabledByDefault }.map { it.index }.toSet())
    }

    var muted by remember { mutableStateOf(settings.isMuted()) }
    var haptics by remember { mutableStateOf(settings.isHaptics()) }
    var stretch by remember { mutableStateOf(settings.isStretch()) }
    var autoSave by remember { mutableStateOf(settings.isAutoSave()) }
    var joystick by remember { mutableStateOf(settings.isJoystick()) }
    var showGamepad by remember { mutableStateOf(settings.isGamepadVisible()) }
    var smoothing by remember { mutableStateOf(settings.isSmoothing()) }
    var scanlines by remember { mutableStateOf(settings.isScanlines()) }

    /** در بازی شبکه‌ای Save State معنا ندارد؛ دو دستگاه باید هم‌گام بمانند. */
    val canSave = !isNet

    // در حین بازی: تمام‌صفحه‌ی واقعی (نوار وضعیت/ناوبری پنهان) و
    // روشن ماندن صفحه. هنگام خروج هر دو به حالت عادی برمی‌گردند.
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        if (window == null) {
            onDispose {}
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val engine =
        remember {
            EmulatorEngine(
                net = session.net,
                mode = session.mode,
                listener =
                    object : EmulatorEngine.Listener {
                        override fun onFrameReady(
                            width: Int,
                            height: Int,
                        ) {
                            frameTick.intValue++
                        }

                        override fun onDesync(frame: Long) {
                            desync = true
                        }
                    },
            )
        }

    fun applyCheatCodes() {
        if (isNet) return
        val codes = cheats.filter { it.valid && it.index in enabledCheats }.map { it.code }
        engine.applyCheats(codes)
    }

    fun saveNow(): Boolean {
        if (!engine.running || !canSave) return false
        val state = engine.saveState() ?: return false
        val ok = saveStore.save(saveKey, state)
        // SRAM جدا هم ذخیره می‌شود تا اگر روزی Save State پاک شد،
        // ذخیره‌ی داخل خود بازی (باتری‌خور) از دست نرود.
        engine.readSram()?.let { saveStore.saveSram(saveKey, it) }
        return ok
    }

    var videoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var bmpW by remember { mutableIntStateOf(0) }
    var bmpH by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        engine.muted = muted
        val result =
            withContext(Dispatchers.IO) {
                val romLoaded = engine.loadRom(session.rom, context.filesDir.absolutePath)
                var didResume = false
                if (romLoaded && canSave) {
                    // Save State شامل SRAM نیست؛ اول ذخیره‌ی باتری‌خور را
                    // برگردان، بعد Snapshot را بارگذاری کن.
                    saveStore.loadSram(saveKey)?.let { engine.writeSram(it) }
                    val state = saveStore.load(saveKey)
                    didResume = state != null && engine.loadState(state)
                }
                if (romLoaded && !isNet) {
                    val initial =
                        cheats
                            .filter { it.valid && it.enabledByDefault }
                            .map { it.code }
                    engine.applyCheats(initial)
                }
                romLoaded to didResume
            }
        loaded = result.first
        resumed = result.second
        loadFailed = !result.first
        if (!result.first) return@LaunchedEffect

        engine.start()

        // AudioTrack on a background thread, stopped when the screen disposes.
        withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            val track =
                runCatching {
                    AudioTrack(
                        AudioManager.STREAM_MUSIC,
                        44100,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                        44100 * 4,
                        AudioTrack.MODE_STREAM,
                    )
                }.getOrNull() ?: return@withContext
            try {
                track.play()
                while (engine.running) {
                    val data = engine.drainAudio()
                    if (data.isNotEmpty()) {
                        track.write(data, 0, data.size)
                    } else {
                        Thread.sleep(4)
                    }
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
            }
        }
    }

    // در نت‌پلی هسته را متوقف نمی‌کنیم؛ اگر یک طرف منو را باز کند و
    // ورودی نفرستد، طرف مقابل پشت قفل‌گام معطل می‌ماند. فقط ورودی محلی
    // صفر می‌شود تا بازیکن بدون کنترل نماند.
    LaunchedEffect(menu, editMode) {
        if (!isNet) engine.paused = menu || editMode
        if (menu || editMode || secretsOpen) {
            engine.padBits[0] = 0
            engine.padBits[1] = 0
        }
    }

    LaunchedEffect(muted) {
        engine.muted = muted
        settings.setMuted(muted)
    }

    LaunchedEffect(haptics) { settings.setHaptics(haptics) }
    LaunchedEffect(stretch) { settings.setStretch(stretch) }
    LaunchedEffect(autoSave) { settings.setAutoSave(autoSave) }
    LaunchedEffect(joystick) { settings.setJoystick(joystick) }
    LaunchedEffect(showGamepad) { settings.setGamepadVisible(showGamepad) }
    LaunchedEffect(smoothing) { settings.setSmoothing(smoothing) }
    LaunchedEffect(scanlines) { settings.setScanlines(scanlines) }

    // وقتی برنامه به پس‌زمینه می‌رود: توقف + ذخیره‌ی خودکار.
    val lifecycleOwner = LocalLifecycleOwner.current
    val editModeNow = rememberUpdatedState(editMode)
    val autoSaveNow = rememberUpdatedState(autoSave)
    DisposableEffect(lifecycleOwner) {
        val observer =
            LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    if (editModeNow.value) {
                        gamepad.save()
                        editMode = false
                    }
                    menu = true
                    if (engine.running && autoSaveNow.value && !isNet) saveNow()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (engine.running && autoSaveNow.value && !isNet) saveNow()
            // اول شبکه را قطع کن تا اگر موتور بازی داخل انتظار ورودی
            // طرف مقابل است، بلافاصله آزاد شود و stop() معطل نماند.
            session.net?.disconnect()
            engine.stop()
        }
    }

    // دکمه‌ی بازگشت سیستم: منو/چیدمان را ببندد، نه این‌که بازی را بکشد.
    BackHandler {
        when {
            editMode -> {
                gamepad.save()
                editMode = false
            }

            else -> {
                menu = true
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // ── ویدیو تمام‌صفحه؛ دسته روی همان تصویر می‌آید ─────────────
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loaded) {
                frameTick.intValue
                val src = engine.lastFrame
                val w = engine.lastWidth
                val h = engine.lastHeight
                if (src != null && w > 0 && h > 0) {
                    var bmp = videoBitmap
                    if (bmp == null || bmpW != w || bmpH != h) {
                        bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
                        videoBitmap = bmp
                        bmpW = w
                        bmpH = h
                    }
                    synchronized(bmp) {
                        val sb = ShortBuffer.wrap(src, 0, w * h)
                        bmp.copyPixelsFromBuffer(sb)
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "نمایش بازی",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = if (stretch) ContentScale.FillBounds else ContentScale.Fit,
                        filterQuality = if (smoothing) FilterQuality.Medium else FilterQuality.None,
                    )
                }
            } else {
                Text(
                    if (loadFailed) "بارگذاری بازی ناموفق بود" else "در حال بارگذاری…",
                    color = if (loadFailed) Color(0xFFFF6B6B) else Color.White,
                    fontSize = 13.sp,
                )
            }

            if (scanlines && loaded) {
                Canvas(Modifier.fillMaxSize()) {
                    val gap = 3.dp.toPx()
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = Color.Black.copy(alpha = 0.16f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f,
                        )
                        y += gap
                    }
                }
            }

            // سایه‌ی بالای صفحه تا نوار منو روی هر تصویری خوانا بماند.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.60f), Color.Transparent),
                        ),
                    ),
            )
        }

        // ── دسته‌ی لمسی روی تصویر ───────────────────────────────────
        // Canvas تمام صفحه است تا کاربر بتواند دکمه‌ها را در ویرایشگر
        // روی هر جای تصویر ببرد؛ چیدمان LTR می‌ماند تا در برنامه‌ی
        // راست‌به‌چپ آینه نشود (دسته‌ی واقعی سگا هم همین شکل است).
        if (showGamepad) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val padInteractive = !menu && !editMode && !secretsOpen
                val useJoystick = joystick && !editMode
                val padModifier = Modifier.fillMaxSize()
                when {
                    isNet -> {
                        GamepadPad(
                            state = gamepad,
                            onBits = { engine.padBits[0] = it },
                            modifier = padModifier,
                            haptics = haptics,
                            interactive = padInteractive,
                            editMode = editMode,
                            joystick = useJoystick,
                            label = if (session.netHost) "بازیکن ۱" else "بازیکن ۲",
                        )
                    }

                    hotSeat -> {
                        HotSeatPads(
                            state = gamepad,
                            haptics = haptics,
                            joystick = useJoystick,
                            interactive = padInteractive,
                            editMode = editMode,
                            onBitsP1 = { engine.padBits[0] = it },
                            onBitsP2 = { engine.padBits[1] = it },
                            modifier = padModifier,
                        )
                    }

                    else -> {
                        GamepadPad(
                            state = gamepad,
                            onBits = { engine.padBits[0] = it },
                            modifier = padModifier,
                            haptics = haptics,
                            interactive = padInteractive,
                            editMode = editMode,
                            joystick = useJoystick,
                        )
                    }
                }
            }
        }

        // ── نوار بالای صفحه ─────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OverlayChip("منو") { menu = true }
            if (showGamepad) {
                Spacer(Modifier.width(6.dp))
                OverlayChip(if (editMode) "پایان چیدمان" else "چیدمان") {
                    if (editMode) {
                        gamepad.save()
                        editMode = false
                    } else {
                        menu = false
                        editMode = true
                    }
                }
            }
            if (editMode) {
                Spacer(Modifier.width(6.dp))
                OverlayChip("بازنشانی") { gamepad.reset() }
            }
            Spacer(Modifier.weight(1f))
            if (!editMode) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        session.title,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.5.sp,
                        maxLines = 1,
                    )
                    val hint =
                        when {
                            isNet && session.netHost -> "میزبان · بازیکن ۱"
                            isNet -> "مهمان · بازیکن ۲"
                            resumed -> "ادامه از ذخیره‌ی قبلی"
                            else -> ""
                        }
                    if (hint.isNotEmpty()) {
                        Text(
                            hint,
                            color = Color.White.copy(alpha = 0.45f),
                            fontSize = 9.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        if (desync) {
            Text(
                if (isNet) "اتصال طرف مقابل قطع یا متوقف شد" else "ناهماهنگی در اجرا",
                color = Color(0xFFFF6B6B),
                fontSize = 11.5.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp),
            )
        }

        if (editMode) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    "بکش = جابه‌جایی · گوشه‌ی پایین‌راست = تغییر اندازه",
                    color = Color.White.copy(alpha = 0.8f),
                    fontSize = 10.sp,
                )
            }
        }

        if (menu) {
            GameMenuOverlay(
                title = session.title,
                canSave = canSave,
                isNet = isNet,
                hasSecrets = catalogGame?.secretsAsset != null,
                cheats = cheats,
                enabledCheats = enabledCheats,
                settings =
                    GameMenuSettings(
                        muted = muted,
                        haptics = haptics,
                        stretch = stretch,
                        smoothing = smoothing,
                        scanlines = scanlines,
                        autoSave = autoSave,
                        joystick = joystick,
                        showGamepad = showGamepad,
                    ),
                message = menuMessage,
                onResume = {
                    menu = false
                    menuMessage = ""
                },
                onSave = { menuMessage = if (saveNow()) "ذخیره شد" else "ذخیره ناموفق" },
                onLoad = {
                    val state = saveStore.load(saveKey)
                    val ok =
                        if (state != null) {
                            // مثل شروع مجدد: اول SRAM، بعد کل وضعیت.
                            saveStore.loadSram(saveKey)?.let { engine.writeSram(it) }
                            engine.loadState(state).also { if (it) applyCheatCodes() }
                        } else {
                            false
                        }
                    menuMessage = if (ok) "بارگذاری شد" else "ذخیره‌ی معتبری پیدا نشد"
                    if (ok) resumed = true
                },
                onReset = {
                    engine.reset()
                    resumed = false
                    applyCheatCodes()
                    menuMessage = "بازی از نو شروع شد"
                },
                onExit = {
                    if (engine.running) saveNow()
                    onExit()
                },
                onCheatToggle = { cheat, enabled ->
                    enabledCheats =
                        if (enabled) enabledCheats + cheat.index else enabledCheats - cheat.index
                    applyCheatCodes()
                    menuMessage =
                        if (enabled) "تقلب «${cheat.description}» فعال شد" else "تقلب غیرفعال شد"
                },
                onCheatApply = {
                    applyCheatCodes()
                    menuMessage = "کدهای فعال دوباره اعمال شدند"
                },
                onCheatClear = {
                    enabledCheats = emptySet()
                    engine.clearCheats()
                    menuMessage = "همه‌ی تقلب‌ها پاک شدند"
                },
                onSecrets = { secretsOpen = true },
                onEditLayout = {
                    if (showGamepad) {
                        menu = false
                        menuMessage = ""
                        editMode = true
                    } else {
                        menuMessage = "اول «نمایش دسته» را در تنظیمات روشن کن"
                    }
                },
                onToggleMuted = { muted = !muted },
                onToggleHaptics = { haptics = !haptics },
                onToggleStretch = { stretch = !stretch },
                onToggleSmoothing = { smoothing = !smoothing },
                onToggleScanlines = { scanlines = !scanlines },
                onToggleAutoSave = { autoSave = !autoSave },
                onToggleJoystick = { joystick = !joystick },
                onToggleGamepad = { showGamepad = !showGamepad },
            )
        }

        if (secretsOpen && catalogGame != null) {
            SecretsDialog(
                game = catalogGame,
                onDismiss = { secretsOpen = false },
            )
        }
    }
}

/**
 * دو دسته‌ی بازیکن ۱ و ۲ روی یک گوشی.
 *
 * در حالت افقی (کادر پهن‌تر از بلند) دو دسته کنار هم می‌آیند تا هر بازیکن
 * یک سمت گوشی را بگیرد؛ در حالت عمودی روی هم قرار می‌گیرند تا هر دسته
 * تمام عرض را داشته باشد و دکمه‌ها ریز نشوند.
 */
@Composable
private fun HotSeatPads(
    state: GamepadLayoutState,
    haptics: Boolean,
    joystick: Boolean,
    interactive: Boolean,
    editMode: Boolean,
    onBitsP1: (Int) -> Unit,
    onBitsP2: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val horizontal =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    BoxWithConstraints(modifier) {
        if (horizontal) {
            Row(Modifier.fillMaxSize()) {
                HotSeatPad(
                    state = state,
                    onBits = onBitsP1,
                    haptics = haptics,
                    joystick = joystick,
                    interactive = interactive,
                    editMode = editMode,
                    label = "بازیکن ۱",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                Box(Modifier.fillMaxHeight().width(1.dp).background(Color(0xFF11161F)))
                HotSeatPad(
                    state = state,
                    onBits = onBitsP2,
                    haptics = haptics,
                    joystick = joystick,
                    interactive = interactive,
                    editMode = editMode,
                    label = "بازیکن ۲",
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                HotSeatPad(
                    state = state,
                    onBits = onBitsP2,
                    haptics = haptics,
                    joystick = joystick,
                    interactive = interactive,
                    editMode = editMode,
                    label = "بازیکن ۲",
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                HorizontalDivider(color = Color(0xFF11161F))
                HotSeatPad(
                    state = state,
                    onBits = onBitsP1,
                    haptics = haptics,
                    joystick = joystick,
                    interactive = interactive,
                    editMode = editMode,
                    label = "بازیکن ۱",
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun HotSeatPad(
    state: GamepadLayoutState,
    onBits: (Int) -> Unit,
    haptics: Boolean,
    joystick: Boolean,
    interactive: Boolean,
    editMode: Boolean,
    label: String,
    modifier: Modifier,
) {
    GamepadPad(
        state = state,
        onBits = onBits,
        modifier = modifier,
        haptics = haptics,
        interactive = interactive,
        editMode = editMode,
        joystick = joystick,
        label = label,
    )
}

@Composable
private fun OverlayChip(
    text: String,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        Modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), shape),
    ) {
        TextButton(
            onClick = onClick,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        ) {
            Text(text, color = Color.White, fontSize = 12.sp, maxLines = 1)
        }
    }
}
