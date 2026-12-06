package ir.segasim.net

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** نتیجه‌ی آماده‌سازی: هر دو طرف باید با همین ROM و همین تنظیم شروع کنند. */
data class NetSessionInfo(
    val rom: ByteArray,
    val title: String,
    val catalogId: String?,
    val delayFrames: Int,
)

/**
 * نت‌پلی LAN برای دو گوشی — قفل‌گام با تأخیر ورودی.
 *
 * چرا تأخیر؟ هر طرف ورودی فریم F را برای طرف مقابل می‌فرستد، اما فریم F
 * را فقط وقتی شبیه‌سازی می‌کند که ورودی هر دو بازیکن برای فریم F-D رسیده
 * باشد. D از روی RTT انتخاب می‌شود (پیش‌فرض ۳ فریم ≈ ۵۰ms). به این ترتیب
 * هر دو دستگاه دقیقاً همان ترتیب ورودی را می‌بینند و از هم جدا نمی‌شوند.
 *
 * میزبان فایل ROM و عنوان بازی را در آغاز برای مهمان می‌فرستد؛ مهمان
 * لازم نیست همان ROM را از قبل داشته باشد. هیچ داده‌ای از این کلاس به
 * اینترنت نمی‌رود؛ فقط یک سوکت TCP روی شبکه‌ی محلی.
 */
class NetSync(
    private val isHost: Boolean,
    private val host: String? = null,
    private val port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_PORT = 24879
        private const val MAGIC = 0x53474E31 // "SGN1"
        private const val VERSION = 1
        private const val DEFAULT_DELAY = 3
        private const val MAX_ROM = 64 * 1024 * 1024

        /** اگر ورودی طرف مقابل این مدت نرسد، اتصال مرده تلقی می‌شود. */
        private const val STALL_TIMEOUT_MS = 15_000L
    }

    @Volatile var delayFrames: Int = DEFAULT_DELAY
        private set

    @Volatile var connected: Boolean = false
        private set

    @Volatile var lastError: String? = null
        private set

    @Volatile var remoteStalled: Boolean = false
        private set

    @Volatile var peerLabel: String = ""
        private set

    private var socket: Socket? = null
    private var server: ServerSocket? = null
    private var input: DataInputStream? = null
    private var output: DataOutputStream? = null
    private val sendLock = Any()
    private val running = AtomicBoolean(false)
    private val remoteInputs = ConcurrentHashMap<Int, Int>()
    private val localHistory = IntArray(256)
    private var reader: Thread? = null

    @Volatile private var cancelled = false

    /** میزبان منتظر می‌ماند؛ مهمان به IP وصل می‌شود. */
    fun connect(timeoutMs: Int = 60_000): Boolean {
        lastError = null
        cancelled = false
        return try {
            val s =
                if (isHost) {
                    val srv = ServerSocket()
                    srv.reuseAddress = true
                    srv.bind(InetSocketAddress(port))
                    srv.soTimeout = 1_000
                    server = srv
                    val deadline = System.currentTimeMillis() + timeoutMs
                    var accepted: Socket? = null
                    while (accepted == null && !cancelled && System.currentTimeMillis() < deadline) {
                        try {
                            accepted = srv.accept()
                        } catch (_: SocketTimeoutException) {
                            // برای بررسی cancelled و مهلت، هر ثانیه برگرد
                        }
                    }
                    srv.close()
                    server = null
                    accepted ?: throw IllegalStateException(
                        if (cancelled) "لغو شد" else "مهلت انتظار مهمان تمام شد",
                    )
                } else {
                    val s = Socket()
                    s.tcpNoDelay = true
                    s.connect(InetSocketAddress(host, port), timeoutMs.coerceAtMost(20_000))
                    s
                }

            s.tcpNoDelay = true
            s.keepAlive = true
            socket = s
            peerLabel = s.inetAddress?.hostAddress ?: ""
            input = DataInputStream(BufferedInputStream(s.getInputStream(), 64 * 1024))
            output = DataOutputStream(BufferedOutputStream(s.getOutputStream(), 64 * 1024))
            connected = true
            true
        } catch (e: Exception) {
            lastError = friendlyError(e)
            closeQuietly()
            false
        }
    }

    /**
     * تبادل هویت و ROM. میزبان [localRom] را می‌فرستد؛ مهمان آن را
     * دریافت می‌کند. خروجی برای هر دو طرف یکسان است.
     */
    fun prepare(
        localRom: ByteArray?,
        title: String?,
        catalogId: String?,
    ): NetSessionInfo? {
        val out = output ?: return fail("اتصال برقرار نشده است")
        val inp = input ?: return fail("اتصال برقرار نشده است")
        return try {
            synchronized(sendLock) {
                out.writeInt(MAGIC)
                out.writeInt(VERSION)
                out.writeBoolean(isHost)
                out.flush()
            }
            val magic = inp.readInt()
            val version = inp.readInt()
            val peerHost = inp.readBoolean()
            if (magic != MAGIC || version != VERSION) return fail("نسخه‌ی برنامه هماهنگ نیست")
            if (peerHost == isHost) return fail("نقش دو دستگاه هماهنگ نیست")

            if (isHost) {
                val rom = localRom ?: return fail("ROM میزبان در دسترس نیست")
                val safeTitle = title?.takeIf { it.isNotBlank() } ?: "بازی دو نفره"
                val safeId = catalogId.orEmpty()
                synchronized(sendLock) {
                    out.writeInt(DEFAULT_DELAY)
                    out.writeUTF(safeTitle.take(120))
                    out.writeUTF(safeId.take(120))
                    out.writeInt(rom.size)
                    out.write(rom)
                    out.flush()
                }
                val ack = inp.readInt()
                if (ack != MAGIC) return fail("مهمان فایل بازی را دریافت نکرد")
                delayFrames = DEFAULT_DELAY
                NetSessionInfo(rom, safeTitle, safeId.takeIf { it.isNotBlank() }, delayFrames)
            } else {
                delayFrames = inp.readInt().coerceIn(1, 8)
                val remoteTitle = inp.readUTF()
                val remoteId = inp.readUTF()
                val size = inp.readInt()
                if (size <= 0 || size > MAX_ROM) return fail("حجم فایل بازی نامعتبر است")
                val rom = ByteArray(size)
                inp.readFully(rom)
                synchronized(sendLock) {
                    out.writeInt(MAGIC)
                    out.flush()
                }
                NetSessionInfo(rom, remoteTitle, remoteId.takeIf { it.isNotBlank() }, delayFrames)
            }
        } catch (e: Exception) {
            fail(friendlyError(e))
        }
    }

    /** پس از prepare صدا زده می‌شود؛ رشته‌ی خواندن ورودی مقصد را شروع می‌کند. */
    fun start() {
        if (running.getAndSet(true)) return
        val inp = input ?: return
        reader =
            Thread({
                try {
                    while (running.get() && !cancelled) {
                        val frame = inp.readInt()
                        val bits = inp.readUnsignedShort()
                        if (frame >= 0) {
                            remoteInputs[frame] = bits
                            if (frame and 0x3FF == 0) {
                                val cutoff = frame - 2048
                                remoteInputs.keys.toList().forEach { key ->
                                    if (key < cutoff) remoteInputs.remove(key)
                                }
                            }
                        }
                    }
                } catch (_: EOFException) {
                    if (running.get()) lastError = "طرف مقابل اتصال را بست"
                } catch (_: Exception) {
                    if (running.get()) lastError = "اتصال شبکه قطع شد"
                } finally {
                    connected = false
                    running.set(false)
                }
            }, "net-reader").apply {
                isDaemon = true
                start()
            }
    }

    /**
     * یک فریم ورودی. باید فقط از رشته‌ی هسته صدا زده شود.
     * خروجی: (ورودی بازیکن ۱، ورودی بازیکن ۲)
     */
    fun frameInputs(
        frame: Long,
        localBits: Int,
    ): Pair<Int, Int> {
        val f = (frame - 1L).toInt().coerceAtLeast(0)
        localHistory[f and 0xFF] = localBits
        sendFrame(f, localBits)

        val delayed = f - delayFrames
        if (delayed < 0) return 0 to 0

        val remote = awaitRemote(delayed)
        val localDelayed = localHistory[delayed and 0xFF]
        return if (isHost) {
            localDelayed to remote
        } else {
            remote to localDelayed
        }
    }

    fun isConnected(): Boolean = connected && socket?.isConnected == true

    fun cancel() {
        cancelled = true
        closeQuietly()
    }

    fun disconnect() = cancel()

    // ----------------- internals -----------------------------------------

    private fun sendFrame(
        frame: Int,
        bits: Int,
    ) {
        val out = output ?: return
        try {
            synchronized(sendLock) {
                out.writeInt(frame)
                out.writeShort(bits)
                out.flush()
            }
        } catch (e: Exception) {
            lastError = "ارسال ورودی ناموفق بود"
            connected = false
        }
    }

    /**
     * تا رسیدن ورودی فریم موردنظر صبر می‌کند. اگر اتصال قطع شود یا
     * ۱۵ ثانیه هیچ ورودی نرسد (طرف مقابل بسته/فریز شده)، صفر برمی‌گردد
     * و اتصال بسته می‌شود تا بازی به‌جای قفل‌شدن بی‌پایان ادامه دهد.
     */
    private fun awaitRemote(frame: Int): Int {
        val started = System.nanoTime()
        while (true) {
            remoteInputs.remove(frame)?.let { return it }
            if (!connected || !running.get()) {
                remoteStalled = true
                return 0
            }
            val waitedMs = (System.nanoTime() - started) / 1_000_000L
            if (waitedMs >= STALL_TIMEOUT_MS) {
                lastError = "ارتباط با طرف مقابل قطع شد"
                remoteStalled = true
                closeQuietly()
                return 0
            }
            try {
                Thread.sleep(1)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                remoteStalled = true
                return 0
            }
        }
    }

    private fun closeQuietly() {
        connected = false
        running.set(false)
        try {
            server?.close()
        } catch (_: Exception) {
        }
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        server = null
        socket = null
        input = null
        output = null
    }

    private fun fail(message: String): NetSessionInfo? {
        lastError = message
        closeQuietly()
        return null
    }

    private fun friendlyError(e: Exception): String =
        when (e) {
            is java.net.ConnectException -> "اتصال به میزبان برقرار نشد — IP و وای‌فای را بررسی کن"
            is java.net.SocketTimeoutException -> "مهلت اتصال تمام شد"
            is java.net.UnknownHostException -> "آدرس میزبان پیدا نشد"
            else -> e.message ?: "خطای شبکه"
        }
}
