package ir.segasim.gamepad

import android.content.Context
import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.segasim.ui.theme.LocalAppColors
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * وضعیت مشترک چیدمان بین دسته‌ی بازیکن ۱ و ۲.
 * چون هر دو دسته در یک صفحه‌اند، یک پروفایل و یک فایل ذخیره دارند.
 */
class GamepadLayoutState(
    private val context: Context,
    private val modeSlot: String,
) {
    var profile by mutableStateOf<GamepadProfile?>(null)
        private set

    var viewport by mutableStateOf(IntSize.Zero)
        private set

    var revision by mutableIntStateOf(0)
        private set

    private var screenLayout = 2
    private var loaded = false
    private var slot: String? = null

    fun ensure(size: IntSize) {
        if (size.width <= 0 || size.height <= 0) return
        // جهت را از خود دستگاه بگیر، نه از نسبت کادر دسته؛ در حالت
        // دو‌نفره‌ی عمودی کادر هر دسته تقریباً مربع می‌شود.
        val portrait = context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE
        val name = modeSlot + if (portrait) "_port" else "_land"
        if (loaded &&
            slot == name &&
            abs(viewport.width - size.width) <= 2 &&
            abs(viewport.height - size.height) <= 2
        ) {
            return
        }
        screenLayout = context.resources.configuration.screenLayout and 0xF
        profile = GamepadStore.loadOrCreate(context, name, size.width, size.height, screenLayout)
        viewport = size
        slot = name
        loaded = true
        revision++
    }

    fun save() {
        val name = slot ?: return
        profile?.let { GamepadStore.save(context, name, it) }
    }

    fun reset() {
        val size = viewport
        val name = slot ?: return
        if (size.width <= 0 || size.height <= 0) return
        profile = GamepadStore.reset(context, name, size.width, size.height, screenLayout)
        revision++
    }

    fun bump() {
        revision++
    }
}

/**
 * دسته‌ی لمسی قابل ویرایش.
 *
 * @param interactive وقتی false باشد (منو باز است) لمس‌ها نادیده گرفته می‌شوند.
 * @param editMode حالت چیدمان: کشیدن = جابه‌جایی، گوشه‌ی پایین‌راست = اندازه.
 */
@Composable
fun GamepadPad(
    state: GamepadLayoutState,
    onBits: (Int) -> Unit,
    modifier: Modifier = Modifier,
    haptics: Boolean = true,
    interactive: Boolean = true,
    editMode: Boolean = false,
    label: String? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val colors = LocalAppColors.current
    val textures = rememberGamepadTextures(context)

    var selectedId by remember { mutableStateOf<String?>(null) }
    var pressedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    BoxWithConstraints(modifier) {
        // اندازه‌ی دقیق پیکسلیِ همان کادری که Canvas پر می‌کند.
        val widthPx = constraints.maxWidth
        val heightPx = constraints.maxHeight

        LaunchedEffect(widthPx, heightPx) {
            state.ensure(IntSize(widthPx, heightPx))
        }

        val profile = state.profile

        // اگر منو باز شد یا وارد حالت ویرایش شدیم، بیت‌های گرفته‌شده را آزاد کن.
        LaunchedEffect(interactive, editMode, profile) {
            if (!interactive || editMode) {
                pressedIds = emptySet()
                onBits(0)
            }
        }

        // با بازنشانی/تغییر چیدمان، انتخاب قبلی بی‌معنی می‌شود.
        LaunchedEffect(profile) {
            selectedId = null
        }

        val tick = state.revision
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(profile, interactive, editMode, haptics, widthPx, heightPx) {
                    val p = profile ?: return@pointerInput
                    when {
                        editMode -> {
                            editLoop(
                                profile = p,
                                viewport = IntSize(widthPx, heightPx),
                                density = density,
                                // مقدار لحظه‌ای خوانده شود؛ چون pointerInput با
                                // تغییر انتخاب ری‌استارت نمی‌شود.
                                selectedId = { selectedId },
                                onSelect = { selectedId = it },
                                onChanged = { state.bump() },
                                onSave = { state.save() },
                            )
                        }

                        interactive -> {
                            playLoop(
                                profile = p,
                                haptics = haptics,
                                haptic = haptic,
                                onBits = onBits,
                                onPressed = { pressedIds = it },
                            )
                        }
                    }
                },
        ) {
            // tick در ترکیب خوانده می‌شود تا هر تغییر ویرایشگر باعث بازرسم شود.
            if (tick < 0) return@Canvas
            val p = profile ?: return@Canvas
            drawGamepad(
                profile = p,
                pressed = pressedIds,
                textures = textures,
                editMode = editMode,
                selectedId = selectedId,
                accent = colors.accent,
                line = colors.line,
            )
        }

        if (label != null && !editMode) {
            Text(
                label,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 4.dp),
            )
        }
    }
}

private suspend fun PointerInputScope.playLoop(
    profile: GamepadProfile,
    haptics: Boolean,
    haptic: HapticFeedback,
    onBits: (Int) -> Unit,
    onPressed: (Set<String>) -> Unit,
) {
    try {
        awaitPointerEventScope {
            val active = HashMap<PointerId, GamepadButton>()

            fun emit() {
                onPressed(active.values.mapTo(mutableSetOf()) { it.id })
                var bits = 0
                for (button in active.values) {
                    for (key in button.keys) {
                        if (key in 0..15) bits = bits or (1 shl key)
                    }
                }
                onBits(bits)
            }

            while (true) {
                val event = awaitPointerEvent()
                var changed = false
                for (change in event.changes) {
                    val previous = active[change.id]
                    if (change.pressed) {
                        val hit = hitTest(profile, change.position.x, change.position.y)
                        if (hit !== previous) {
                            if (hit != null) {
                                active[change.id] = hit
                                if (haptics) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            } else {
                                active.remove(change.id)
                            }
                            changed = true
                        }
                        change.consume()
                    } else {
                        if (previous != null) {
                            active.remove(change.id)
                            changed = true
                        }
                        if (change.previousPressed) change.consume()
                    }
                }
                if (changed) emit()
            }
        }
    } finally {
        // اگر ژست با باز شدن منو/چیدمان قطع شد، دکمه‌ها گیر نکنند.
        onPressed(emptySet())
        onBits(0)
    }
}

/**
 * تست برخورد با همان ترتیب اپ اصلی: ناحیه‌های چندکلیدی (مورب) اول،
 * بعد دکمه‌های عادی، و تصویر دی‌پد هرگز. START آخر تست می‌شود تا
 * مستطیل شفاف بزرگش روی دکمه‌های مجاور کلید ندزدد.
 */
private fun hitTest(
    profile: GamepadProfile,
    x: Float,
    y: Float,
): GamepadButton? {
    profile.buttons
        .firstOrNull { it.isCombo && !it.isVisual && it.contains(x, y) }
        ?.let { return it }
    profile.buttons
        .firstOrNull { !it.isCombo && !it.isVisual && it.id != "START" && it.contains(x, y) }
        ?.let { return it }
    return profile.buttons.firstOrNull { it.id == "START" && !it.isVisual && it.contains(x, y) }
}

private suspend fun PointerInputScope.editLoop(
    profile: GamepadProfile,
    viewport: IntSize,
    density: Density,
    selectedId: () -> String?,
    onSelect: (String?) -> Unit,
    onChanged: () -> Unit,
    onSave: () -> Unit,
) {
    val minSize = with(density) { 44.dp.toPx() }
    val handle = with(density) { 20.dp.toPx() }

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()

        val editable = profile.buttons.filter { it.icon != null }
        val selected = editable.firstOrNull { it.id == selectedId() }
        val onHandle =
            selected != null &&
                down.position.x >= selected.rect.right - handle &&
                down.position.x <= selected.rect.right + handle / 2f &&
                down.position.y >= selected.rect.bottom - handle &&
                down.position.y <= selected.rect.bottom + handle / 2f

        val target =
            if (onHandle) {
                selected
            } else {
                editable.lastOrNull { it.contains(down.position.x, down.position.y) }
            }
        if (!onHandle && target == null) {
            onSelect(null)
            return@awaitEachGesture
        }
        if (!onHandle && target != null) onSelect(target.id)
        val button = target ?: return@awaitEachGesture

        val resize = onHandle
        val original = RectF(button.rect)
        val startX = down.position.x
        val startY = down.position.y

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) {
                change.consume()
                break
            }
            val dx = change.position.x - startX
            val dy = change.position.y - startY
            if (resize) {
                val maxW = (viewport.width - original.left).coerceAtLeast(minSize)
                val maxH = (viewport.height - original.top).coerceAtLeast(minSize)
                val newW = (original.width() + dx).coerceIn(minSize, maxW)
                val newH = (original.height() + dy).coerceIn(minSize, maxH)
                button.rect.set(original.left, original.top, original.left + newW, original.top + newH)
            } else {
                val maxLeft = (viewport.width - original.width()).coerceAtLeast(0f)
                val maxTop = (viewport.height - original.height()).coerceAtLeast(0f)
                val left = (original.left + dx).coerceIn(0f, maxLeft)
                val top = (original.top + dy).coerceIn(0f, maxTop)
                button.rect.set(left, top, left + original.width(), top + original.height())
            }
            if (button.icon?.contains("DirectionalPad") == true) {
                GamepadDefaults.updateDpadZones(profile.buttons, button.rect)
            }
            onChanged()
            change.consume()
        }
        onSave()
    }
}

@Composable
private fun rememberGamepadTextures(context: Context): Map<String, ImageBitmap> =
    remember(context) {
        val map = HashMap<String, ImageBitmap>()
        runCatching {
            context.assets.list("gamepad/Textures")?.forEach { name ->
                if (!name.endsWith(".png", ignoreCase = true)) return@forEach
                context.assets.open("gamepad/Textures/$name").use { input ->
                    BitmapFactory.decodeStream(input)?.let { bitmap ->
                        map["Textures/$name"] = bitmap.asImageBitmap()
                    }
                }
            }
        }
        map
    }

private fun DrawScope.drawGamepad(
    profile: GamepadProfile,
    pressed: Set<String>,
    textures: Map<String, ImageBitmap>,
    editMode: Boolean,
    selectedId: String?,
    accent: Color,
    line: Color,
) {
    for (button in profile.buttons) {
        val icon = button.icon ?: continue
        val isPressed = button.id in pressed
        val image = textures[icon]

        if (image == null) {
            drawFallback(button, line)
        } else {
            val dst = IntOffset(button.rect.left.roundToInt(), button.rect.top.roundToInt())
            val dstSize =
                IntSize(
                    button.rect
                        .width()
                        .roundToInt()
                        .coerceAtLeast(1),
                    button.rect
                        .height()
                        .roundToInt()
                        .coerceAtLeast(1),
                )
            val alpha = if (isPressed) 1f else 0.63f
            if (isPressed && !button.isVisual) {
                scale(0.95f, 0.95f, pivot = Offset(button.rect.centerX(), button.rect.centerY())) {
                    drawImage(
                        image = image,
                        dstOffset = dst,
                        dstSize = dstSize,
                        alpha = alpha,
                        filterQuality = FilterQuality.Medium,
                    )
                }
            } else {
                drawImage(
                    image = image,
                    dstOffset = dst,
                    dstSize = dstSize,
                    alpha = alpha,
                    filterQuality = FilterQuality.Medium,
                )
            }
        }

        if (button.isVisual) {
            val zone = profile.buttons.firstOrNull { it.icon == null && it.id in pressed }
            if (zone != null) {
                drawCircle(
                    color = Color.White.copy(alpha = 0.33f),
                    radius = button.rect.width() * 0.15f,
                    center = Offset(zone.rect.centerX(), zone.rect.centerY()),
                )
            }
        }
    }

    if (!editMode) return
    for (button in profile.buttons) {
        if (button.icon == null) continue
        val selected = button.id == selectedId
        drawRect(
            color = if (selected) accent else line.copy(alpha = 0.72f),
            topLeft = Offset(button.rect.left, button.rect.top),
            size = Size(button.rect.width(), button.rect.height()),
            style = Stroke(width = if (selected) 2.5.dp.toPx() else 1.dp.toPx()),
        )
        if (selected) {
            drawCircle(
                color = accent,
                radius = 9.dp.toPx(),
                center = Offset(button.rect.right, button.rect.bottom),
            )
            drawCircle(
                color = Color.White,
                radius = 3.5.dp.toPx(),
                center = Offset(button.rect.right, button.rect.bottom),
            )
        }
    }
}

/** اگر تکسچر پیدا نشد، دکمه‌ی جایگزین با برچسب بکش. */
private fun DrawScope.drawFallback(
    button: GamepadButton,
    line: Color,
) {
    val radius = min(button.rect.width(), button.rect.height()) / 2f
    drawCircle(
        color = line.copy(alpha = 0.55f),
        radius = radius,
        center = Offset(button.rect.centerX(), button.rect.centerY()),
    )
    drawIntoCanvas { canvas ->
        val paint =
            Paint().apply {
                color = android.graphics.Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = radius * 0.55f
                isAntiAlias = true
            }
        val baseline = button.rect.centerY() - (paint.descent() + paint.ascent()) / 2f
        canvas.nativeCanvas.drawText(button.id.take(5), button.rect.centerX(), baseline, paint)
    }
}
