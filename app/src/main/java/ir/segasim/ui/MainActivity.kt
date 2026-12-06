package ir.segasim.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.segasim.billing.EntitlementRepository
import ir.segasim.catalog.Game
import ir.segasim.catalog.GameRegistry
import ir.segasim.catalog.PlayerMode
import ir.segasim.data.MyGamesStore
import ir.segasim.data.RomLibrary
import ir.segasim.data.SettingsStore
import ir.segasim.net.NetSync
import ir.segasim.ui.theme.AppTheme
import ir.segasim.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** یک نشست بازی (ROM بارگذاری‌شده + حالت + اتصال شبکه‌ای اختیاری). */
data class PlaySession(
    val title: String,
    val rom: ByteArray,
    val mode: PlayerMode,
    val net: NetSync? = null,
    val catalogId: String? = null,
    val netHost: Boolean = false,
)

private enum class AppPage { Main, Settings, Gamepad }

private data class HostRequest(
    val game: Game,
    val rom: ByteArray,
)

class MainActivity : androidx.activity.ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        // لبه‌تالبه: پس‌زمینه زیر نوارهای سیستم می‌رود و منوها با
        // safeDrawing خودشان فاصله می‌گیرند. در صفحه‌ی بازی نوارها پنهان
        // می‌شوند و ناحیه‌ی دسته تغییری نمی‌کند (چیدمان ذخیره‌شده پاک نشود).
        androidx.core.view.WindowCompat
            .setDecorFitsSystemWindows(window, false)
        setContent { AppRoot() }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val settings = remember { SettingsStore(context) }
    val store = remember { MyGamesStore(context) }
    val library = remember { RomLibrary(context) }
    val scope = rememberCoroutineScope()

    var dark by remember { mutableStateOf(settings.isDark()) }
    var tab by remember { mutableStateOf(Tab.Home) }
    var page by remember { mutableStateOf(AppPage.Main) }
    var playing by remember { mutableStateOf<PlaySession?>(null) }

    var unlocked by remember { mutableStateOf(false) }
    var storeName by remember { mutableStateOf("فروشگاه") }
    val billing = remember { EntitlementRepository(context) { v -> unlocked = v } }
    LaunchedEffect(Unit) {
        billing.selectProvider()
        storeName = billing.providerDisplayName()
        withContext(Dispatchers.IO) { billing.refreshFromStore() }
    }

    var mineRefresh by remember { mutableIntStateOf(0) }
    val entries = remember(mineRefresh) { store.list() }

    var detail by remember { mutableStateOf<Game?>(null) }
    var detailHasRom by remember { mutableStateOf(false) }
    var detailStatus by remember { mutableStateOf("") }
    var importingGame by remember { mutableStateOf<Game?>(null) }
    var cheatGame by remember { mutableStateOf<Game?>(null) }
    var secretsGame by remember { mutableStateOf<Game?>(null) }
    var hostRequest by remember { mutableStateOf<HostRequest?>(null) }
    var joinOpen by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    // خطای دقیق فروشگاه (کد پاسخ مایکت/بازار) را نشان بده
    LaunchedEffect(billing) {
        billing.onPurchaseError = { text -> message = text }
    }

    fun buy() {
        val activity = context as? Activity
        if (activity == null) {
            message = "فروشگاه در دسترس نیست"
            return
        }
        if (!billing.launchPurchase(activity)) {
            message = "فروشگاه روی این گوشی نصب یا در دسترس نیست"
        }
    }

    fun restore() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { billing.refreshFromStore() }
            message = if (ok || billing.unlocked) "خرید شما بازیابی شد" else "خریدی برای بازیابی پیدا نشد"
        }
    }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            val target = importingGame
            importingGame = null
            if (uri == null) return@rememberLauncherForActivityResult
            scope.launch {
                val name = queryName(context, uri)
                val entry = withContext(Dispatchers.IO) { library.import(uri, name, target) }
                if (entry == null) {
                    val text = "افزودن فایل ناموفق بود"
                    if (target != null) detailStatus = text else message = text
                } else {
                    mineRefresh++
                    if (target != null) {
                        detailHasRom = withContext(Dispatchers.IO) { library.hasRom(target) }
                        detailStatus = "فایل بازی اضافه شد: ${entry.name}"
                    } else {
                        message = "افزوده شد: ${entry.name}"
                    }
                }
            }
        }

    fun addRom(game: Game?) {
        importingGame = game
        picker.launch(arrayOf("*/*"))
    }

    fun openDetail(game: Game) {
        detail = game
        detailStatus = ""
        detailHasRom = false
        scope.launch {
            val has = withContext(Dispatchers.IO) { library.hasRom(game) }
            if (detail?.id == game.id) detailHasRom = has
        }
    }

    fun startCatalogGame(
        game: Game,
        mode: PlayerMode,
    ) {
        scope.launch {
            detailStatus = "در حال خواندن فایل بازی…"
            val bytes = withContext(Dispatchers.IO) { library.find(game) }
            if (bytes == null) {
                detailHasRom = false
                detailStatus = "فایل بازی پیدا نشد — اول آن را از دستگاه اضافه کن"
            } else {
                detail = null
                playing = PlaySession(game.title, bytes, mode, null, game.id)
            }
        }
    }

    fun startHosting(game: Game) {
        scope.launch {
            detailStatus = "در حال آماده‌سازی میزبانی…"
            val bytes = withContext(Dispatchers.IO) { library.find(game) }
            if (bytes == null) {
                detailHasRom = false
                detailStatus = "فایل بازی پیدا نشد — اول آن را از دستگاه اضافه کن"
            } else {
                detail = null
                hostRequest = HostRequest(game, bytes)
            }
        }
    }

    fun playEntry(entry: MyGamesStore.Entry) {
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { store.readBytes(entry) }
            if (bytes == null) {
                message = "خواندن فایل ناموفق بود"
            } else {
                val catalog =
                    GameRegistry.find(entry.catalogId) ?: GameRegistry.findForRomName(entry.name)
                playing =
                    PlaySession(
                        title = entry.name,
                        rom = bytes,
                        mode = if (entry.twoPlayer) PlayerMode.HotSeat else PlayerMode.Single,
                        catalogId = catalog?.id,
                    )
            }
        }
    }

    AppTheme(dark = dark) {
        // کل برنامه راست‌به‌چپ — «خانه»ی اول در سمت راست نوار ناوبری
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val c = LocalAppColors.current
            val session = playing
            if (session != null) {
                EmulatorScreen(
                    session = session,
                    onExit = { playing = null },
                )
            } else {
                BackHandler(enabled = page != AppPage.Main) { page = AppPage.Main }

                Box(Modifier.fillMaxSize().background(c.bg)) {
                    when (page) {
                        AppPage.Settings -> {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                            ) {
                                SettingsScreen(
                                    settings = settings,
                                    dark = dark,
                                    onToggleDark = {
                                        dark = it
                                        settings.setDark(it)
                                    },
                                    onEditGamepad = { page = AppPage.Gamepad },
                                    onBack = { page = AppPage.Main },
                                )
                            }
                        }

                        AppPage.Gamepad -> {
                            GamepadEditorScreen(
                                settings = settings,
                                onBack = { page = AppPage.Main },
                            )
                        }

                        AppPage.Main -> {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing),
                            ) {
                                Box(Modifier.weight(1f)) {
                                    when (tab) {
                                        Tab.Home -> {
                                            FreeGamesScreen(
                                                unlocked = unlocked,
                                                onGame = { openDetail(it) },
                                                onPremiumClick = { tab = Tab.Premium },
                                            )
                                        }

                                        Tab.Mine -> {
                                            MyGamesScreen(
                                                unlocked = unlocked,
                                                entries = entries,
                                                storeName = storeName,
                                                onAdd = { addRom(null) },
                                                onEntry = { entry ->
                                                    val catalog =
                                                        GameRegistry.find(entry.catalogId)
                                                            ?: GameRegistry.findForRomName(entry.name)
                                                    if (catalog != null) openDetail(catalog) else playEntry(entry)
                                                },
                                                onDelete = {
                                                    store.delete(it)
                                                    mineRefresh++
                                                },
                                                onJoinNet = { joinOpen = true },
                                                onBuy = { buy() },
                                                onRestore = { restore() },
                                            )
                                        }

                                        Tab.Premium -> {
                                            PremiumGamesScreen(
                                                unlocked = unlocked,
                                                storeName = storeName,
                                                onGame = { openDetail(it) },
                                                onBuy = { buy() },
                                                onRestore = { restore() },
                                            )
                                        }

                                        Tab.Account -> {
                                            AccountScreen(
                                                unlocked = unlocked,
                                                storeName = storeName,
                                                dark = dark,
                                                onToggleDark = {
                                                    dark = it
                                                    settings.setDark(it)
                                                },
                                                onOpenSettings = { page = AppPage.Settings },
                                                onOpenGamepad = { page = AppPage.Gamepad },
                                                onOpenNet = { joinOpen = true },
                                                onBuy = { buy() },
                                                onRestore = { restore() },
                                            )
                                        }
                                    }
                                }
                                // چهار تب همیشه باقی می‌مانند؛ برخلاف نسخه‌ی
                                // قبلی، تب پریمیوم پس از خرید حذف نمی‌شود.
                                GlassNavBar(
                                    selected = tab,
                                    tabs = Tab.entries,
                                    onSelect = { tab = it },
                                )
                            }
                        }
                    }
                }

                val game = detail
                if (game != null) {
                    AlertDialog(
                        onDismissRequest = { detail = null },
                        containerColor = c.card,
                        title = {
                            Text(
                                "جزئیات بازی",
                                color = c.txt,
                                fontSize = 16.sp,
                            )
                        },
                        text = {
                            Column(
                                Modifier
                                    .heightIn(max = 520.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                GameDetailContent(
                                    game = game,
                                    unlocked = unlocked,
                                    hasRom = detailHasRom,
                                    onSingle = { startCatalogGame(game, PlayerMode.Single) },
                                    onHotSeat = { startCatalogGame(game, PlayerMode.HotSeat) },
                                    onHostNet = { startHosting(game) },
                                    onAddRom = { addRom(game) },
                                    onCheats = { cheatGame = game },
                                    onSecrets = { secretsGame = game },
                                    onBuy = { buy() },
                                )
                                if (detailStatus.isNotEmpty()) {
                                    InlineStatus(detailStatus)
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { detail = null }) {
                                Text("بستن", color = c.accent)
                            }
                        },
                    )
                }

                cheatGame?.let { game ->
                    CheatCatalogDialog(game = game, onDismiss = { cheatGame = null })
                }
                secretsGame?.let { game ->
                    SecretsDialog(game = game, onDismiss = { secretsGame = null })
                }

                hostRequest?.let { request ->
                    NetPlayDialog(
                        isHost = true,
                        game = request.game,
                        rom = request.rom,
                        onReady = { info, sync ->
                            hostRequest = null
                            playing =
                                PlaySession(
                                    title = info.title,
                                    rom = info.rom,
                                    mode = PlayerMode.HotSeat,
                                    net = sync,
                                    catalogId = info.catalogId,
                                    netHost = true,
                                )
                        },
                        onDismiss = { hostRequest = null },
                    )
                }

                if (joinOpen) {
                    NetPlayDialog(
                        isHost = false,
                        game = null,
                        rom = null,
                        onReady = { info, sync ->
                            joinOpen = false
                            playing =
                                PlaySession(
                                    title = info.title,
                                    rom = info.rom,
                                    mode = PlayerMode.HotSeat,
                                    net = sync,
                                    catalogId = info.catalogId,
                                    netHost = false,
                                )
                        },
                        onDismiss = { joinOpen = false },
                    )
                }

                message?.let { text ->
                    AlertDialog(
                        onDismissRequest = { message = null },
                        containerColor = c.card,
                        title = { Text("سگاگیم", color = c.txt, fontSize = 15.sp) },
                        text = { Text(text, color = c.txt, fontSize = 12.5.sp) },
                        confirmButton = {
                            TextButton(onClick = { message = null }) {
                                Text("باشه", color = c.accent)
                            }
                        },
                    )
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { billing.disconnect() }
    }
}

private fun queryName(
    context: android.content.Context,
    uri: Uri,
): String =
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { cur ->
            val idx = cur.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (cur.moveToFirst() && idx >= 0) cur.getString(idx) else "rom.bin"
        } ?: "rom.bin"
    } catch (_: Exception) {
        "rom.bin"
    }
