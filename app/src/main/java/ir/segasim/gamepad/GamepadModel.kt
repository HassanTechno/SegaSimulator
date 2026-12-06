package ir.segasim.gamepad

import android.content.Context
import android.content.SharedPreferences
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * پورت ساختار دسته‌ی لمسی «سگا استیشن» (com.rahmati.sega) برای سگالاک.
 *
 * تفاوت عمدی با نسخه‌ی اصلی:
 *  • چیدمان پیش‌فرض نسبت به اندازه‌ی واقعی «ناحیه‌ی دسته» مقیاس می‌شود،
 *    نه کل صفحه؛ چون در سگالاک ویدیو بالای صفحه است و دسته پایین.
 *  • کلیدهای SharedPreferences در فایل مستقل gamepad_layout ذخیره می‌شوند
 *    تا با تنظیمات دیگر برنامه قاطی نشوند. نام کلیدها همان اسکیمای اصلی است.
 *  • ویرایشگر با «کشیدن = جابه‌جایی» و «گوشه‌ی پایین‌راست = تغییر اندازه»
 *    کار می‌کند (لمس طولانی حذف شد تا روی گوشی ساده‌تر باشد).
 */

/** شناسه‌های استاندارد libretro؛ Genesis Plus GX آن‌ها را به دکمه‌های سگا نگاشت می‌کند. */
object LibretroKey {
    const val B = 0
    const val Y = 1
    const val SELECT = 2
    const val START = 3
    const val UP = 4
    const val DOWN = 5
    const val LEFT = 6
    const val RIGHT = 7
    const val A = 8
    const val X = 9
    const val L = 10
    const val R = 11
}

/**
 * یک عنصر روی دسته.
 *
 * - icon != null + keys == [-1]  → تصویر دی‌پد (فقط نمایش، نه کلید)
 * - icon == null + keys in 4..7  → ناحیه‌ی نامرئی دی‌پد (تک‌جهته یا مورب)
 * - icon != null + keys >= 0     → دکمه‌ی کنش
 *
 * مختصات مطلق پیکسلی‌اند؛ دقیقاً مثل اپ اصلی.
 */
class GamepadButton(
    val id: String,
    val keys: IntArray,
    var icon: String?,
    val rect: RectF,
) {
    var pressed: Boolean = false

    val primaryKey: Int get() = if (keys.size == 1) keys[0] else -1

    /** تصویر دی‌پد؛ هرگز به‌عنوان کلید تست برخورد نمی‌شود. */
    val isVisual: Boolean get() = icon != null && primaryKey < 0

    val isCombo: Boolean get() = keys.size > 1

    fun contains(
        x: Float,
        y: Float,
    ): Boolean = rect.contains(x, y)

    fun copy(): GamepadButton = GamepadButton(id, keys.copyOf(), icon, RectF(rect))

    override fun toString(): String = "GamepadButton(id=$id, keys=${keys.joinToString(",")}, icon=$icon, rect=$rect)"
}

/** چیدمان کامل برای یک اندازه‌ی صفحه. */
class GamepadProfile(
    var screenWidth: Int = 0,
    var screenHeight: Int = 0,
    val buttons: MutableList<GamepadButton> = mutableListOf(),
) {
    fun findDpadVisual(): GamepadButton? = buttons.firstOrNull { it.icon?.contains("DirectionalPad") == true }

    fun copy(): GamepadProfile =
        GamepadProfile(
            screenWidth,
            screenHeight,
            buttons.mapTo(mutableListOf()) { it.copy() },
        )

    /**
     * چیدمان را به ابعاد کادر جدید مقیاس می‌دهد.
     * در ویرایشگر، ارتفاع کادر با نوار بالا کمتر از صفحه‌ی بازی است؛
     * بدون این کار چیدمان ذخیره‌شده در بازی پذیرفته نمی‌شد.
     */
    fun scaledTo(
        width: Int,
        height: Int,
    ): GamepadProfile {
        if (screenWidth <= 0 || screenHeight <= 0 || width <= 0 || height <= 0) {
            return copy().also {
                it.screenWidth = width
                it.screenHeight = height
            }
        }
        val sx = width.toFloat() / screenWidth
        val sy = height.toFloat() / screenHeight
        val scaled =
            GamepadProfile(
                width,
                height,
                buttons.mapTo(mutableListOf()) { button ->
                    val r = button.rect
                    GamepadButton(
                        button.id,
                        button.keys.copyOf(),
                        button.icon,
                        RectF(r.left * sx, r.top * sy, r.right * sx, r.bottom * sy),
                    )
                },
            )
        return scaled
    }

    /** چیدمانی که برای گوشی دیگری ذخیره شده باشد، اگر کاملاً بیرون از صفحه باشد رد می‌شود. */
    fun isPlausibleFor(
        width: Int,
        height: Int,
    ): Boolean {
        if (width <= 0 || height <= 0 || buttons.isEmpty()) return false
        val right = buttons.maxOf { it.rect.right }
        val bottom = buttons.maxOf { it.rect.bottom }
        val left = buttons.minOf { it.rect.left }
        val top = buttons.minOf { it.rect.top }
        return right <= width * 1.20f + 1f &&
            bottom <= height * 1.05f + 1f &&
            left >= -width * 0.20f - 1f &&
            top >= -height * 0.05f - 1f
    }
}

/**
 * چیدمان پیش‌فرض، برگرفته از TouchControllerInitializer اپ اصلی.
 *
 * طرح مرجع ۲۴۰۰×۱۰۸۰ است (همان چیدمانی که در preview.png دیده شد):
 *   دی‌پد ۵۵۲، دکمه‌ها ۱۸۰، فاصله ۱۹.۲، START ۱۸۰×۱۹۲.
 * برای ناحیه‌های کوچک‌تر همه‌ی اندازه‌ها با یک ضریب یکسان کوچک می‌شوند تا
 * نسبت‌ها و شکل مورب دکمه‌ها حفظ شود.
 */
object GamepadDefaults {
    const val VERSION = 2

    private const val REF_DPAD = 552f
    private const val REF_BUTTON = 180f
    private const val REF_SEP = 19.2f
    private const val REF_LEFT = 12f
    private const val REF_RIGHT = 109.2f
    private const val REF_DPAD_BOTTOM = 24f
    private const val REF_BUTTON_BOTTOM = 36f
    private const val REF_START_W = 180f
    private const val REF_START_H = 192f
    private const val REF_START_BOTTOM = 96f

    /** دی‌پد + حاشیه‌ی چپ و راست + خوشه‌ی دکمه‌ها؛ کمتر از این عرض جا نمی‌شود. */
    private const val LAYOUT_WIDTH_UNITS = 1252f

    /** ارتفاع واقعی خوشه (از بالای Z تا پایین A) + حاشیه‌ی پایین. */
    private const val LAYOUT_HEIGHT_UNITS = 595.2f

    /** عرض لازم وقتی START بین دی‌پد و دکمه‌ها می‌نشیند (با حاشیه‌ی امن). */
    private const val GAP_WIDTH_UNITS = 1450f

    /** ارتفاع لازم وقتی START بالای خوشه‌ی دکمه‌ها می‌نشیند. */
    private const val ABOVE_HEIGHT_UNITS = 794f

    private const val ZONE_RADIUS_FACTOR = 0.85f
    private const val ZONE_SIZE_DIVISOR = 3.5f

    private val ZONE_NAMES =
        arrayOf(
            "DPAD_RIGHT",
            "DPAD_UP_RIGHT",
            "DPAD_UP",
            "DPAD_UP_LEFT",
            "DPAD_LEFT",
            "DPAD_DOWN_LEFT",
            "DPAD_DOWN",
            "DPAD_DOWN_RIGHT",
        )

    private val ZONE_KEYS =
        arrayOf(
            intArrayOf(LibretroKey.RIGHT),
            intArrayOf(LibretroKey.UP, LibretroKey.RIGHT),
            intArrayOf(LibretroKey.UP),
            intArrayOf(LibretroKey.UP, LibretroKey.LEFT),
            intArrayOf(LibretroKey.LEFT),
            intArrayOf(LibretroKey.DOWN, LibretroKey.LEFT),
            intArrayOf(LibretroKey.DOWN),
            intArrayOf(LibretroKey.DOWN, LibretroKey.RIGHT),
        )

    /**
     * @param screenLayoutSize مقدار Configuration.screenLayout and 0xF
     *   (2 = normal، 3 = large، 4 = xlarge). روی تبلت‌ها سقف اندازه کمتر می‌شود.
     */
    fun build(
        width: Int,
        height: Int,
        screenLayoutSize: Int = 2,
    ): GamepadProfile {
        require(width > 0 && height > 0) { "width/height must be positive" }

        val cap =
            when (screenLayoutSize) {
                3 -> 0.60f
                4 -> 0.45f
                else -> 1f
            }
        val s =
            minOf(
                cap,
                // یا START در فاصله‌ی وسط جا می‌شود (عرض بیشتر لازم است)،
                // یا بالای دکمه‌ها (ارتفاع بیشتر لازم است). بزرگ‌ترین
                // مقیاسی را بردار که یکی از این دو حالت را کامل جا کند.
                maxOf(
                    minOf(width / GAP_WIDTH_UNITS, height / LAYOUT_HEIGHT_UNITS),
                    minOf(width / LAYOUT_WIDTH_UNITS, height / ABOVE_HEIGHT_UNITS),
                ),
            ).coerceAtLeast(0.02f)

        val w = width.toFloat()
        val h = height.toFloat()

        val dpadSize = REF_DPAD * s
        val buttonW = REF_BUTTON * s
        val separation = REF_SEP * s
        val left = REF_LEFT * s
        val right = REF_RIGHT * s
        val dpadBottom = REF_DPAD_BOTTOM * s
        val buttonBottom = REF_BUTTON_BOTTOM * s

        val dpadX = left
        val dpadY = h - dpadSize - dpadBottom

        // ستون‌های مورب دکمه‌ها (همان فرمول اصلی)
        val c1 = w - right - (buttonW * 3f + separation * 2f)
        val c2 = h - buttonBottom - buttonW
        val c3 = c1 + buttonW + separation
        val c4 = c2 - buttonW / 2f
        val c5 = c3 + buttonW + separation
        val c6 = c4 - buttonW / 2f

        val buttons = ArrayList<GamepadButton>(16)

        fun action(
            id: String,
            key: Int,
            icon: String,
            x: Float,
            y: Float,
        ) {
            buttons +=
                GamepadButton(
                    id,
                    intArrayOf(key),
                    icon,
                    RectF(x, y, x + buttonW, y + buttonW),
                )
        }

        action("A", LibretroKey.Y, "Textures/ButtonA.png", c1, c2)
        action("B", LibretroKey.B, "Textures/ButtonB.png", c3, c4)
        action("C", LibretroKey.A, "Textures/ButtonC.png", c5, c6)
        action("X", LibretroKey.L, "Textures/ButtonX.png", c1, c2 - buttonW - separation)
        action("Y", LibretroKey.X, "Textures/ButtonY.png", c3, c4 - buttonW - separation)
        action("Z", LibretroKey.R, "Textures/ButtonZ.png", c5, c6 - buttonW - separation)

        // START: اگر بین دی‌پد و دکمه‌ها جا شود همان‌جا (مثل اصل)، وگرنه
        // بالای خوشه‌ی دکمه‌ها تا روی دی‌پد نیفتد.
        val startW = REF_START_W * s
        val startH = REF_START_H * s
        val gapLeft = dpadX + dpadSize
        val gapRight = c1
        val startFitsGap = gapRight - gapLeft >= startW + 12f * s
        val startX: Float
        val startY: Float
        if (startFitsGap) {
            // وسط فاصله‌ی بین دی‌پد و دکمه‌ها (در مرجع اصلی هم همین‌جاست).
            startX = (gapLeft + gapRight - startW) / 2f
            startY = h - REF_START_BOTTOM * s - startH
        } else {
            startX = w - right - startW
            // بالای خوشه‌ی دکمه‌ها (نه بالای ناحیه‌ی دسته) تا در صفحه‌ی
            // عمودی که ناحیه‌ی دسته بلند است، از دکمه‌ها دور نیفتد.
            startY = (c6 - buttonW - separation - startH - 6f * s).coerceAtLeast(4f * s)
        }
        buttons +=
            GamepadButton(
                "START",
                intArrayOf(LibretroKey.START),
                "Textures/StartButton.png",
                RectF(startX, startY, startX + startW, startY + startH),
            )

        // هشت ناحیه‌ی نامرئی ۸-جهته + تصویر دی‌پد (دقیقاً مثل setAnalog8Way)
        val cx = dpadX + dpadSize / 2f
        val cy = dpadY + dpadSize / 2f
        val radius = min(dpadSize, dpadSize) / 2f * ZONE_RADIUS_FACTOR
        val zone = min(dpadSize, dpadSize) / ZONE_SIZE_DIVISOR
        for (i in 0..7) {
            val angle = Math.toRadians(i * 45.0)
            val zx = cx + cos(angle).toFloat() * radius - zone / 2f
            val zy = cy - sin(angle).toFloat() * radius - zone / 2f
            buttons +=
                GamepadButton(
                    ZONE_NAMES[i],
                    ZONE_KEYS[i].copyOf(),
                    null,
                    RectF(zx, zy, zx + zone, zy + zone),
                )
        }
        buttons +=
            GamepadButton(
                "DPAD",
                intArrayOf(-1),
                "Textures/DirectionalPad.png",
                RectF(dpadX, dpadY, dpadX + dpadSize, dpadY + dpadSize),
            )

        return GamepadProfile(width, height, buttons)
    }

    fun build(
        context: Context,
        width: Int,
        height: Int,
    ): GamepadProfile = build(width, height, context.resources.configuration.screenLayout and 0xF)

    /** نواحی ۸-جهته را از روی مستطیل تصویر دی‌پد از نو می‌سازد (ویرایشگر). */
    fun updateDpadZones(
        buttons: MutableList<GamepadButton>,
        dpad: RectF,
    ) {
        val side = min(dpad.width(), dpad.height())
        if (side <= 0f) return
        val radius = side / 2f * ZONE_RADIUS_FACTOR
        val zone = side / ZONE_SIZE_DIVISOR
        val cx = dpad.centerX()
        val cy = dpad.centerY()
        for (button in buttons) {
            if (button.icon != null) continue
            if (button.keys.isEmpty()) continue
            if (button.keys.any { it < LibretroKey.UP || it > LibretroKey.RIGHT }) continue
            val index = zoneIndexFor(button.keys) ?: continue
            val angle = Math.toRadians(index * 45.0)
            val zx = cx + cos(angle).toFloat() * radius - zone / 2f
            val zy = cy - sin(angle).toFloat() * radius - zone / 2f
            button.rect.set(zx, zy, zx + zone, zy + zone)
        }
    }

    fun dpadKeysForSector(sector: Int): IntArray = ZONE_KEYS[((sector % 8) + 8) % 8].copyOf()

    private fun zoneIndexFor(keys: IntArray): Int? {
        val set = keys.toSet()
        return when (set) {
            setOf(LibretroKey.RIGHT) -> 0
            setOf(LibretroKey.UP, LibretroKey.RIGHT) -> 1
            setOf(LibretroKey.UP) -> 2
            setOf(LibretroKey.UP, LibretroKey.LEFT) -> 3
            setOf(LibretroKey.LEFT) -> 4
            setOf(LibretroKey.DOWN, LibretroKey.LEFT) -> 5
            setOf(LibretroKey.DOWN) -> 6
            setOf(LibretroKey.DOWN, LibretroKey.RIGHT) -> 7
            else -> null
        }
    }
}

/**
 * ذخیره/بازخوانی با همان اسکیمای اپ اصلی:
 *   num_buttons, button_<i>_{x,y,w,h,icon,is_multi,code,key_count,key_<j>}
 *
 * فایل: gamepad_layout.xml (به‌جای <package>_preferences.xml اپ اصلی)
 * کلیدهای gp_* برای تشخیص تغییر اندازه‌ی ناحیه‌ی دسته اضافه شده‌اند.
 */
object GamepadStore {
    private const val PREFS_PREFIX = "gamepad_layout"
    private const val MAX_BUTTONS = 512
    private const val KEY_SCREEN_W = "gp_screen_width"
    private const val KEY_SCREEN_H = "gp_screen_height"
    private const val KEY_VERSION = "gp_layout_version"

    /**
     * هر حالت/جهت یک فایل جدا دارد (مثلاً gamepad_layout_single_land) تا
     * چیدمانی که برای یک‌نفره در حالت افقی تنظیم شده، با شروع بازی دونفره
     * یا چرخش گوشی بازنویسی نشود. کلیدهای داخل فایل همان اسکیمای اپ اصلی است.
     */
    fun prefs(
        context: Context,
        slot: String,
    ): SharedPreferences = context.getSharedPreferences("${PREFS_PREFIX}_$slot", Context.MODE_PRIVATE)

    fun save(
        context: Context,
        slot: String,
        profile: GamepadProfile,
        sync: Boolean = false,
    ): Boolean {
        val editor = prefs(context, slot).edit()
        editor.putInt("num_buttons", profile.buttons.size)
        profile.buttons.forEachIndexed { i, button ->
            val r = button.rect
            editor.putFloat("button_${i}_x", r.left)
            editor.putFloat("button_${i}_y", r.top)
            editor.putFloat("button_${i}_w", r.width())
            editor.putFloat("button_${i}_h", r.height())
            editor.putString("button_${i}_icon", button.icon ?: "")
            if (button.keys.size > 1) {
                editor.putInt("button_${i}_is_multi", 1)
                editor.putInt("button_${i}_key_count", button.keys.size)
                button.keys.forEachIndexed { j, key ->
                    editor.putInt("button_${i}_key_$j", key)
                }
            } else {
                editor.putInt("button_${i}_is_multi", 0)
                editor.putInt("button_${i}_code", button.keys.firstOrNull() ?: -1)
            }
        }
        editor.putBoolean("pref_use_default_input", false)
        editor.putInt(KEY_SCREEN_W, profile.screenWidth)
        editor.putInt(KEY_SCREEN_H, profile.screenHeight)
        editor.putInt(KEY_VERSION, GamepadDefaults.VERSION)
        return if (sync) {
            editor.commit()
        } else {
            editor.apply()
            true
        }
    }

    fun load(
        context: Context,
        slot: String,
    ): GamepadProfile? {
        val prefs = prefs(context, slot)
        val count = prefs.getInt("num_buttons", -1)
        if (count <= 0 || count > MAX_BUTTONS) return null

        val buttons = ArrayList<GamepadButton>(count)
        for (i in 0 until count) {
            val x = prefs.getFloat("button_${i}_x", 0f)
            val y = prefs.getFloat("button_${i}_y", 0f)
            val w = prefs.getFloat("button_${i}_w", 100f)
            val h = prefs.getFloat("button_${i}_h", 100f)
            val icon =
                prefs
                    .getString("button_${i}_icon", "")
                    ?.takeIf { it.isNotEmpty() }
            val multi = prefs.getInt("button_${i}_is_multi", 0) == 1
            val keys =
                if (multi) {
                    val keyCount = prefs.getInt("button_${i}_key_count", 0).coerceIn(0, 16)
                    IntArray(keyCount) { j -> prefs.getInt("button_${i}_key_$j", 0) }
                } else {
                    intArrayOf(prefs.getInt("button_${i}_code", 0))
                }
            val id =
                when {
                    icon == null -> "ZONE_$i"
                    icon.contains("DirectionalPad") -> "DPAD"
                    icon.contains("ButtonA") -> "A"
                    icon.contains("ButtonB") -> "B"
                    icon.contains("ButtonC") -> "C"
                    icon.contains("ButtonX") -> "X"
                    icon.contains("ButtonY") -> "Y"
                    icon.contains("ButtonZ") -> "Z"
                    icon.contains("StartButton") -> "START"
                    else -> "BUTTON_$i"
                }
            buttons += GamepadButton(id, keys, icon, RectF(x, y, x + w, y + h))
        }

        val width = prefs.getInt(KEY_SCREEN_W, 0)
        val height = prefs.getInt(KEY_SCREEN_H, 0)
        return GamepadProfile(width, height, buttons)
    }

    /**
     * اگر چیدمان ذخیره‌شده برای همین اندازه باشد برمی‌گرداند؛ وگرنه
     * چیدمان پیش‌فرض جدید می‌سازد و ذخیره می‌کند.
     */
    fun loadOrCreate(
        context: Context,
        slot: String,
        width: Int,
        height: Int,
        screenLayoutSize: Int,
    ): GamepadProfile {
        val loaded = load(context, slot)
        // چند پیکسل اختلاف (نوار ناوبری/فونت سیستم) نباید چیدمان کاربر را پاک کند.
        val sameSize =
            loaded != null &&
                abs(loaded.screenWidth - width) <= 12 &&
                abs(loaded.screenHeight - height) <= 12
        if (loaded != null &&
            loaded.buttons.isNotEmpty() &&
            loaded.screenWidth > 0 &&
            loaded.screenHeight > 0
        ) {
            if (sameSize) {
                if (loaded.isPlausibleFor(width, height)) {
                    loaded.screenWidth = width
                    loaded.screenHeight = height
                    return loaded
                }
            } else {
                // ویرایشگر و صفحه‌ی بازی ممکن است چند ده پیکسل اختلاف ارتفاع
                // داشته باشند؛ چیدمان را نسبت به کادر جدید مقیاس بده تا حرکت
                // و اندازه‌ی انتخاب‌شده‌ی کاربر از دست نرود.
                val scaled = loaded.scaledTo(width, height)
                if (scaled.isPlausibleFor(width, height)) {
                    save(context, slot, scaled)
                    return scaled
                }
            }
        }
        val fresh = GamepadDefaults.build(width, height, screenLayoutSize)
        save(context, slot, fresh)
        return fresh
    }

    fun reset(
        context: Context,
        slot: String,
        width: Int,
        height: Int,
        screenLayoutSize: Int,
    ): GamepadProfile {
        val fresh = GamepadDefaults.build(width, height, screenLayoutSize)
        save(context, slot, fresh)
        return fresh
    }

    /** فقط کلیدهای دسته را پاک می‌کند و تنظیمات دیگر را دست نمی‌زند. */
    fun clear(
        context: Context,
        slot: String,
    ) {
        val prefs = prefs(context, slot)
        val editor = prefs.edit()
        val count = prefs.getInt("num_buttons", 0)
        for (i in 0 until count) {
            for (suffix in arrayOf("x", "y", "w", "h", "icon", "is_multi", "code", "key_count")) {
                editor.remove("button_${i}_$suffix")
            }
            val keyCount = prefs.getInt("button_${i}_key_count", 0)
            for (j in 0 until keyCount) editor.remove("button_${i}_key_$j")
        }
        editor.remove("num_buttons")
        editor.remove("pref_use_default_input")
        editor.remove(KEY_SCREEN_W)
        editor.remove(KEY_SCREEN_H)
        editor.remove(KEY_VERSION)
        editor.apply()
    }
}
