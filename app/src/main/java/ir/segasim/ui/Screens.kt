package ir.segasim.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.segasim.BuildConfig
import ir.segasim.catalog.Game
import ir.segasim.catalog.GameRegistry
import ir.segasim.data.MyGamesStore
import ir.segasim.ui.theme.LocalAppColors

// ===================== هدر و اجزای مشترک =====================

/**
 * هدر صفحه‌ی اول: لوگو و نام برنامه وسط، وضعیت پریمیوم در گوشه‌ی
 * بالا-چپ (در چیدمان راست‌به‌چپ یعنی TopEnd).
 */
@Composable
fun BrandHeader(
    unlocked: Boolean,
    onPremiumClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalAppColors.current
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SegaGameMark(size = 44.dp)
            Spacer(Modifier.width(11.dp))
            Text("سگاگیم", color = c.txt, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }
        PremiumBadge(
            unlocked = unlocked,
            onClick = onPremiumClick,
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

@Composable
private fun PremiumBadge(
    unlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = LocalAppColors.current
    val tint = if (unlocked) c.good else c.warn
    Row(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.32f), RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Star,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(13.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            if (unlocked) "پریمیوم فعال" else "پریمیوم قفل",
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun PageTitle(
    title: String,
    subtitle: String? = null,
) {
    val c = LocalAppColors.current
    Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(title, color = c.txt, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = c.sub, fontSize = 12.sp)
        }
    }
}

@Composable
fun GameCard(
    game: Game,
    locked: Boolean,
    onClick: () -> Unit,
) {
    val c = LocalAppColors.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(5f / 6f)
                .background(c.cardAlt),
        ) {
            CoverImage(
                path = game.coverAsset,
                contentDescription = game.title,
                modifier = Modifier.fillMaxSize(),
            )
            if (locked) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = "قفل",
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.align(Alignment.Center).size(24.dp),
                )
            }
            if (game.supportsTwoPlayer) {
                Pill(
                    "۲ نفره",
                    c.second,
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Text(
                game.title,
                color = c.txt,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 17.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                game.author,
                color = c.sub,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun CoverImage(
    path: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val bitmap = rememberCover(path)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = ContentScale.Crop,
        )
    } else {
        Box(modifier, contentAlignment = Alignment.Center) {
            SegaGameMark(size = 30.dp)
        }
    }
}

// ===================== صفحه‌ی بازی‌های رایگان =====================

@Composable
fun FreeGamesScreen(
    unlocked: Boolean,
    onGame: (Game) -> Unit,
    onPremiumClick: () -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 138.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            BrandHeader(unlocked = unlocked, onPremiumClick = onPremiumClick)
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "بازی‌های رایگان",
                color = LocalAppColors.current.txt,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
        items(GameRegistry.freeGames, key = { it.id }) { game ->
            GameCard(game = game, locked = false) { onGame(game) }
        }
    }
}

// ===================== صفحه‌ی پریمیوم =====================

@Composable
fun PremiumGamesScreen(
    unlocked: Boolean,
    storeName: String,
    onGame: (Game) -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
) {
    if (unlocked) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 138.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                PageTitle("بازی‌های پریمیوم")
            }
            items(GameRegistry.premiumGames, key = { it.id }) { game ->
                GameCard(game = game, locked = false) { onGame(game) }
            }
        }
    } else {
        LockedCatalogScreen(
            title = "بازی‌های پریمیوم",
            subtitle = "۹۹ بازی کلاسیک مگا درایو، آماده‌ی نصب و اجرا",
            benefits =
                listOf(
                    "دسترسی کامل به کاتالوگ پریمیوم",
                    "بازی دونفره روی یک گوشی",
                    "بازی دونفره با دو گوشی روی وای‌فای",
                    "تقلب‌ها و راهنمای فارسی همه‌ی بازی‌ها",
                ),
            seedGames = GameRegistry.premiumGames.take(24),
            storeName = storeName,
            onBuy = onBuy,
            onRestore = onRestore,
        )
    }
}

// ===================== صفحه‌ی بازی‌های من =====================

@Composable
fun MyGamesScreen(
    unlocked: Boolean,
    entries: List<MyGamesStore.Entry>,
    storeName: String,
    onAdd: () -> Unit,
    onEntry: (MyGamesStore.Entry) -> Unit,
    onDelete: (MyGamesStore.Entry) -> Unit,
    onJoinNet: () -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
) {
    if (!unlocked) {
        LockedCatalogScreen(
            title = "بازی‌های من",
            subtitle = "ROMهای خودت را اضافه کن و همراه با کاور و راهنما اجرا کن",
            benefits =
                listOf(
                    "افزودن ROM از حافظه‌ی دستگاه",
                    "نگه‌داری ROMها بین اجراهای برنامه",
                    "اجرای دونفره روی یک گوشی",
                    "اتصال به بازی دونفره‌ی گوشی دیگر",
                ),
            seedGames = (GameRegistry.freeGames + GameRegistry.premiumGames).take(24),
            storeName = storeName,
            onBuy = onBuy,
            onRestore = onRestore,
        )
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 138.dp),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                PageTitle("بازی‌های من")
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PrimaryButton(
                        "افزودن ROM از دستگاه",
                        icon = Icons.Filled.Add,
                        modifier = Modifier.widthIn(max = 360.dp),
                        filled = true,
                        onClick = onAdd,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    PrimaryButton(
                        "اتصال به بازی میزبان",
                        icon = Icons.Filled.Share,
                        modifier = Modifier.widthIn(max = 360.dp),
                        filled = false,
                        onClick = onJoinNet,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (entries.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                AppCard {
                    EmptyHint(
                        "هنوز بازی‌ای اضافه نکرده‌ای",
                        "فایل ROM (bin، gen، md، smd) را از حافظه انتخاب کن",
                    )
                }
            }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) {
                SectionTitle("ROMهای من", entries.size.toString())
            }
            items(entries, key = { it.id }) { entry ->
                RomCard(
                    entry = entry,
                    onClick = { onEntry(entry) },
                    onDelete = { onDelete(entry) },
                )
            }
        }
    }
}

@Composable
private fun RomCard(
    entry: MyGamesStore.Entry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = LocalAppColors.current
    val catalogGame =
        remember(entry.catalogId, entry.name) {
            GameRegistry.find(entry.catalogId) ?: GameRegistry.findForRomName(entry.name)
        }
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.line, shape)
            .clickable(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(5f / 6f)
                .background(c.cardAlt),
        ) {
            CoverImage(
                path = catalogGame?.coverAsset,
                contentDescription = entry.name,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .clickable(onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "حذف",
                    tint = Color.White.copy(alpha = 0.82f),
                    modifier = Modifier.size(15.dp),
                )
            }
            if (entry.twoPlayer) {
                Pill(
                    "۲ نفره",
                    c.second,
                    Modifier.align(Alignment.BottomEnd).padding(8.dp),
                )
            }
        }
        Column(Modifier.padding(horizontal = 9.dp, vertical = 8.dp)) {
            Text(
                entry.name,
                color = c.txt,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 16.sp,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                if (catalogGame != null) catalogGame.title else "ROM شخصی",
                color = c.sub,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ===================== صفحه‌ی حساب =====================

@Composable
fun AccountScreen(
    unlocked: Boolean,
    storeName: String,
    dark: Boolean,
    onToggleDark: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGamepad: () -> Unit,
    onOpenNet: () -> Unit,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
) {
    val c = LocalAppColors.current
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        item { PageTitle("حساب کاربری", "وضعیت خرید، تم و تنظیمات برنامه") }

        item {
            SectionTitle("وضعیت خرید")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (unlocked) {
                                        c.good.copy(alpha = 0.16f)
                                    } else {
                                        c.warn.copy(alpha = 0.16f)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Filled.ShoppingCart,
                                contentDescription = null,
                                tint = if (unlocked) c.good else c.warn,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (unlocked) {
                                    "بسته‌ی پریمیوم فعال است"
                                } else {
                                    "بسته‌ی پریمیوم خریداری نشده"
                                },
                                color = c.txt,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(storeName, color = c.sub, fontSize = 11.sp)
                            if (BuildConfig.UNLOCKED_BUILD) {
                                Text(
                                    "نسخهٔ تست شخصی — همهٔ قابلیت‌ها بدون خرید باز است",
                                    color = c.warn,
                                    fontSize = 10.5.sp,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(11.dp))
                    if (unlocked) {
                        Text(
                            "همه‌ی بازی‌های پریمیوم، بازی‌های من، تقلب‌ها و بازی دونفره‌ی شبکه‌ای باز است.",
                            color = c.sub,
                            fontSize = 12.sp,
                        )
                    } else {
                        PrimaryButton("خرید بسته‌ی پریمیوم", filled = true, onClick = onBuy)
                        Spacer(Modifier.height(8.dp))
                        PrimaryButton("بازگردانی خرید قبلی", filled = false, onClick = onRestore)
                    }
                }
            }
        }

        item {
            SectionTitle("تم برنامه")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = null,
                        tint = c.sub,
                        modifier = Modifier.size(19.dp),
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("تم تاریک", color = c.txt, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (dark) "فعال — مشکی و آبی" else "غیرفعال — سفید و آبی",
                            color = c.sub,
                            fontSize = 11.sp,
                        )
                    }
                    Switch(
                        checked = dark,
                        onCheckedChange = onToggleDark,
                        colors =
                            SwitchDefaults.colors(
                                checkedThumbColor = c.accentOn,
                                checkedTrackColor = c.accent,
                            ),
                    )
                }
            }
        }

        item {
            SectionTitle("تنظیمات")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Column {
                    SettingRow(
                        title = "تنظیمات شبیه‌ساز و دسته",
                        subtitle = "صدا، تصویر، لرزش، ذخیره‌ی خودکار و جوی‌استیک",
                        icon = Icons.Filled.Settings,
                        onClick = onOpenSettings,
                    )
                    HorizontalLine()
                    SettingRow(
                        title = "جای دسته و اندازه‌ی دکمه‌ها",
                        subtitle = "جابه‌جایی و تغییر اندازه‌ی دسته‌ی لمسی",
                        icon = Icons.Filled.Star,
                        onClick = onOpenGamepad,
                    )
                    HorizontalLine()
                    SettingRow(
                        title = "اتصال دو گوشی",
                        subtitle = "اتصال به گوشی میزبان روی وای‌فای (میزبانی از صفحه‌ی بازی)",
                        icon = Icons.Filled.Share,
                        onClick = onOpenNet,
                    )
                }
            }
        }

        item {
            SectionTitle("درباره")
            Spacer(Modifier.height(8.dp))
            AppCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    InfoLine("نسخه", "۰.۸.۰")
                    InfoLine("هسته", "Genesis Plus GX")
                    InfoLine("دسته", "۶ دکمه + دی‌پد ۸ جهته / جوی‌استیک")
                    InfoLine("صفحه", "اسپلش تصویری + صدا")
                    InfoLine("پرداخت", "بازار / مایکت")
                    InfoLine("مجوز هسته", "غیرتجاری — جزئیات در NOTICE.md")
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SettingRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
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
        Icon(icon, contentDescription = null, tint = c.sub, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = c.txt, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.sub, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun HorizontalLine() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .height(1.dp)
            .background(LocalAppColors.current.line),
    )
}

@Composable
private fun InfoLine(
    key: String,
    value: String,
) {
    val c = LocalAppColors.current
    Row {
        Text(key, color = c.sub, fontSize = 12.sp, modifier = Modifier.width(74.dp))
        Text(value, color = c.txt, fontSize = 12.sp)
    }
}

// ===================== صفحه‌ی قفل با پس‌زمینه‌ی بلور =====================

@Composable
private fun LockedCatalogScreen(
    title: String,
    subtitle: String,
    benefits: List<String>,
    seedGames: List<Game>,
    storeName: String,
    onBuy: () -> Unit,
    onRestore: () -> Unit,
) {
    val c = LocalAppColors.current
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 138.dp),
            modifier = Modifier.fillMaxSize().alpha(0.55f).blur(18.dp),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            userScrollEnabled = false,
        ) {
            items(seedGames, key = { it.id }) { game ->
                GameCard(game = game, locked = true) {}
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            c.bg.copy(alpha = 0.55f),
                            c.bg.copy(alpha = 0.92f),
                            c.bg,
                        ),
                    ),
                ),
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            item {
                Box(
                    Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.accentSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    title,
                    color = c.txt,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    subtitle,
                    color = c.sub,
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(18.dp))
                AppCard(Modifier.widthIn(max = 430.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        benefits.forEach { benefit ->
                            Row(
                                Modifier.padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(c.good),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(benefit, color = c.txt, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        PrimaryButton("خرید بسته‌ی پریمیوم", filled = true, onClick = onBuy)
                        Spacer(Modifier.height(7.dp))
                        Text(
                            "پرداخت امن از $storeName · خرید یک‌باره و دائمی",
                            color = c.sub,
                            fontSize = 10.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(5.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onRestore)
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("قبلاً خریده‌ام — بازیابی خرید", color = c.accent, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

// ===================== دیالوگ جزئیات بازی =====================

@Composable
fun GameDetailContent(
    game: Game,
    unlocked: Boolean,
    hasRom: Boolean,
    onSingle: () -> Unit,
    onHotSeat: () -> Unit,
    onHostNet: () -> Unit,
    onAddRom: () -> Unit,
    onCheats: () -> Unit,
    onSecrets: () -> Unit,
    onBuy: () -> Unit,
) {
    val c = LocalAppColors.current
    var twoPlayer by remember(game.id) { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(width = 72.dp, height = 86.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.cardAlt),
            ) {
                CoverImage(
                    path = game.coverAsset,
                    contentDescription = game.title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(game.title, color = c.txt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (game.premium) Pill("پریمیوم", c.warn)
                    if (game.supportsTwoPlayer) Pill("۲ نفره", c.second)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        !hasRom -> "فایل ROM این بازی هنوز اضافه نشده است."
                        game.supportsTwoPlayer -> "حالت بازی را انتخاب کن."
                        else -> "آماده‌ی اجرا"
                    },
                    color = if (hasRom) c.sub else c.warn,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        if (game.premium && !unlocked) {
            Text(
                "این بازی بخشی از بسته‌ی پریمیوم است. با یک خرید، همه‌ی بازی‌های پریمیوم و امکانات دونفره باز می‌شوند.",
                color = c.sub,
                fontSize = 12.sp,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton("باز کردن با خرید پریمیوم", filled = true, onClick = onBuy)
        } else {
            if (!hasRom) {
                Text(
                    "برای شروع، فایل ROM قانونی خودت را از حافظه‌ی دستگاه اضافه کن. " +
                        "فایل بازی همراه برنامه توزیع نمی‌شود.",
                    color = c.sub,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton(
                    "افزودن فایل بازی از دستگاه",
                    icon = Icons.Filled.Add,
                    filled = true,
                    onClick = onAddRom,
                )
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    "شروع بازی (بدون فایل)",
                    filled = false,
                    enabled = false,
                    onClick = {},
                )
            } else {
                if (game.supportsTwoPlayer) {
                    SegChips(
                        "۱ نفر",
                        "۲ نفر روی این گوشی",
                        twoPlayer,
                        { twoPlayer = it },
                        Modifier.fillMaxWidth(),
                    )
                    if (twoPlayer && !unlocked) {
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "بازی دونفره بخشی از بسته‌ی پریمیوم است؛ با خرید باز می‌شود.",
                            color = c.warn,
                            fontSize = 10.5.sp,
                            lineHeight = 15.sp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                PrimaryButton(
                    when {
                        twoPlayer && !unlocked -> "شروع دونفره · خرید پریمیوم"
                        twoPlayer -> "شروع دونفره"
                        else -> "شروع بازی"
                    },
                    filled = true,
                    enabled = true,
                    onClick = {
                        when {
                            !twoPlayer -> onSingle()
                            unlocked -> onHotSeat()
                            else -> onBuy()
                        }
                    },
                )
            }
            if (game.supportsTwoPlayer && hasRom) {
                Spacer(Modifier.height(8.dp))
                PrimaryButton(
                    if (unlocked) "میزبانی بازی با دو گوشی" else "میزبانی دو گوشی · پریمیوم",
                    icon = Icons.Filled.Share,
                    filled = false,
                    onClick = if (unlocked) onHostNet else onBuy,
                )
            }
        }

        if ((!game.premium || unlocked) &&
            (game.cheatAsset != null || game.secretsAsset != null)
        ) {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game.cheatAsset != null) {
                    SmallAction("تقلب‌ها", c.cardAlt, c.txt) { onCheats() }
                }
                if (game.secretsAsset != null) {
                    SmallAction("رازها و راهنما", c.cardAlt, c.txt) { onSecrets() }
                }
            }
        }
    }
}
