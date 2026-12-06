package ir.segasim.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.activity.ComponentActivity
import ir.cafebazaar.poolakey.Connection
import ir.cafebazaar.poolakey.Payment
import ir.cafebazaar.poolakey.config.PaymentConfiguration
import ir.cafebazaar.poolakey.config.SecurityCheck
import ir.cafebazaar.poolakey.entity.PurchaseInfo
import ir.cafebazaar.poolakey.entity.PurchaseState
import ir.cafebazaar.poolakey.request.PurchaseRequest
import ir.segasim.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

/**
 * بازار — Cafe Bazaar In-App Billing — با Poolakey 2.2.0
 *
 * مستند رسمی: https://github.com/cafebazaar/Poolakey
 * راهنمای پنل:  https://developers.cafebazaar.ir/fa/guidelines/in-app-billing
 *
 * پیش‌نیازهای پنل بازار (یک‌بار قبل از انتشار):
 *  1. اپ را در https://developers.cafebazaar.ir اضافه کنید.
 *  2. در بخش «کلید امضا»، SHA-256 کلید release محلی (خارج از git) را ثبت کنید.
 *  3. محصولی با شناسه‌ی «PremiumSegaGame» و نوع «غیرمصرفی» بسازید.
 *  4. کلید عمومی RSA پنل را در local.properties با کلید bazaar.rsa.key بگذارید.
 *
 * API واقعی Poolakey 2.2.0 (استخراج‌شده از باینری AAR با javap):
 *  - Payment(context, PaymentConfiguration(localSecurityCheck))
 *  - connect(Function1<ConnectionCallback, Unit>): Connection
 *      ConnectionCallback DSL: connectionSucceed { } / connectionFailed { } / disconnected { }
 *  - getPurchasedProducts(Function1<PurchaseQueryCallback, Unit>)
 *      PurchaseQueryCallback DSL: querySucceed { List<PurchaseInfo> } / queryFailed { Throwable }
 *  - purchaseProduct(ActivityResultRegistry, PurchaseRequest, Function1<PurchaseCallback, Unit>)
 *      PurchaseCallback DSL: purchaseSucceed { PurchaseInfo } / purchaseCanceled { } / purchaseFailed { }
 *  - SecurityCheck.Enable(rsaPublicKey: String) — برای انتشار واقعی الزامی است
 *  - Connection.disconnect()
 */
class BazaarProvider(
    private val context: Context,
    private val sku: String,
) : BillingProvider {
    override val displayName: String = "بازار"

    /** کلید عمومی RSA که Gradle از local.properties در منابع تزریق کرده است. */
    private val rsaKey: String = context.getString(R.string.bazaar_rsa_key).trim()

    private val rsaConfigured: Boolean =
        rsaKey.isNotBlank() && !rsaKey.startsWith("PASTE_")

    init {
        if (!rsaConfigured) {
            Log.w(TAG, "بازار: کلید RSA تنظیم نشده — خرید و بازیابی تأیید نمی‌شود")
        }
    }

    private var payment: Payment? = null
    private var connection: Connection? = null
    private val connected = AtomicBoolean(false)

    @Volatile private var onPurchased: (() -> Unit)? = null

    @Volatile private var onPurchaseError: ((String) -> Unit)? = null

    override fun setOnPurchasedListener(listener: (() -> Unit)?) {
        onPurchased = listener
    }

    override fun setOnPurchaseErrorListener(listener: ((String) -> Unit)?) {
        onPurchaseError = listener
    }

    override fun isAvailable(): Boolean = isAppInstalled(context, BAZAAR_PKG)

    override fun connect(): Boolean {
        if (!isAvailable()) {
            onPurchaseError?.invoke("بازار روی این گوشی نصب نیست")
            return false
        }
        if (!rsaConfigured) {
            onPurchaseError?.invoke(
                "کلید RSA بازار تنظیم نشده است؛ bazaar.rsa.key را در local.properties بگذارید",
            )
            return false
        }
        if (connected.get()) return true
        return try {
            // طبق مستندات Poolakey، برای انتشار واقعی باید SecurityCheck.Enable
            // با کلید عمومی پنل بازار استفاده شود؛ خاموش‌کردن آن فقط برای
            // REST API مجاز است و اینجا انجام نمی‌شود.
            val config =
                PaymentConfiguration(
                    localSecurityCheck = SecurityCheck.Enable(rsaKey),
                )
            val p = Payment(context, config).also { payment = it }
            connection =
                p.connect {
                    connectionSucceed {
                        connected.set(true)
                        Log.d(TAG, "Poolakey: اتصال موفق")
                    }
                    connectionFailed { e ->
                        connected.set(false)
                        Log.w(TAG, "Poolakey: اتصال ناموفق — ${e.message}")
                        onPurchaseError?.invoke("اتصال به بازار ناموفق بود: ${e.message}")
                    }
                    disconnected {
                        connected.set(false)
                    }
                }
            true // اتصال غیرهمگام است؛ نتیجه در callback ثبت می‌شود
        } catch (e: Throwable) {
            Log.w(TAG, "Poolakey: خطای اتصال — ${e.javaClass.simpleName}: ${e.message}")
            onPurchaseError?.invoke("اتصال به بازار ناموفق بود: ${e.message}")
            false
        }
    }

    override suspend fun queryOwnedSkus(): Set<String> =
        withContext(Dispatchers.IO) {
            val p = payment ?: return@withContext emptySet()
            // تا ۱۵ ثانیه منتظر برقراری اتصال غیرهمگام می‌مانیم
            val ok =
                withTimeoutOrNull(15_000L) {
                    while (!connected.get()) delay(200)
                    true
                } ?: false
            if (!ok) {
                Log.w(TAG, "Poolakey: اتصال برای query آماده نشد")
                return@withContext emptySet()
            }
            try {
                suspendCancellableCoroutine<Set<String>> { cont ->
                    p.getPurchasedProducts {
                        querySucceed { list: List<PurchaseInfo> ->
                            // فقط خریدهای فعال؛ رسید refunded نباید قفل را باز کند.
                            val ids =
                                list.filter {
                                    it.purchaseState == PurchaseState.PURCHASED &&
                                        it.packageName == context.packageName
                                }.map { it.productId }
                                    .toSet()
                            Log.d(TAG, "Poolakey: محصولات متعلق = $ids")
                            cont.resume(ids.filter { it == sku }.toSet())
                        }
                        queryFailed { e ->
                            Log.w(TAG, "Poolakey: query ناموفق — ${e.message}")
                            cont.resume(emptySet())
                        }
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Poolakey: queryOwnedSkus استثنا — ${e.message}")
                emptySet()
            }
        }

    override fun launchPurchase(
        activity: Activity,
        sku: String,
    ): Boolean {
        val p = payment ?: return false
        // Poolakey 2.x خرید را با ActivityResult API شروع می‌کند
        val registry =
            (activity as? ComponentActivity)?.activityResultRegistry ?: run {
                Log.w(TAG, "Poolakey: ActivityResultRegistry در دسترس نیست")
                return false
            }
        return try {
            p.purchaseProduct(registry, PurchaseRequest(productId = sku)) {
                purchaseSucceed { info ->
                    // رسید باید مربوط به همین برنامه، همین محصول و فعال باشد.
                    if (info.productId != sku ||
                        info.packageName != context.packageName ||
                        info.purchaseState != PurchaseState.PURCHASED
                    ) {
                        Log.w(
                            TAG,
                            "Poolakey: رسید نامعتبر — sku=${info.productId} pkg=${info.packageName}",
                        )
                        onPurchaseError?.invoke("رسید خرید با این برنامه هم‌خوانی ندارد")
                    } else {
                        Log.d(TAG, "Poolakey: خرید موفق — ${info.productId}")
                        onPurchased?.invoke()
                    }
                }
                purchaseCanceled {
                    Log.d(TAG, "Poolakey: خرید لغو شد")
                    onPurchaseError?.invoke("خرید لغو شد")
                }
                purchaseFailed { e ->
                    Log.w(TAG, "Poolakey: خرید ناموفق — ${e.message}")
                    onPurchaseError?.invoke("خطای بازار: ${e.message}")
                }
            }
            Log.d(TAG, "Poolakey: درخواست خرید $sku ارسال شد")
            true
        } catch (e: Throwable) {
            Log.w(TAG, "Poolakey: شروع خرید ناموفق — ${e.message}")
            false
        }
    }

    override fun disconnect() {
        try {
            connection?.disconnect()
        } catch (_: Throwable) {
        }
        connection = null
        payment = null
        connected.set(false)
    }

    companion object {
        private const val TAG = "BazaarProvider"
        private const val BAZAAR_PKG = "com.farsitel.bazaar"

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
