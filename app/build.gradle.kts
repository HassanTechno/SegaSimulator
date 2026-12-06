import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// رازها از local.properties خوانده می‌شوند (خارج از git) تا داخل APK
// فقط مقدار نهایی برود و در سورس ذخیره نشود.
val localProperties =
    Properties().apply {
        val file = rootProject.file("local.properties")
        if (file.exists()) file.inputStream().use { load(it) }
    }

val myketRsaKey =
    (localProperties.getProperty("myket.rsa.key") ?: "PASTE_YOUR_MYKET_RSA_PUBLIC_KEY_HERE")
        .replace(Regex("\\s"), "")

android {
    // namespace فقط برای تولید R و نام کلاس‌هاست؛ هویت نصب/فروشگاه
    // applicationId است. با تغییر applicationId، اپ یک بستهٔ جدید می‌شود.
    namespace = "ir.segasim"
    compileSdk = 34
    ndkVersion = "26.3.11579264"

    defaultConfig {
        applicationId = "com.techno.segagame"
        minSdk = 24
        targetSdk = 34
        versionCode = 8
        versionName = "0.8.0"

        // پلیس‌هولدرهای مانیفست کتابخانه‌ی مایکت — بدون این‌ها merge مانیفست شکست می‌خورد
        manifestPlaceholders["marketApplicationId"] = "ir.mservices.market"
        manifestPlaceholders["marketBindAddress"] = "ir.mservices.market.InAppBillingService.BIND"
        manifestPlaceholders["marketPermission"] = "ir.mservices.market.BILLING"

        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=none", "-DANDROID_TOOLCHAIN=clang")
            }
        }
    }

    // ── طعم‌های فروشگاه ─────────────────────────────────────────────
    // هر دو SDK ایرانی (Poolakey و myket-billing-client) کلاس AIDL
    // com.android.vending.billing.IInAppBillingService را داخل خودشان
    // باندل می‌کنند؛ کنار هم duplicate class می‌دهد. راه‌حل استاندارد:
    // هر فروشگاه یک flavor جدا. خروجی:
    //   app-bazaar-*.apk  → آپلود در بازار
    //   app-myket-*.apk   → آپلود در مایکت
    flavorDimensions += "store"
    productFlavors {
        create("bazaar") {
            dimension = "store"
        }
        create("myket") {
            dimension = "store"
            // کلید عمومی RSA از local.properties؛ پیش‌فرض فقط یک نگه‌دارنده است
            resValue("string", "myket_rsa_key", myketRsaKey)
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    // امضای release از local.properties خوانده می‌شود؛ کلید و رمز داخل
    // مخزن نمی‌روند. اگر تنظیم نشده باشد release بدون امضا می‌ماند و
    // debug با کلید پیش‌فرض اندروید ساخته می‌شود.
    val releaseStoreFile = localProperties.getProperty("segasim.storeFile")
    val releaseStorePassword = localProperties.getProperty("segasim.storePassword")
    val releaseKeyAlias = localProperties.getProperty("segasim.keyAlias")
    val releaseKeyPassword = localProperties.getProperty("segasim.keyPassword")
    val hasReleaseSigning =
        !releaseStoreFile.isNullOrBlank() &&
            !releaseStorePassword.isNullOrBlank() &&
            !releaseKeyAlias.isNullOrBlank() &&
            !releaseKeyPassword.isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            isDebuggable = false
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            // اگر کلید release محلی موجود باشد با همان امضا می‌شود تا
            // روی HyperOS 3 / MIUI هم نصب شود.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // خروجی جدا برای arm64 + نسخه Universal (همه ABIها در یک APK)
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = true
        }
    }

    buildFeatures {
        compose = true
        buildConfig = false
        resValues = true
        viewBinding = false
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    packaging {
        resources.excludes +=
            setOf(
                "META-INF/*",
                "META-INF/versions/**",
                "DebugProbesKt.bin",
            )
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // پرداخت درون‌برنامه‌ای ایرانی — هر SDK فقط در flavor فروشگاه خودش
    // (هر دو کلاس AIDL مشترک را باندل می‌کنند و نباید کنار هم باشند)
    "bazaarImplementation"("com.github.cafebazaar.Poolakey:poolakey:2.2.0")
    "myketImplementation"("com.github.myketstore:myket-billing-client:1.19")
}
