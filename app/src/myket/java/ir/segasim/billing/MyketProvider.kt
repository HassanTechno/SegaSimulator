package ir.segasim.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import ir.myket.billingclient.IabHelper
import ir.myket.billingclient.util.IabResult
import ir.myket.billingclient.util.Inventory
import ir.myket.billingclient.util.Purchase
import ir.segasim.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * مایکت — Myket In-App Billing — با myket-billing-client 1.19
 *
 * مستند رسمی: https://myket.ir/kb/en/pages/adding-in-app-purchase-in-java-2/
 * سورس SDK:   https://github.com/myketstore/myket-billing-client
 *
 * پیش‌نیازهای پنل مایکت (یک‌بار قبل از انتشار):
 *  1. اپ را در پنل توسعه‌دهندگان مایکت ثبت کنید.
 *  2. محصول «PremiumSegaGame» را با نوع غیرمصرفی تعریف کنید.
 *  3. کلید عمومی RSA پنل را در local.properties (خارج از git) با کلید
 *     myket.rsa.key بنویسید — بدون آن صحت‌سنجی امضای رسیدها شکست می‌خورد
 *     و restore پیدا نمی‌شود.
 *
 * API واقعی SDK (تأییدشده از سورس رسمی):
 *  - IabHelper(context, base64PublicKey)           → ir.myket.billingclient
 *  - startSetup(OnIabSetupFinishedListener)
 *  - queryInventoryAsync(boolean, List<String>, QueryInventoryFinishedListener)
 *  - launchPurchaseFlow(Activity, String, OnIabPurchaseFinishedListener, String?)
 *  - Inventory.getPurchase(sku): Purchase?          |   IabResult.isSuccess
 *
 * نکته: اندروید ۱۱ به بعد برای دیدن مایکت باید پکیج آن در <queries> باشد؛
 * manifest کتابخانه با manifestPlaceholders پر می‌شود (ببینید build.gradle.kts).
 */
class MyketProvider(
    private val context: Context,
    private val sku: String,
) : BillingProvider {
    override val displayName: String = "مایکت"

    /** کلید عمومی RSA که Gradle از local.properties در منابع تزریق کرده است. */
    private val rsaKey: String = context.getString(R.string.myket_rsa_key).trim()

    private val rsaConfigured: Boolean =
        rsaKey.isNotBlank() && !rsaKey.startsWith("PASTE_")

    init {
        if (!rsaConfigured) {
            Log.w(TAG, "مایکت: کلید RSA تنظیم نشده — خرید/بازیابی تأیید نمی‌شود")
        }
    }

    @Volatile private var helper: IabHelper? = null

    @Volatile private var onPurchased: (() -> Unit)? = null

    @Volatile private var onPurchaseError: ((String) -> Unit)? = null

    override fun setOnPurchasedListener(listener: (() -> Unit)?) {
        onPurchased = listener
    }

    override fun setOnPurchaseErrorListener(listener: ((String) -> Unit)?) {
        onPurchaseError = listener
    }

    override fun isAvailable(): Boolean = isAppInstalled(context, MYKET_PKG)

    override fun connect(): Boolean {
        if (!isAvailable()) {
            onPurchaseError?.invoke("مایکت روی این گوشی نصب نیست")
            return false
        }
        if (!rsaConfigured) {
            onPurchaseError?.invoke(
                "کلید RSA مایکت تنظیم نشده است؛ myket.rsa.key را در local.properties بگذارید",
            )
            return false
        }
        if (helper != null) return true
        synchronized(this) {
            if (helper != null) return true
            return try {
                val h = IabHelper(context, rsaKey)
                val latch = CountDownLatch(1)
                var ok = false
                h.startSetup { result: IabResult ->
                    ok = result.isSuccess
                    if (!ok) Log.w(TAG, "مایکت: setup ناموفق — ${result.message}")
                    latch.countDown()
                }
                latch.await(15, TimeUnit.SECONDS)
                if (ok) {
                    helper = h
                    Log.d(TAG, "مایکت: اتصال موفق")
                } else {
                    h.dispose()
                }
                ok
            } catch (e: Throwable) {
                Log.w(TAG, "مایکت: خطای اتصال — ${e.javaClass.simpleName}: ${e.message}")
                false
            }
        }
    }

    override suspend fun queryOwnedSkus(): Set<String> =
        withContext(Dispatchers.IO) {
            val h = helper ?: return@withContext emptySet()
            val latch = CountDownLatch(1)
            var owned = false
            try {
                h.queryInventoryAsync(false, listOf(sku)) { result: IabResult, inv: Inventory? ->
                    val purchase = inv?.getPurchase(sku)
                    // 0 = purchased؛ رسید refunded/canceled نباید قفل را باز کند.
                    if (result.isSuccess && purchase != null && purchase.purchaseState == 0) {
                        owned = true
                        Log.d(TAG, "مایکت: خرید قبلی یافت شد")
                    } else if (!result.isSuccess) {
                        Log.w(TAG, "مایکت: query ناموفق — ${result.message}")
                    }
                    latch.countDown()
                }
                latch.await(10, TimeUnit.SECONDS)
            } catch (e: Throwable) {
                Log.w(TAG, "مایکت: queryOwnedSkus استثنا — ${e.message}")
            }
            if (owned) setOf(sku) else emptySet()
        }

    override fun launchPurchase(
        activity: Activity,
        sku: String,
    ): Boolean {
        val h = helper ?: return false
        return try {
            h.launchPurchaseFlow(
                activity,
                sku,
                object : IabHelper.OnIabPurchaseFinishedListener {
                    override fun onIabPurchaseFinished(
                        result: IabResult,
                        info: Purchase?,
                    ) {
                        if (result.response == IabHelper.BILLING_RESPONSE_RESULT_ITEM_ALREADY_OWNED) {
                            // محصول غیرمصرفی است؛ «قبلاً خریداری شده» یعنی باید باز شود.
                            Log.d(TAG, "مایکت: محصول قبلاً خریداری شده — باز می‌شود")
                            onPurchased?.invoke()
                        } else if (result.isSuccess) {
                            if (info == null ||
                                info.sku != sku ||
                                info.packageName != context.packageName ||
                                info.purchaseState != 0
                            ) {
                                Log.w(
                                    TAG,
                                    "مایکت: رسید نامعتبر — sku=${info?.sku} pkg=${info?.packageName}",
                                )
                                onPurchaseError?.invoke("رسید خرید با این برنامه هم‌خوانی ندارد")
                            } else {
                                Log.d(TAG, "مایکت: خرید موفق — ${info.sku}")
                                onPurchased?.invoke()
                            }
                        } else {
                            val text =
                                if (result.response == IabHelper.BILLING_RESPONSE_RESULT_USER_CANCELED) {
                                    "خرید لغو شد"
                                } else {
                                    "خطای مایکت (${result.response}): ${result.message}"
                                }
                            Log.w(TAG, "مایکت: خرید ناموفق — $text")
                            onPurchaseError?.invoke(text)
                        }
                    }
                },
                null,
            )
            Log.d(TAG, "مایکت: درخواست خرید $sku ارسال شد")
            true
        } catch (e: Throwable) {
            Log.w(TAG, "مایکت: شروع خرید ناموفق — ${e.message}")
            false
        }
    }

    override fun disconnect() {
        try {
            helper?.dispose()
        } catch (_: Throwable) {
        }
        helper = null
    }

    companion object {
        private const val TAG = "MyketProvider"
        private const val MYKET_PKG = "ir.mservices.market"

        /** آیا فروشگاه روی گوشی نصب است؟ */
        private fun isAppInstalled(
            ctx: Context,
            pkg: String,
        ): Boolean =
            try {
                ctx.packageManager.getPackageInfo(pkg, 0)
                true
            } catch (_: Exception) {
                false
            }
    }
}
