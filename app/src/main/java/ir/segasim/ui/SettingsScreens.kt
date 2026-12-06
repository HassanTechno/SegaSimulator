package ir.segasim.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.segasim.data.SettingsStore
import ir.segasim.gamepad.GamepadLayoutState
import ir.segasim.gamepad.GamepadPad
import ir.segasim.ui.theme.LocalAppColors

/**
 * صفحه‌ی کامل تنظیمات برنامه: دسته، شبیه‌ساز/گرافیک، ذخیره و تم.
 * همه‌ی تغییرها بلافاصله در [SettingsStore] ذخیره می‌شوند و صفحه‌ی بازی
 * بعدی با همین مقادیر بالا می‌آید.
 */
@Composable
fun SettingsScreen(
    settings: SettingsStore,
    dark: Boolean,
    onToggleDark: (Boolean) -> Unit,
    onEditGamepad: () -> Unit,
    onBack: () -> Unit,
) {
    var showGamepad by remember { mutableStateOf(settings.isGamepadVisible()) }
    var joystick by remember { mutableStateOf(settings.isJoystick()) }
    var haptics by remember { mutableStateOf(settings.isHaptics()) }
    var muted by remember { mutableStateOf(settings.isMuted()) }
    var stretch by remember { mutableStateOf(settings.isStretch()) }
    var smoothing by remember { mutableStateOf(settings.isSmoothing()) }
    var scanlines by remember { mutableStateOf(settings.isScanlines()) }
    var autoSave by remember { mutableStateOf(settings.isAutoSave()) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "تنظیمات",
                    color = LocalAppColors.current.txt,
                    fontSize = 25.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onBack) {
                    Text("بازگشت", color = LocalAppColors.current.accent, fontSize = 13.sp)
                }
            }
        }

        item {
            SectionTitle("دسته‌ی لمسی")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Column {
                    ToggleRow(
                        title = "نمایش دسته روی صفحه",
                        subtitle = "اگر خاموش باشد تصویر بازی تمام‌صفحه می‌شود",
                        checked = showGamepad,
                        onChange = {
                            showGamepad = it
                            settings.setGamepadVisible(it)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "جوی‌استیک به‌جای دی‌پد",
                        subtitle = "حرکت انگشت به هشت جهت دی‌پد نگاشت می‌شود",
                        checked = joystick,
                        onChange = {
                            joystick = it
                            settings.setJoystick(it)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "لرزش هنگام لمس دکمه‌ها",
                        subtitle = "بازخورد لمسی کوتاه روی هر دکمه",
                        checked = haptics,
                        onChange = {
                            haptics = it
                            settings.setHaptics(it)
                        },
                    )
                    SettingDivider()
                    ClickRow(
                        title = "جای دسته و اندازه‌ی دکمه‌ها",
                        subtitle = "کشیدن برای جابه‌جایی، گوشه‌ی پایین‌راست برای اندازه",
                        onClick = onEditGamepad,
                    )
                }
            }
        }

        item {
            SectionTitle("شبیه‌ساز و تصویر")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Column {
                    ToggleRow(
                        title = "صدای بازی",
                        subtitle = if (muted) "خاموش" else "روشن",
                        checked = !muted,
                        onChange = {
                            muted = !it
                            settings.setMuted(muted)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "کشیدن تصویر به تمام کادر",
                        subtitle = "اگر خاموش باشد نسبت اصلی حفظ می‌شود",
                        checked = stretch,
                        onChange = {
                            stretch = it
                            settings.setStretch(it)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "نرم‌سازی تصویر",
                        subtitle = "خاموش = پیکسل‌های شارپ و کلاسیک",
                        checked = smoothing,
                        onChange = {
                            smoothing = it
                            settings.setSmoothing(it)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "خطوط اسکن",
                        subtitle = "افکت تزئینی CRT روی تصویر بازی",
                        checked = scanlines,
                        onChange = {
                            scanlines = it
                            settings.setScanlines(it)
                        },
                    )
                    SettingDivider()
                    ToggleRow(
                        title = "ذخیره‌ی خودکار",
                        subtitle = "هنگام رفتن به پس‌زمینه یا خروج، Save State گرفته شود",
                        checked = autoSave,
                        onChange = {
                            autoSave = it
                            settings.setAutoSave(it)
                        },
                    )
                }
            }
        }

        item {
            SectionTitle("تم")
            Spacer(Modifier.height(8.dp))
            AppCard {
                ToggleRow(
                    title = "تم تاریک",
                    subtitle = if (dark) "مشکی و آبی" else "سفید و آبی",
                    checked = dark,
                    onChange = onToggleDark,
                )
            }
        }

        item {
            AppCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        "چیدمان دسته برای هر حالت و جهت جداگانه ذخیره می‌شود: " +
                            "تک‌نفره/دونفره و عمودی/افقی.",
                        color = LocalAppColors.current.sub,
                        fontSize = 11.5.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(10.dp)) }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    val c = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.txt, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.sub, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = c.accentOn,
                    checkedTrackColor = c.accent,
                ),
        )
    }
}

@Composable
private fun ClickRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val c = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.txt, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.sub, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Text("‹", color = c.sub, fontSize = 20.sp)
    }
}

@Composable
private fun SettingDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(LocalAppColors.current.line),
    )
}

/**
 * ویرایشگر چیدمان دسته.
 *
 * چهار ترکیب «تک‌نفره/دونفره × عمودی/افقی» فایل جدا دارند؛ این صفحه با
 * انتخاب حالت و چرخاندن گوشی، همان فایل جهت فعلی را ویرایش می‌کند.
 *
 * نکته‌ی مهم: کادر دسته دقیقاً تمام پنجره را پر می‌کند (نه فضای باقی‌مانده
 * زیر نوارهای تنظیمات) تا ابعاد آن با صفحه‌ی بازی یکی باشد. وگرنه چیدمان
 * ذخیره‌شده هنگام برگشت به بازی به‌صورت افقی/عمودی کشیده می‌شد و شکل
 * دکمه‌ها تغییر می‌کرد. کنترل‌های ویرایشگر روی همان تصویر می‌آیند.
 */
@Composable
fun GamepadEditorScreen(
    settings: SettingsStore,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val c = LocalAppColors.current
    val horizontal =
        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var twoPlayer by remember { mutableStateOf(false) }
    var joystick by remember { mutableStateOf(settings.isJoystick()) }
    val slot = if (twoPlayer) "hotseat" else "single"
    val state = remember(slot) { GamepadLayoutState(context, slot) }

    fun leave() {
        state.save()
        onBack()
    }

    DisposableEffect(state) {
        onDispose { state.save() }
    }

    BackHandler { leave() }

    Box(Modifier.fillMaxSize().background(Color(0xFF05080D))) {
        // ── پیش‌نمایش دقیقاً به اندازه‌ی صفحه‌ی بازی ───────────────────
        if (twoPlayer) {
            if (horizontal) {
                Row(Modifier.fillMaxSize()) {
                    EditorPad(state, joystick, Modifier.weight(1f).fillMaxHeight())
                    Box(Modifier.fillMaxHeight().width(1.dp).background(c.line))
                    EditorPad(state, joystick, Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    EditorPad(state, joystick, Modifier.weight(1f).fillMaxWidth())
                    HorizontalDivider(color = c.line)
                    EditorPad(state, joystick, Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            EditorPad(state, joystick, Modifier.fillMaxSize())
        }

        // ── کنترل‌های ویرایشگر، شناور روی دسته ──────────────────────
        Column(
            Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.82f),
                            Color.Black.copy(alpha = 0.35f),
                            Color.Transparent,
                        ),
                    ),
                ).statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("چیدمان دسته", color = c.txt, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { state.reset() }) {
                    Text("بازنشانی", color = c.warn, fontSize = 12.sp)
                }
                TextButton(onClick = { leave() }) {
                    Text("ذخیره و بازگشت", color = c.accent, fontSize = 12.5.sp)
                }
            }

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ModeChip("تک‌نفره", !twoPlayer) {
                    if (twoPlayer) {
                        state.save()
                        twoPlayer = false
                    }
                }
                ModeChip("دونفره", twoPlayer) {
                    if (!twoPlayer) {
                        state.save()
                        twoPlayer = true
                    }
                }
                ModeChip(if (joystick) "جوی‌استیک" else "دی‌پد", joystick) {
                    joystick = !joystick
                    settings.setJoystick(joystick)
                }
            }

            Text(
                "بکش = جابه‌جایی · گوشه‌ی پایین‌راست = تغییر اندازه · " +
                    "چیدمان هر جهت جدا ذخیره می‌شود؛ برای حالت افقی گوشی را بچرخان.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 10.sp,
                lineHeight = 14.sp,
                modifier = Modifier.padding(vertical = 3.dp),
            )
        }

        // در حالت دونفره، هر نیمه‌ی تصویر یکی از بازیکنان است تا چیدمان
        // همان نیم‌صفحه‌ای ذخیره شود که در بازی استفاده می‌شود.
        if (twoPlayer) {
            Text(
                if (horizontal) "بازیکن ۱ ←  ·  → بازیکن ۲" else "بالا: بازیکن ۲ · پایین: بازیکن ۱",
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 10.sp,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun EditorPad(
    state: GamepadLayoutState,
    joystick: Boolean,
    modifier: Modifier,
) {
    GamepadPad(
        state = state,
        onBits = {},
        modifier = modifier,
        haptics = false,
        interactive = false,
        editMode = true,
        joystick = joystick,
    )
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        Modifier
            .clip(shape)
            .background(if (selected) c.accentSoft else Color.Transparent)
            .border(1.dp, if (selected) c.accent.copy(alpha = 0.5f) else c.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            color = if (selected) c.accent else c.sub,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}
