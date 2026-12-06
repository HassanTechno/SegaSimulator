package ir.segasim.billing

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import ir.segasim.BuildConfig
import ir.segasim.catalog.GameRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * یک نقطه‌ی مرکزی برای «آیا کاربر قبلاً خرید کرده؟» که با فروشگاه
 * ایرانی که نصب شده صحبت می‌کند. مسؤولية اصلی:
 *
 *  1) در لحظه‌ی راه‌اندازی اپ، SKUهای غیرمصرفی فعلی را به‌صورت
 *     restore از سرورِ فروشگاه می‌پرسد (نه از کش). به این ترتیب اگر
 *     کاربر اپ را حذف کند و دوباره از همان فروشگاه نصب کند، خرید قبلی
 *     به‌طور خودکار بازمی‌گردد.
 *  2) کش محلی (SharedPreferences) را هم‌زمان با سرور به‌روز می‌کند؛
 *     کش فقط برای cold-start سریع است، ولی حقیقت سرور است.
 *  3) آداپتور باز/بسته رویدادهای خرید را به UI اطلاع می‌دهد تا بدون
 *     نیاز به راه‌اندازی مجدد صفحه قفل باز شود.
 */
class EntitlementRepository(
    private val context: Context,
    private val onEntitlementChanged: (Boolean) -> Unit,
) {
    companion object {
        private const val TAG = "Entitlement"
        private const val PREFS = "entitlements"
        private const val KEY_UNLOCKED = "unlock_all_owned"
        private const val KEY_INSTALLER = "last_installer"
    }

    @Volatile var unlocked: Boolean = false
        private set

    @Volatile private var currentProvider: BillingProvider = OfflineFallback

    /** UI این را تنظیم می‌کند تا خطای دقیق فروشگاه را نشان دهد. */
    var onPurchaseError: ((String) -> Unit)? = null

    /** callbackهای فروشگاه ممکن است از ترد IO بیایند؛ UI باید روی main به‌روز شود. */
    private val mainHandler = Handler(Looper.getMainLooper())

    /**
     * ارائه‌دهنده‌ی پرداخت بر اساس آن‌که اپ از کدام فروشگاه نصب شده.
     * هر بار که اپ راه‌اندازی می‌شود فراخوانی کنید.
     */
    fun selectProvider(): BillingProvider {
        // نسخهٔ شخصی/تست: بدون تماس با فروشگاه، همه‌چیز باز است.
        // این فلگ فقط در build type «unlocked» true می‌شود و هرگز
        // در APK فروشگاه (release) وجود ندارد.
        if (BuildConfig.UNLOCKED_BUILD) {
            currentProvider = UnlockedProvider
            unlocked = true
            notifyEntitlement(true)
            Log.d(TAG, "نسخهٔ تست شخصی — همهٔ قابلیت‌ها بدون خرید باز است")
            return currentProvider
        }

        val p = BillingFactory.fromInstaller(context, GameRegistry.PRODUCT_UNLOCK_ALL)
        currentProvider = p
        // خرید موفق باید همان لحظه قفل را باز کند، نه با ری‌استارت بعدی
        p.setOnPurchasedListener { markUnlocked() }
        p.setOnPurchaseErrorListener { text ->
            mainHandler.post { onPurchaseError?.invoke(text) }
        }
        Log.d(TAG, "ارائه‌دهنده پرداخت: ${p.displayName}")
        // یادآور کش قبلی برای حالت‌هایی که اتصال اولیه شکست می‌خورد
        val cached = prefs().getBoolean(KEY_UNLOCKED, false)
        val persistedInstaller = prefs().getString(KEY_INSTALLER, null)
        if (cached && !unlocked) {
            unlocked = true
            notifyEntitlement(true)
        }
        prefs().edit().putString(KEY_INSTALLER, currentProvider.javaClass.simpleName).apply()
        return p
    }

    /**
     * عملیات restore سروری. در UI به‌صورت یک «پرده‌ی صبر کن» کوتاه نشان
     * می‌دهیم تا در شبکه‌های ضعیف تجربه‌ی بد پیش نیاید.
     */
    suspend fun refreshFromStore(): Boolean =
        withContext(Dispatchers.IO) {
            if (BuildConfig.UNLOCKED_BUILD) {
                if (!unlocked) {
                    unlocked = true
                    withContext(Dispatchers.Main) { notifyEntitlement(true) }
                }
                return@withContext true
            }
            val p = currentProvider
            if (!p.isAvailable() || !p.connect()) return@withContext false
            val owned = p.queryOwnedSkus()
            val ownsUnlock = owned.contains(GameRegistry.PRODUCT_UNLOCK_ALL)
            if (ownsUnlock != unlocked) {
                unlocked = ownsUnlock
                prefs().edit().putBoolean(KEY_UNLOCKED, ownsUnlock).apply()
                withContext(Dispatchers.Main) { notifyEntitlement(ownsUnlock) }
                Log.d(TAG, "restore: ${if (ownsUnlock) "خرید قبلی پیدا شد" else "خریدی نیست"}")
            }
            ownsUnlock
        }

    fun launchPurchase(activity: Activity): Boolean =
        if (BuildConfig.UNLOCKED_BUILD) {
            true
        } else {
            currentProvider.launchPurchase(activity, GameRegistry.PRODUCT_UNLOCK_ALL)
        }

    fun providerDisplayName(): String = currentProvider.displayName

    fun disconnect() {
        currentProvider.disconnect()
    }

    // ------------------ helpers -------------------------------------------

    /** بعد از تأیید خرید توسط فروشگاه؛ کش و UI هم‌زمان به‌روز می‌شوند. */
    private fun markUnlocked() {
        if (unlocked) return
        unlocked = true
        prefs().edit().putBoolean(KEY_UNLOCKED, true).apply()
        notifyEntitlement(true)
        Log.d(TAG, "خرید تأیید شد — پریمیوم باز شد")
    }

    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** callbackهای فروشگاه ممکن است روی ترد اصلی نباشند؛ Compose باید روی main به‌روز شود. */
    private fun notifyEntitlement(value: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onEntitlementChanged(value)
        } else {
            mainHandler.post { onEntitlementChanged(value) }
        }
    }

    /**
     * ارائه‌دهندهٔ ساختگی نسخهٔ تست شخصی. هیچ اتصالی به فروشگاه ندارد و
     * فقط برای بازکردن قفل‌ها در APK جداگانهٔ «unlocked» استفاده می‌شود.
     */
    private object UnlockedProvider : BillingProvider {
        override val displayName = "نسخهٔ تست — بدون فروشگاه"

        override fun isAvailable() = true

        override fun connect() = true

        override suspend fun queryOwnedSkus(): Set<String> = setOf(GameRegistry.PRODUCT_UNLOCK_ALL)

        override fun launchPurchase(
            activity: Activity,
            sku: String,
        ) = true

        override fun disconnect() = Unit
    }

    /** برای زمانی که تا هنوز انتخاب ارائه‌دهنده تکمیل نشده (مثلاً شروع خیلی زود). */
    private object OfflineFallback : BillingProvider {
        override val displayName = "در حال شناسایی فروشگاه…"

        override fun isAvailable() = false

        override fun connect() = false

        override suspend fun queryOwnedSkus(): Set<String> = emptySet()

        override fun launchPurchase(
            activity: Activity,
            sku: String,
        ) = false

        override fun disconnect() = Unit
    }
}
