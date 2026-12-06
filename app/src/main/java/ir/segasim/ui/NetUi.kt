package ir.segasim.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ir.segasim.catalog.Game
import ir.segasim.net.NetSessionInfo
import ir.segasim.net.NetSync
import ir.segasim.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.NetworkInterface

/**
 * دیالوگ اتصال دو گوشی روی وای‌فای محلی.
 *
 * میزبان: فایل ROM خودش را می‌فرستد و منتظر مهمان می‌ماند.
 * مهمان: فقط IP میزبان را وارد می‌کند؛ عنوان و فایل بازی را خودکار
 * دریافت می‌کند، پس لازم نیست همان ROM را از قبل داشته باشد.
 *
 * هیچ داده‌ای از اینترنت رد و بدل نمی‌شود؛ فقط یک سوکت TCP در شبکه‌ی
 * محلی روی پورت ۲۴۸۷۹.
 */
@Composable
fun NetPlayDialog(
    isHost: Boolean,
    game: Game?,
    rom: ByteArray?,
    onReady: (NetSessionInfo, NetSync) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = LocalAppColors.current
    val scope = rememberCoroutineScope()
    val addresses = remember { localIpv4Addresses() }
    var ip by remember { mutableStateOf("192.168.1.100") }
    var sync by remember { mutableStateOf<NetSync?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (isHost) "در انتظار مهمان…" else "") }
    var error by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }

    fun connect() {
        if (busy) return
        if (!isHost && ip.isBlank()) {
            error = "IP میزبان را وارد کن"
            return
        }
        busy = true
        error = null
        status =
            if (isHost) {
                "در انتظار مهمان… IP بالا را روی گوشی دوم وارد کن"
            } else {
                "در حال اتصال به ${ip.trim()}…"
            }
        scope.launch {
            val session = NetSync(isHost = isHost, host = if (isHost) null else ip.trim())
            sync = session
            val connected = withContext(Dispatchers.IO) { session.connect() }
            if (!connected) {
                error = session.lastError ?: "اتصال برقرار نشد"
                busy = false
                return@launch
            }
            status = if (isHost) "در حال ارسال بازی به مهمان…" else "در حال دریافت بازی…"
            val info =
                withContext(Dispatchers.IO) {
                    session.prepare(
                        localRom = if (isHost) rom else null,
                        title = game?.title,
                        catalogId = game?.id,
                    )
                }
            if (info == null) {
                error = session.lastError ?: "تبادل اطلاعات بازی ناموفق بود"
                session.cancel()
                busy = false
                return@launch
            }
            session.start()
            done = true
            busy = false
            onReady(info, session)
        }
    }

    LaunchedEffect(isHost) {
        if (isHost) connect()
    }

    fun dismiss() {
        if (done) return
        sync?.cancel()
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = { dismiss() },
        containerColor = c.card,
        title = {
            Text(
                if (isHost) "میزبانی بازی دونفره" else "اتصال به میزبان",
                color = c.txt,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                Text(
                    if (isHost) {
                        "گوشی مهمان باید روی همین وای‌فای باشد و این IP را وارد کند. " +
                            "پس از اتصال، فایل بازی برای او فرستاده می‌شود."
                    } else {
                        "IP گوشی میزبان را وارد کن. هر دو گوشی باید روی یک وای‌فای باشند. " +
                            "فایل و عنوان بازی خودکار از میزبان دریافت می‌شود."
                    },
                    color = c.sub,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                )

                if (isHost) {
                    Spacer(Modifier.height(10.dp))
                    if (addresses.isEmpty()) {
                        Text("IP محلی پیدا نشد — وای‌فای را بررسی کن.", color = c.warn, fontSize = 11.5.sp)
                    } else {
                        addresses.forEach { address ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    address,
                                    color = c.second,
                                    fontSize = 14.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("پورت ۲۴۸۷۹", color = c.sub, fontSize = 10.sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                } else {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        label = { Text("IP میزبان") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = c.accent,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(status, color = c.sub, fontSize = 11.5.sp)
                }

                error?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(message, color = ColorError, fontSize = 11.5.sp)
                }
            }
        },
        confirmButton = {
            if (!isHost) {
                TextButton(onClick = { connect() }, enabled = !busy) {
                    Text("اتصال", color = if (busy) c.sub else c.accent)
                }
            } else if (!busy && error != null) {
                TextButton(onClick = { connect() }) {
                    Text("تلاش دوباره", color = c.accent)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { dismiss() }) {
                Text("لغو", color = c.sub)
            }
        },
    )
}

private val ColorError =
    androidx.compose.ui.graphics
        .Color(0xFFFF6B6B)

/** IPهای IPv4 محلی (وای‌فای/هات‌اسپات) برای نمایش به گوشی مهمان. */
fun localIpv4Addresses(): List<String> =
    try {
        NetworkInterface
            .getNetworkInterfaces()
            .toList()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress && it.isSiteLocalAddress }
            .mapNotNull { it.hostAddress }
            .filter { it.isNotBlank() }
            .distinct()
    } catch (_: Exception) {
        emptyList()
    }
