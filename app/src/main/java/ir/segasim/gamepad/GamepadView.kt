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
import kotlin.math.atan2
import kotlin.math.hypot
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
        // اگر جهت عوض شده، تغییرهای ذخیره‌نشده‌ی چیدمان قبلی را نگه دار.
        if (loaded && slot != name) save()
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
 * @param joystick به‌جای تصویر دی‌پد، یک جوی‌استیک آنالوگ نشان می‌دهد و
 *   حرکت انگشت را به همان هشت ناحیه‌ی دی‌پد نگاشت می‌کند.
 */
@Composable
fun GamepadPad(
    state: GamepadLayoutState,
    onBits: (Int) -> Unit,
    modifier: Modifier = Modifier,
    haptics: Boolean = true,
    interactive: Boolean = true,
    editMode: Boolean = false,
    joystick: Boolean = false,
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
                .pointerInput(profile, interactive, editMode, haptics, joystick, widthPx, heightPx) {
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
                                joystick = joystick,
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
                joystick = joystick,
                accent = colors.accent,
                line = colors.line,
            )
        }

        if (label != null && !editMode) {
            Text(
                label,
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 10.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 48.dp),
            )
        }
    }
}

private suspend fun PointerInputScope.playLoop(
    profile: GamepadProfile,
    haptics: Boolean,
    joystick: Boolean,
    haptic: HapticFeedback,
    onBits: (Int) -> Unit,
    onPressed: (Set<String>) -> Unit,
) {
    try {
        awaitPointerEventScope {
            val active = HashMap<PointerId, GamepadButton>()
            val joystickPointers = HashSet<PointerId>()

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

            fun updateJoystick(
                id: PointerId,
                x: Float,
                y: Float,
            ): Boolean {
                val zone = joystickZone(profile, x, y)
                val previous = active[id]
                if (zone === previous) return false
                if (zone != null) {
                    active[id] = zone
                    if (haptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } else {
                    active.remove(id)
                }
                return true
            }

            while (true) {
                val event = awaitPointerEvent()
                var changed = false
                for (change in event.changes) {
                    val previous = active[change.id]
                    if (change.pressed) {
                        if (joystick && joystickPointers.contains(change.id)) {
                            if (updateJoystick(change.id, change.position.x, change.position.y)) changed = true
                        } else if (joystick && isInsideJoystick(profile, change.position.x, change.position.y)) {
                            joystickPointers += change.id
                            if (updateJoystick(change.id, change.position.x, change.position.y)) changed = true
                        } else {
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
                        }
                        change.consume()
                    } else {
                        joystickPointers.remove(change.id)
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

private fun dpadRect(profile: GamepadProfile): RectF? = profile.buttons.firstOrNull { it.icon?.contains("DirectionalPad") == true }?.rect

private fun isInsideJoystick(
    profile: GamepadProfile,
    x: Float,
    y: Float,
): Boolean {
    val rect = dpadRect(profile) ?: return false
    val radius = min(rect.width(), rect.height()) / 2f
    return hypot(x - rect.centerX(), y - rect.centerY()) <= radius * 1.45f
}

/**
 * حرکت انگشت را به یکی از هشت ناحیه‌ی دی‌پد نگاشت می‌کند.
 * دایره‌ی مرده‌ی مرکزی مانع لرزش هنگام برگشت به وسط می‌شود.
 */
private fun joystickZone(
    profile: GamepadProfile,
    x: Float,
    y: Float,
): GamepadButton? {
    val rect = dpadRect(profile) ?: return null
    val radius = min(rect.width(), rect.height()) / 2f
    if (radius <= 0f) return null
    val dx = x - rect.centerX()
    val dy = y - rect.centerY()
    val distance = hypot(dx, dy)
    if (distance > radius * 1.45f || distance < radius * 0.16f) return null
    var degrees = Math.toDegrees(atan2(-dy.toDouble(), dx.toDouble())).toFloat()
    if (degrees < 0f) degrees += 360f
    val sector = ((degrees + 22.5f) / 45f).toInt() % 8
    val keys = GamepadDefaults.dpadKeysForSector(sector)
    return profile.buttons.firstOrNull {
        it.icon == null && it.keys.contentEquals(keys)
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
    joystick: Boolean,
    accent: Color,
    line: Color,
) {
    for (button in profile.buttons) {
        val icon = button.icon ?: continue

        if (joystick && icon.contains("DirectionalPad")) {
            drawJoystick(profile, button, pressed, accent, line)
            continue
        }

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

/** جوی‌استیک آنالوگ: پایه‌ی گرد + دسته‌ای که در جهت فعال حرکت می‌کند. */
private fun DrawScope.drawJoystick(
    profile: GamepadProfile,
    dpad: GamepadButton,
    pressed: Set<String>,
    accent: Color,
    line: Color,
) {
    val rect = dpad.rect
    val baseRadius = min(rect.width(), rect.height()) / 2f
    if (baseRadius <= 0f) return
    val center = Offset(rect.centerX(), rect.centerY())
    val zone = profile.buttons.firstOrNull { it.icon == null && it.id in pressed }
    var dx = 0f
    var dy = 0f
    if (zone != null) {
        dx = zone.rect.centerX() - center.x
        dy = zone.rect.centerY() - center.y
        val len = hypot(dx, dy)
        if (len > 0.001f) {
            dx /= len
            dy /= len
        }
    }
    val knobOffset = baseRadius * 0.40f
    drawCircle(
        color = Color(0xFF0B111A).copy(alpha = 0.85f),
        radius = baseRadius,
        center = center,
    )
    drawCircle(
        color = line.copy(alpha = 0.85f),
        radius = baseRadius,
        center = center,
        style = Stroke(width = 2.dp.toPx()),
    )
    drawCircle(
        color = line.copy(alpha = 0.28f),
        radius = baseRadius * 0.62f,
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
    drawCircle(
        color = if (zone != null) accent else line.copy(alpha = 0.65f),
        radius = baseRadius * 0.36f,
        center = Offset(center.x + dx * knobOffset, center.y + dy * knobOffset),
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.72f),
        radius = baseRadius * 0.075f,
        center = Offset(center.x + dx * knobOffset, center.y + dy * knobOffset),
    )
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
