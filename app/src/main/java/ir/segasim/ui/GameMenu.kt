package ir.segasim.ui

import android.annotation.SuppressLint
import android.webkit.WebView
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ir.segasim.catalog.Cheat
import ir.segasim.catalog.CheatRepository
import ir.segasim.catalog.Game
import ir.segasim.ui.theme.LocalAppColors
import android.graphics.Color as AndroidColor

/** وضعیت تنظیماتی که منوی درون‌بازی نمایش می‌دهد و تغییر می‌دهد. */
data class GameMenuSettings(
    val muted: Boolean,
    val haptics: Boolean,
    val stretch: Boolean,
    val smoothing: Boolean,
    val scanlines: Boolean,
    val autoSave: Boolean,
    val joystick: Boolean,
    val showGamepad: Boolean,
)

private enum class MenuPage { Main, Cheats, Settings }

/**
 * منوی تمام‌صفحه‌ی داخل بازی.
 *
 * بخش اصلی: ادامه، ذخیره، بارگذاری، تقلب، رازها، تنظیمات، ریست و خروج.
 * در بازی شبکه‌ای ذخیره/بارگذاری/تقلب/ریست غیرفعال است تا دو دستگاه
 * هم‌گام بمانند (هر تغییری که فقط روی یک هسته اعمال شود باعث desync می‌شود).
 */
@Composable
fun GameMenuOverlay(
    title: String,
    canSave: Boolean,
    isNet: Boolean,
    hasSecrets: Boolean,
    cheats: List<Cheat>,
    enabledCheats: Set<Int>,
    settings: GameMenuSettings,
    message: String,
    onResume: () -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onReset: () -> Unit,
    onExit: () -> Unit,
    onCheatToggle: (Cheat, Boolean) -> Unit,
    onCheatApply: () -> Unit,
    onCheatClear: () -> Unit,
    onSecrets: () -> Unit,
    onEditLayout: () -> Unit,
    onToggleMuted: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleStretch: () -> Unit,
    onToggleSmoothing: () -> Unit,
    onToggleScanlines: () -> Unit,
    onToggleAutoSave: () -> Unit,
    onToggleJoystick: () -> Unit,
    onToggleGamepad: () -> Unit,
) {
    val c = LocalAppColors.current
    var page by remember { mutableStateOf(MenuPage.Main) }

    BackHandler {
        if (page == MenuPage.Main) onResume() else page = MenuPage.Main
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.80f))
            .padding(12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .clip(RoundedCornerShape(22.dp))
                .background(c.card)
                .border(1.dp, c.line, RoundedCornerShape(22.dp))
                .padding(horizontal = 16.dp, vertical = 13.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when (page) {
                            MenuPage.Main -> "منوی بازی"
                            MenuPage.Cheats -> "تقلب‌ها"
                            MenuPage.Settings -> "تنظیمات"
                        },
                        color = c.txt,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (page == MenuPage.Main) {
                        Text(title, color = c.sub, fontSize = 10.5.sp, maxLines = 1)
                    }
                }
                if (page != MenuPage.Main) {
                    TextButton(onClick = { page = MenuPage.Main }) {
                        Text("بازگشت", color = c.accent, fontSize = 12.sp)
                    }
                }
                TextButton(onClick = onResume) {
                    Text("بستن", color = c.sub, fontSize = 12.sp)
                }
            }
            HorizontalDivider(color = c.line, modifier = Modifier.padding(vertical = 4.dp))

            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                when (page) {
                    MenuPage.Main -> {
                        MainMenu(
                            title = title,
                            canSave = canSave,
                            isNet = isNet,
                            hasSecrets = hasSecrets,
                            hasCheats = cheats.isNotEmpty(),
                            message = message,
                            onResume = onResume,
                            onSave = onSave,
                            onLoad = onLoad,
                            onReset = onReset,
                            onExit = onExit,
                            onCheats = { page = MenuPage.Cheats },
                            onSecrets = onSecrets,
                            onSettings = { page = MenuPage.Settings },
                        )
                    }

                    MenuPage.Cheats -> {
                        CheatsPage(
                            cheats = cheats,
                            enabled = enabledCheats,
                            message = message,
                            onToggle = onCheatToggle,
                            onApply = onCheatApply,
                            onClear = onCheatClear,
                        )
                    }

                    MenuPage.Settings -> {
                        SettingsPage(
                            settings = settings,
                            onEditLayout = onEditLayout,
                            onToggleMuted = onToggleMuted,
                            onToggleHaptics = onToggleHaptics,
                            onToggleStretch = onToggleStretch,
                            onToggleSmoothing = onToggleSmoothing,
                            onToggleScanlines = onToggleScanlines,
                            onToggleAutoSave = onToggleAutoSave,
                            onToggleJoystick = onToggleJoystick,
                            onToggleGamepad = onToggleGamepad,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainMenu(
    title: String,
    canSave: Boolean,
    isNet: Boolean,
    hasSecrets: Boolean,
    hasCheats: Boolean,
    message: String,
    onResume: () -> Unit,
    onSave: () -> Unit,
    onLoad: () -> Unit,
    onReset: () -> Unit,
    onExit: () -> Unit,
    onCheats: () -> Unit,
    onSecrets: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = LocalAppColors.current
    MenuAction("▶  ادامه‌ی بازی", c.accent, true, onResume)
    MenuAction("💾  ذخیره‌ی بازی", c.txt, canSave, onSave)
    MenuAction("📂  بارگذاری ذخیره", c.txt, canSave, onLoad)
    MenuAction("⚡  اجرای تقلب", c.txt, hasCheats && !isNet, onCheats)
    MenuAction("🔎  رازهای بازی و راهنما", c.txt, hasSecrets, onSecrets)
    MenuAction("⚙  تنظیمات", c.txt, true, onSettings)
    MenuAction(
        "↺  ریست بازی",
        c.warn,
        !isNet,
        onReset,
    )
    HorizontalDivider(color = c.line, modifier = Modifier.padding(vertical = 4.dp))
    MenuAction("⏻  خروج به صفحه‌ی اصلی", Color(0xFFFF6B6B), true, onExit)

    if (isNet) {
        Text(
            "در بازی دونفره‌ی شبکه‌ای، ذخیره، بارگذاری، تقلب و ریست غیرفعال است " +
                "تا هر دو گوشی دقیقاً یک بازی را ببینند.",
            color = c.sub,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        )
    }
    if (message.isNotEmpty()) {
        Text(
            message,
            color = c.good,
            fontSize = 11.5.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
    }
    Spacer(Modifier.height(6.dp))
}

@Composable
private fun MenuAction(
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = if (enabled) color else c.sub.copy(alpha = 0.45f),
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun CheatsPage(
    cheats: List<Cheat>,
    enabled: Set<Int>,
    message: String,
    onToggle: (Cheat, Boolean) -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit,
) {
    val c = LocalAppColors.current
    if (cheats.isEmpty()) {
        Text(
            "برای این بازی فایل تقلبی پیدا نشد.",
            color = c.sub,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(8.dp),
        )
        return
    }

    Text(
        "تقلب‌های معتبر را روشن کن؛ بلافاصله روی بازی اعمال می‌شوند. " +
            "کدهای ناقص (با حروف xx) نمایش داده می‌شوند ولی قابل اجرا نیستند.",
        color = c.sub,
        fontSize = 10.5.sp,
        lineHeight = 15.sp,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
    cheats.forEach { cheat ->
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    cheat.description,
                    color = if (cheat.valid) c.txt else c.sub,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    cheat.code,
                    color = if (cheat.valid) c.second else c.warn,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                )
                if (!cheat.valid) {
                    Text("کد ناقص — نیاز به مقدار مشخص دارد", color = c.warn, fontSize = 9.5.sp)
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = cheat.index in enabled,
                onCheckedChange = { onToggle(cheat, it) },
                enabled = cheat.valid,
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = c.accentOn,
                        checkedTrackColor = c.accent,
                    ),
            )
        }
        HorizontalDivider(color = c.line)
    }

    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmallAction("اعمال دوباره", c.accent, c.accentOn, onApply)
        SmallAction("پاک کردن همه", c.cardAlt, c.txt, onClear)
    }
    if (message.isNotEmpty()) {
        Text(message, color = c.good, fontSize = 11.sp, modifier = Modifier.padding(6.dp))
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettingsPage(
    settings: GameMenuSettings,
    onEditLayout: () -> Unit,
    onToggleMuted: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleStretch: () -> Unit,
    onToggleSmoothing: () -> Unit,
    onToggleScanlines: () -> Unit,
    onToggleAutoSave: () -> Unit,
    onToggleJoystick: () -> Unit,
    onToggleGamepad: () -> Unit,
) {
    val c = LocalAppColors.current
    MenuToggle("نمایش دسته", settings.showGamepad, onToggleGamepad)
    MenuToggle("جوی‌استیک به‌جای دی‌پد", settings.joystick, onToggleJoystick)
    MenuToggle("لرزش دسته", settings.haptics, onToggleHaptics)
    HorizontalDivider(color = c.line, modifier = Modifier.padding(vertical = 3.dp))
    MenuToggle("قطع صدا", settings.muted, onToggleMuted)
    MenuToggle("کشیدن تصویر", settings.stretch, onToggleStretch)
    MenuToggle("نرم‌سازی تصویر", settings.smoothing, onToggleSmoothing)
    MenuToggle("خطوط اسکن", settings.scanlines, onToggleScanlines)
    MenuToggle("ذخیره‌ی خودکار", settings.autoSave, onToggleAutoSave)
    HorizontalDivider(color = c.line, modifier = Modifier.padding(vertical = 3.dp))
    MenuAction("✥  ویرایش چیدمان دسته", c.second, true, onEditLayout)
    Text(
        "تنظیمات بلافاصله ذخیره می‌شوند و در بازی بعدی هم باقی می‌مانند.",
        color = c.sub,
        fontSize = 10.5.sp,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun MenuToggle(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val c = LocalAppColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onToggle() }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.txt, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = c.accentOn,
                    checkedTrackColor = c.accent,
                ),
        )
    }
}

// ===================== تقلب‌ها و رازها از کاتالوگ =====================

/** پیش‌نمایش تقلب‌های یک بازی در صفحه‌ی کاتالوگ (فقط خواندنی). */
@Composable
fun CheatCatalogDialog(
    game: Game,
    onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val cheats = remember(game.id) { CheatRepository.load(context, game) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = {
            Text("تقلب‌های ${game.title}", color = c.txt, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (cheats.isEmpty()) {
                    Text("فایل تقلبی برای این بازی پیدا نشد.", color = c.sub, fontSize = 12.sp)
                } else {
                    Text(
                        "این کدها را می‌توانی هنگام بازی از «منو → اجرای تقلب» روشن کنی.",
                        color = c.sub,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    cheats.forEach { cheat ->
                        Column(Modifier.padding(vertical = 5.dp)) {
                            Text(
                                cheat.description,
                                color = c.txt,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                cheat.code,
                                color = if (cheat.valid) c.second else c.warn,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            if (!cheat.valid) {
                                Text("ناقص — قابل اجرا نیست", color = c.warn, fontSize = 9.5.sp)
                            }
                        }
                        HorizontalDivider(color = c.line)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("بستن", color = c.accent) }
        },
    )
}

/**
 * رازها و راهنمای بازی: فایل HTML فارسی داخل assets با WebView نمایش
 * داده می‌شود. فایل CSS کنار همان پوشه است و آفلاین بار می‌شود؛
 * جاوااسکریپت برای امنیت خاموش است.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SecretsDialog(
    game: Game,
    onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    val context = LocalContext.current
    val asset = game.secretsAsset ?: return
    val webView =
        remember(asset) {
            WebView(context).apply {
                setBackgroundColor(AndroidColor.WHITE)
                settings.javaScriptEnabled = false
                settings.allowFileAccess = true
                settings.domStorageEnabled = false
                loadUrl("file:///android_asset/$asset")
            }
        }
    DisposableEffect(webView) {
        onDispose {
            runCatching {
                webView.stopLoading()
                webView.destroy()
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(c.card)
                .border(1.dp, c.line, RoundedCornerShape(20.dp)),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "رازهای ${game.title}",
                    color = c.txt,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onDismiss) {
                    Text("بستن", color = c.accent)
                }
            }
            AndroidView(
                factory = { webView },
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            Text(
                "این راهنما بخشی از کاتالوگ آفلاین برنامه است.",
                color = c.sub,
                fontSize = 9.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
            )
        }
    }
}
