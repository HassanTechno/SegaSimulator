package ir.segasim.ui

import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.view.WindowManager
import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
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

/* ------------------------------------------------------------------ *
 * این صفحه از بیت‌های استاندارد libretro (RETRO_DEVICE_ID_JOYPAD_*)
 * استفاده می‌کند؛ دسته‌ی لمسی خودش آن‌ها را در gamepad می‌سازد.
 * ------------------------------------------------------------------ */

/**
 * صفحه‌ی اجرای بازی:
 *  • ویدیو در بالا
 *  • دسته‌ی لمسی ۶ دکمه‌ای با چیدمان قابل ویرایش و قابل ذخیره در پایین
 *  • منوی توقف: ذخیره/بارگذاری State، ریست، صدا، لرزش و خروج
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
    val gamepadSlot = if (session.mode == PlayerMode.HotSeat) "hotseat" else "single"
    val gamepad = remember(gamepadSlot) { GamepadLayoutState(context, gamepadSlot) }

    val frameTick = remember { mutableIntStateOf(0) }
    var desync by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var loadFailed by remember { mutableStateOf(false) }
    var resumed by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var editMode by remember { mutableStateOf(false) }
    var menuMessage by remember { mutableStateOf("") }
    var muted by remember { mutableStateOf(settings.isMuted()) }
    var haptics by remember { mutableStateOf(settings.isHaptics()) }
    var stretch by remember { mutableStateOf(settings.isStretch()) }
    var autoSave by remember { mutableStateOf(settings.isAutoSave()) }

    /** در بازی شبکه‌ای Save State معنا ندارد؛ دو دستگاه باید هم‌گام بمانند. */
    val canSave = session.net == null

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

    LaunchedEffect(menu, editMode) {
        engine.paused = menu || editMode
        if (menu || editMode) {
            engine.padBits[0] = 0
            engine.padBits[1] = 0
        }
    }

    LaunchedEffect(muted) {
        engine.muted = muted
        settings.setMuted(muted)
    }

    LaunchedEffect(haptics) {
        settings.setHaptics(haptics)
    }

    LaunchedEffect(stretch) {
        settings.setStretch(stretch)
    }

    LaunchedEffect(autoSave) {
        settings.setAutoSave(autoSave)
    }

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
                    if (engine.running && autoSaveNow.value) saveNow()
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (engine.running && autoSaveNow.value) saveNow()
            engine.stop()
            session.net?.disconnect()
        }
    }

    // دکمه‌ی بازگشت سیستم: منو/چیدمان را ببندد، نه این‌که بازی را بکشد.
    BackHandler {
        when {
            menu -> {
                menu = false
                menuMessage = ""
            }

            editMode -> {
                gamepad.save()
                editMode = false
            }

            else -> {
                menu = true
            }
        }
    }

    Column(Modifier.fillMaxSize().background(Color.Black)) {
        // ── ویدیو ───────────────────────────────────────────────
        Box(
            Modifier.fillMaxWidth().weight(0.56f).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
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
                    )
                }
            } else {
                Text(
                    if (loadFailed) "بارگذاری بازی ناموفق بود" else "در حال بارگذاری…",
                    color = if (loadFailed) Color(0xFFFF6B6B) else Color.White,
                    fontSize = 13.sp,
                )
            }

            if (desync) {
                Text(
                    "ناهماهنگی — اتصال را دوباره برقرار کن",
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
                )
            }

            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayChip("بازگشت") {
                    // ذخیره‌ی خودکار هنگام خروج در onDispose انجام می‌شود.
                    onExit()
                }
                Spacer(Modifier.width(6.dp))
                OverlayChip("منو") { menu = true }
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
                        if (resumed) {
                            Text(
                                "ادامه از ذخیره‌ی قبلی",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 9.5.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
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
        }

        // ── دسته ────────────────────────────────────────────────
        // چیدمان دسته همیشه LTR است تا در برنامه‌ی راست‌به‌چپ آینه نشود؛
        // دسته‌ی واقعی سگا هم همین شکل است.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            val padInteractive = !menu && !editMode
            when (session.mode) {
                PlayerMode.Single -> {
                    GamepadPad(
                        state = gamepad,
                        onBits = { engine.padBits[0] = it },
                        modifier = Modifier.weight(0.44f).fillMaxWidth(),
                        haptics = haptics,
                        interactive = padInteractive,
                        editMode = editMode,
                    )
                }

                PlayerMode.HotSeat -> {
                    HotSeatPads(
                        state = gamepad,
                        haptics = haptics,
                        interactive = padInteractive,
                        editMode = editMode,
                        onBitsP1 = { engine.padBits[0] = it },
                        onBitsP2 = { engine.padBits[1] = it },
                        modifier = Modifier.weight(0.44f).fillMaxWidth(),
                    )
                }
            }
        }
    }

    if (menu) {
        GameMenuDialog(
            canSave = canSave,
            muted = muted,
            haptics = haptics,
            stretch = stretch,
            autoSave = autoSave,
            message = menuMessage,
            onResume = {
                menu = false
                menuMessage = ""
            },
            onSave = {
                menuMessage = if (saveNow()) "ذخیره شد" else "ذخیره ناموفق"
            },
            onLoad = {
                val state = saveStore.load(saveKey)
                val ok =
                    if (state != null) {
                        // مثل شروع مجدد: اول SRAM، بعد کل وضعیت.
                        saveStore.loadSram(saveKey)?.let { engine.writeSram(it) }
                        engine.loadState(state)
                    } else {
                        false
                    }
                menuMessage = if (ok) "بارگذاری شد" else "ذخیره‌ی معتبری پیدا نشد"
                if (ok) resumed = true
            },
            onReset = {
                engine.reset()
                resumed = false
                menuMessage = "بازی از نو شروع شد"
            },
            onToggleMute = { muted = !muted },
            onToggleHaptics = { haptics = !haptics },
            onToggleStretch = { stretch = !stretch },
            onToggleAutoSave = { autoSave = !autoSave },
            onEditLayout = {
                menu = false
                menuMessage = ""
                editMode = true
            },
            onExit = {
                if (engine.running) saveNow()
                onExit()
            },
        )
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
        label = label,
    )
}

// ===================== اجزای منو و نوار بالا =====================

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

@Composable
private fun GameMenuDialog(
    canSave: Boolean,
    muted: Boolean,
    haptics: Boolean,
    stretch: Boolean,
    autoSave: Boolean,
    message: String,
    onResume: () -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onReset: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleStretch: () -> Unit,
    onToggleAutoSave: () -> Unit,
    onEditLayout: () -> Unit,
    onExit: () -> Unit,
) {
    val c = LocalAppColors.current
    AlertDialog(
        onDismissRequest = onResume,
        containerColor = c.card,
        title = { Text("منوی بازی", color = c.txt, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                MenuItem("ذخیره‌ی سریع", enabled = canSave, color = c.txt, onClick = onSave)
                MenuItem("بارگذاری ذخیره", enabled = canSave, color = c.txt, onClick = onLoad)
                MenuItem("شروع دوباره‌ی بازی", color = c.warn, onClick = onReset)
                HorizontalDivider(color = c.line, modifier = Modifier.padding(vertical = 2.dp))
                MenuItem(
                    if (muted) "صدا: خاموش  ←  روشن کن" else "صدا: روشن  ←  خاموش کن",
                    color = c.txt,
                    onClick = onToggleMute,
                )
                MenuItem(
                    if (haptics) "لرزش دسته: روشن  ←  خاموش کن" else "لرزش دسته: خاموش  ←  روشن کن",
                    color = c.txt,
                    onClick = onToggleHaptics,
                )
                MenuItem(
                    if (stretch) "نسبت تصویر: کشیده  ←  اصلی" else "نسبت تصویر: اصلی  ←  کشیده",
                    color = c.txt,
                    onClick = onToggleStretch,
                )
                MenuItem(
                    if (autoSave) "ذخیره‌ی خودکار: روشن  ←  خاموش کن" else "ذخیره‌ی خودکار: خاموش  ←  روشن کن",
                    color = c.txt,
                    onClick = onToggleAutoSave,
                )
                MenuItem("ویرایش چیدمان دسته", color = c.second, onClick = onEditLayout)
                if (!canSave) {
                    Text(
                        "در بازی شبکه‌ای، ذخیره و بارگذاری غیرفعال است تا دو دستگاه هماهنگ بمانند.",
                        color = c.sub,
                        fontSize = 10.5.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                if (message.isNotEmpty()) {
                    Text(
                        message,
                        color = c.good,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onResume) { Text("ادامه", color = c.accent) }
        },
        dismissButton = {
            TextButton(onClick = onExit) {
                Text(if (canSave) "ذخیره و خروج" else "خروج", color = c.sub)
            }
        },
    )
}

@Composable
private fun MenuItem(
    label: String,
    color: Color,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
    ) {
        Text(
            label,
            color = if (enabled) color else color.copy(alpha = 0.35f),
            fontSize = 13.sp,
            textAlign = TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** دیالوگ اتصال شبکه‌ای LAN. */
@Composable
fun NetDialog(
    onConnect: (Boolean, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    var ip by remember { mutableStateOf("192.168.1.100") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("بازی شبکه‌ای (LAN)", color = c.txt, fontSize = 16.sp) },
        text = {
            Column {
                Text(
                    "هر دو گوشی روی یک وای‌فای باشند و ROM یکسان داشته باشند. " +
                        "میزبان منتظر می‌ماند و مهمان IP میزبان را وارد می‌کند.",
                    color = c.sub,
                    fontSize = 12.5.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("IP میزبان") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Row {
                TextButton(onClick = { onConnect(true, "") }) { Text("میزبان", color = c.good) }
                TextButton(onClick = { onConnect(false, ip) }) { Text("مهمان", color = c.second) }
                TextButton(onClick = onDismiss) { Text("بستن", color = c.sub) }
            }
        },
    )
}
