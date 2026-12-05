package ir.segasim.emu

import ir.segasim.catalog.PlayerMode
import ir.segasim.net.NetSync

/**
 * The emulator engine: owns the core thread, paces frames at the core's
 * FPS (~59.92 NTSC / 50.0 PAL), feeds the audio ring to AudioTrack and
 * routes input by [PlayerMode]:
 *
 *  - Single  : pad0 = local input (merged with netplay peer if present).
 *  - HotSeat : pad0 = player-1 touch pad, pad1 = player-2 touch pad,
 *              both on the same device. No game code is duplicated —
 *              only which pad the bits are written to changes.
 *
 * Video: RGB565 frames exposed via [lastFrame]/[lastWidth]/[lastHeight].
 * Audio: s16 stereo @44100 drained from the native ring on the audio thread.
 *
 * Save state / reset / pause must never race the core thread, so every
 * native call that mutates the machine goes through [coreLock].
 */
class EmulatorEngine(
    private val net: NetSync? = null,
    private val mode: PlayerMode = PlayerMode.Single,
    private val listener: Listener? = null,
) {
    interface Listener {
        fun onFrameReady(
            width: Int,
            height: Int,
        )

        fun onDesync(frame: Long)
    }

    @Volatile var running = false
        private set

    /** وقتی true باشد حلقه فریم نمی‌سازد (منو/ویرایش دسته). */
    @Volatile var paused = false

    /** صدای هسته خوانده و دور ریخته می‌شود؛ برای قطع صدا بدون توقف بازی. */
    @Volatile var muted = false

    /** آخرین فریم RGB565 (آرایه مشترک؛ UI آن را در بیت‌مپ کپی می‌کند) */
    @Volatile var lastFrame: ShortArray? = null
        private set

    @Volatile var lastWidth = 0
        private set

    @Volatile var lastHeight = 0
        private set

    /** Input bitfield per pad: [0] = بازیکن ۱، [1] = بازیکن ۲ */
    @Volatile var padBits = intArrayOf(0, 0)

    private val coreLock = Any()
    private var coreThread: Thread? = null
    private var frameCounter = 0L
    private var lastHash = 0L
    private val frame = ShortArray(720 * 576)
    private val audioBuf = ShortArray(2048 * 2)

    companion object {
        const val DESYNC_CHECK_INTERVAL = 600L
    }

    /** Loads a ROM. `dir` is used by the core as system/save directory. */
    fun loadRom(
        rom: ByteArray,
        dir: String,
    ): Boolean = EmulatorCore.nativeLoadRom(rom, dir)

    @Synchronized
    fun start() {
        if (running) return
        running = true
        val thread =
            Thread({
                val frameNanos = (1000.0 / 59.92 * 1_000_000).toLong() // NTSC MD
                var next = System.nanoTime()
                while (running) {
                    if (paused) {
                        Thread.sleep(16)
                        next = System.nanoTime()
                        continue
                    }
                    step()
                    next += frameNanos
                    val now = System.nanoTime()
                    if (next > now) {
                        Thread.sleep((next - now) / 1_000_000)
                    } else {
                        next = now // عقب‌افتادگی: بدون بدهی خواب ادامه بده
                    }
                }
            }, "emu-core")
        coreThread = thread
        thread.start()
    }

    fun stop() {
        running = false
        val thread = coreThread
        coreThread = null
        thread?.let { runCatching { it.join(500) } }
    }

    private fun step() {
        var frames = 0
        var width = 0
        var height = 0
        var desyncAt = -1L

        synchronized(coreLock) {
            frameCounter++

            // --- مسیریابی ورودی بر اساس حالت بازی ------------------------------
            when (mode) {
                PlayerMode.Single -> {
                    var pad0 = padBits[0]
                    net?.tick(frameCounter, pad0)?.let { remote ->
                        if (remote != 0) pad0 = pad0 or remote
                    }
                    EmulatorCore.nativeSetInput(0, pad0)
                    EmulatorCore.nativeSetInput(1, 0)
                }

                PlayerMode.HotSeat -> {
                    // هر دو پد فعال‌اند؛ UI تعیین می‌کند کدام لمس کدام بازیکن است
                    EmulatorCore.nativeSetInput(0, padBits[0])
                    EmulatorCore.nativeSetInput(1, padBits[1])
                }
            }

            // --- شبیه‌سازی یک فریم ----------------------------------------------
            EmulatorCore.nativeRunFrame()

            // --- تحویل فریم به UI ------------------------------------------------
            val n = EmulatorCore.nativeReadFrame(frame, frame.size)
            if (n > 0) {
                width = EmulatorCore.nativeGetWidth()
                height = EmulatorCore.nativeGetHeight()
                lastWidth = width
                lastHeight = height
                lastFrame = frame
                frames = n
            }

            // --- تشخیص دیسنک (فقط نت‌پلی) ----------------------------------------
            if (net != null && frameCounter % DESYNC_CHECK_INTERVAL == 0L) {
                val size = EmulatorCore.nativeSerializeSize()
                if (size > 0) {
                    val state = ByteArray(size)
                    if (EmulatorCore.nativeSaveState(state)) {
                        var hash = 1125899906842597L
                        for (i in state.indices step 97) hash = hash * 31 + state[i]
                        if (lastHash != 0L && hash != lastHash) desyncAt = frameCounter
                        lastHash = hash
                    }
                }
            }
        }

        if (frames > 0) listener?.onFrameReady(width, height)
        if (desyncAt > 0) listener?.onDesync(desyncAt)
    }

    /** Called from the AudioTrack write loop on the audio thread. */
    fun drainAudio(): ShortArray {
        val n = EmulatorCore.nativeReadAudio(audioBuf, 2048)
        if (n <= 0 || muted) return ShortArray(0)
        return audioBuf.copyOf(n * 2)
    }

    /** یک عکس کامل از وضعیت هسته؛ برای Save State. */
    fun saveState(): ByteArray? =
        synchronized(coreLock) {
            val size = EmulatorCore.nativeSerializeSize()
            if (size <= 0) return@synchronized null
            val state = ByteArray(size)
            if (EmulatorCore.nativeSaveState(state)) state else null
        }

    /** بارگذاری Save State؛ باید قبل از start() یا وقتی paused است صدا زده شود. */
    fun loadState(state: ByteArray): Boolean =
        synchronized(coreLock) {
            if (state.isEmpty()) return@synchronized false
            val ok = EmulatorCore.nativeLoadState(state)
            if (ok) {
                frameCounter = 0
                lastHash = 0
            }
            ok
        }

    /**
     * عکس فوری از SRAM باتری‌خور. ممکن است null باشد اگر بازی SRAM نداشته
     * باشد یا هنوز چیزی در آن نوشته نشده باشد.
     */
    fun readSram(): ByteArray? =
        synchronized(coreLock) {
            val size = EmulatorCore.nativeSramSize()
            if (size <= 0) return@synchronized null
            val data = ByteArray(size)
            if (EmulatorCore.nativeSramRead(data) <= 0) null else data
        }

    /** SRAM ذخیره‌شده را داخل هسته می‌نویسد؛ فقط بعد از loadRom و قبل از اجرا. */
    fun writeSram(data: ByteArray): Boolean =
        synchronized(coreLock) {
            data.isNotEmpty() && EmulatorCore.nativeSramWrite(data)
        }

    fun reset() {
        synchronized(coreLock) {
            EmulatorCore.nativeReset()
            frameCounter = 0
            lastHash = 0
        }
    }
}
