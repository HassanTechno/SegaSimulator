# سگاگیم (SegaGame) — شبیه‌ساز سگا برای اندروید

اپ اندروید شبیه‌ساز کنسول‌های سگا (Mega Drive / Genesis، Master System،
Game Gear، Sega CD، SG-1000) با رابط فارسی، کاتالوگ ۱۱۷ بازی و نت‌پلی
روی وای‌فای محلی.

**نسخه فعلی: ۰.۸.۰** — چهار تب: **رایگان · بازی‌های من · پریمیوم · حساب**

> هیچ فایل ROM تجاری داخل APK نیست. رکوردهای کاتالوگ فقط شامل نام، کاور،
> تقلب و راهنما هستند؛ فایل بازی را باید از حافظه‌ی دستگاه خودت اضافه کنی.

## امکانات نسخه ۰.۸.۰

- **صفحه‌ی رایگان:** لوگو و نام برنامه وسط، وضعیت پریمیوم بالا-چپ، گرید
  بازی‌های رایگان.
- **صفحه‌ی پریمیوم:** تا قبل از خرید، گرید بلور + لایه‌ی تاریک + دکمه‌ی
  خرید؛ بعد از خرید فقط عنوان و گرید بازی‌ها.
- **بازی‌های من:** قفل بلور + خرید برای کاربر بدون پریمیوم؛ برای کاربر
  پریمیوم، دکمه‌ی «افزودن ROM از دستگاه» و فهرست ROMهای خودش.
- **حساب:** وضعیت خرید، تم روشن/تاریک، تنظیمات برنامه و نسخه.
- **تنظیمات دسته:** نمایش/مخفی‌کردن دسته، دی‌پد یا جوی‌استیک، لرزش،
  ویرایشگر کشیدن/تغییر اندازه، ذخیره‌ی چیدمان جدا برای تک‌نفره/دونفره و
  عمودی/افقی.
- **تنظیمات تصویر و شبیه‌ساز:** صدا، کشیدن تصویر، نرم‌سازی، خطوط اسکن و
  ذخیره‌ی خودکار.
- **منوی درون‌بازی:** ادامه، ذخیره، بارگذاری، تقلب، رازها و راهنما،
  تنظیمات، ریست و خروج به صفحه‌ی اصلی.
- **نت‌پلی دو گوشی:** میزبان از صفحه‌ی جزئیات بازی میزبانی می‌کند و ROM را
  برای مهمان می‌فرستد؛ مهمان فقط IP میزبان را وارد می‌کند. ورودی هر دو
  طرف با تأخیر هم‌گام اعمال می‌شود.
- **کاتالوگ ۱۱۷ بازی:** ۱۸ رکورد رایگان + ۹۹ رکورد پریمیوم، همراه کاور،
  فایل تقلب و راهنمای فارسی.

## معماری

```
┌────────────────────────────────────────────────────────────┐
│  UI (Jetpack Compose)                                      │
│  Screens: رایگان/بازی‌های من/پریمیوم/حساب + گرید و قفل بلور │
│  SettingsScreens: تنظیمات + ویرایشگر دسته                  │
│  GameMenu: منوی درون‌بازی، تقلب‌ها و WebView رازها          │
│  NetUi: میزبانی/اتصال دو گوشی                              │
├────────────────────────────────────────────────────────────┤
│  EmulatorEngine (Kotlin)                                   │
│  حلقه فریم ~59.92fps · ورودی P1/P2 · صدا 44.1kHz s16       │
│  Save State / SRAM · تقلب از طریق JNI                      │
├───────────────────────────┬────────────────────────────────┤
│  NetSync (Kotlin, TCP)    │  Catalog + RomLibrary          │
│  lockstep با تأخیر ۳ فریم │  GameRegistry / Cheats        │
│  پورت ۲۴۸۷۹ در LAN        │  رکورد، کاور، راهنما، ROM کاربر│
├───────────────────────────┴────────────────────────────────┤
│  JNI: native-lib.c  (app/src/main/cpp)                     │
│  video / audio / input / save-state / cheat callbacks      │
├────────────────────────────────────────────────────────────┤
│  هسته: Genesis Plus GX (libretro) — vendored در core-src/  │
│  libsegacore.so — لینک استاتیک، بدون dlopen/RetroArch      │
└────────────────────────────────────────────────────────────┘
```

- **هسته:** Genesis Plus GX نسخه libretro (کامیت `c2838c7`) به‌صورت
  vendored در `app/src/main/cpp/core-src/`.
- **نت‌پلی:** میزبان بازیکن ۱ و مهمان بازیکن ۲ است. هر طرف ورودی فریم
  خودش را می‌فرستد و ورودی طرف مقابل را با تأخیر ۳ فریم اعمال می‌کند.
  میزبان فایل ROM، عنوان و شناسه‌ی کاتالوگ را در ابتدای اتصال می‌فرستد.

## ساختار کد

```
app/src/main/java/ir/segasim/
├── ui/
│   ├── MainActivity.kt      ← AppRoot، چهار تب، دیالوگ جزئیات، picker ROM
│   ├── Screens.kt           ← گرید بازی‌ها، هدر، قفل بلور، جزئیات بازی
│   ├── SettingsScreens.kt   ← تنظیمات کامل + ویرایشگر چیدمان دسته
│   ├── GameMenu.kt          ← منوی درون‌بازی، تقلب، رازها
│   ├── NetUi.kt             ← دیالوگ میزبانی/اتصال و IP محلی
│   ├── EmulatorScreen.kt    ← اجرای بازی، دسته‌ی تمام‌صفحه، منو
│   ├── GlassNavBar.kt       ← نوار ناوبری چهار تب
│   └── theme/AppTheme.kt    ← رنگ‌ها و فونت وزیرمتن
├── catalog/
│   ├── Games.kt             ← Game + GameRegistry (۱۱۷ رکورد)
│   └── Cheats.kt            ← پارسر و اعتبارسنجی .cht
├── data/
│   ├── RomLibrary.kt        ← پیدا کردن/خواندن ROM و اتصال به کاتالوگ
│   ├── MyGamesStore.kt      ← کپی و فهرست ROMهای کاربر
│   ├── SaveStore.kt         ← Save State و SRAM
│   └── SettingsStore.kt     ← تنظیمات ماندگار
├── emu/                     ← EmulatorCore + EmulatorEngine
├── gamepad/                 ← رندر دسته، جوی‌استیک، چیدمان و ویرایشگر
└── net/NetSync.kt           ← قفل‌گام دو گوشی روی TCP
```

دارایی‌های کاتالوگ:

```
app/src/main/assets/
├── covers/     ← ۱۱۷ کاور ۳۶۰×۴۳۲
├── cheats/     ← ۱۱۷ فایل .cht
├── secrets/    ← ۱۱۸ فایل HTML (شامل style.css)
└── gamepad/    ← تکسچرهای دسته
```

## پیش‌نیازهای بیلد

- JDK 17
- Android SDK: Platform 34، Build-Tools 34
- NDK r26+ و CMake 3.22.1
- حداقل ۴ گیگابایت فضای آزاد برای SDK/NDK

```bash
git clone https://github.com/HASSANTECHNO/SegaSimulator.git
cd SegaSimulator
cp local.properties.example local.properties   # سپس مقدارها را پر کن
./gradlew assembleBazaarRelease
./gradlew assembleMyketRelease

# فقط برای تست شخصی؛ هرگز آپلود نشود
./gradlew assembleMyketUnlocked
```

خروجی‌ها در `app/build/outputs/apk/{bazaar,myket}/**` هستند. راهنمای کامل
کلید امضا، RSA، محصول و تست در بخش «فروشگاه‌های ایرانی» آمده است.

## استفاده

1. **افزودن ROM:** از «بازی‌های من» → «افزودن ROM از دستگاه»، یا از
   جزئیات هر بازی → «افزودن فایل بازی از دستگاه». فایل باید ROM قانونی
   خودت باشد (`.md`، `.bin`، `.gen`، `.smd`).
2. **بازی رایگان:** بدون خرید باز است، ولی فایل ROM را همچنان خودت اضافه
   می‌کنی.
3. **بازی پریمیوم:** پس از خرید بسته‌ی `PremiumSegaGame` از بازار/مایکت، همه‌ی
   رکوردهای پریمیوم باز می‌شوند؛ فایل بازی را خودت اضافه می‌کنی.
4. **نت‌پلی:** هر دو گوشی روی یک وای‌فای. میزبان از جزئیات بازی →
   «میزبانی بازی با دو گوشی»؛ مهمان از «بازی‌های من» یا «حساب» →
   «اتصال به بازی میزبان» و وارد کردن IP. پورت `24879`.
5. **منوی بازی:** دکمه‌ی «منو» بالای تصویر. در نت‌پلی ذخیره/بارگذاری/
   تقلب/ریست غیرفعال است تا دو دستگاه هم‌گام بمانند.
6. **تنظیمات:** تب حساب → «تنظیمات شبیه‌ساز و دسته» یا «جای دسته و اندازه‌ی
   دکمه‌ها».

### تقلب‌ها

فایل‌های `.cht` با خطوط `cheatN_desc`، `cheatN_code` و `cheatN_enable`
خوانده می‌شوند. کدهای معتبر (`AAAAAA:VVVV` یا Game Genie) در منوی بازی
قابل روشن/خاموش‌کردن هستند؛ کدهای ناقص نمایش داده می‌شوند ولی اجرا
نمی‌شوند.

## فروشگاه‌های ایرانی (بازار و مایکت)

برای هر فروشگاه یک flavor جدا ساخته شده، چون هر دو SDK کلاس AIDL مشترک
`com.android.vending.billing.IInAppBillingService` را داخل خودشان دارند و
نباید در یک APK باشند:

| خروجی | applicationId | خرید | کاربرد |
|---|---|---|---|
| `bazaarRelease` | `com.techno.segagame` | واقعی با Poolakey | انتشار بازار |
| `myketRelease` | `com.techno.segagame` | واقعی با Myket SDK | انتشار مایکت |
| `bazaarUnlocked` | `com.techno.segagame.unlocked` | باز، بدون فروشگاه | تست شخصی |
| `myketUnlocked` | `com.techno.segagame.unlocked` | باز، بدون فروشگاه | تست شخصی |

محصول هر دو فروشگاه یک SKU **غیرمصرفی** است: `PremiumSegaGame`.
این محصول هیچ‌وقت `consume` نمی‌شود؛ در هر اجرا خریدهای قبلی از سرور
فروشگاه پرسیده و قفل باز می‌شود. کد مشترک در
`app/src/main/java/ir/segasim/billing/` و کد هر فروشگاه در
`app/src/{bazaar,myket}/` است.

`applicationId` دقیقاً `com.techno.segagame` است و باید در پنل هر دو
فروشگاه همین باشد. `namespace` کد `ir.segasim` می‌ماند و فقط داخلی است.

> اپ قدیمی با بستهٔ `ir.segasim` قابل استفاده نیست؛ باید در هر دو پنل یک
> اپ **جدید** با بستهٔ `com.techno.segagame` بسازید. خریدها، محصول و کلید
> RSA اپ قدیمی منتقل نمی‌شوند.

### ۰) تنظیمات مشترک

#### کلید امضا

کلید release را یک‌بار بسازید و جای امن نگه دارید؛ اگر گم شود، دیگر
نمی‌توانید همان اپ را به‌روزرسانی کنید:

```bash
keytool -genkeypair -v -keystore app/segagame-release.jks -alias segagame \
  -keyalg RSA -keysize 4096 -validity 10000
keytool -list -v -keystore app/segagame-release.jks -alias segagame
```

از خروجی دستور دوم، **SHA-256** را کپی کنید و در بخش «کلید امضا»ی پنل
بازار و مایکت ثبت کنید. کلید و رمز را هرگز کامیت نکنید؛ `.gitignore`
فایل‌های `*.jks` و `*.keystore` را نادیده می‌گیرد.

> کلید قدیمی `app/segasim-release.jks` در تاریخچهٔ عمومی مخزن لو رفته است.
> برای بستهٔ جدید از `segagame-release.jks` استفاده می‌شود؛ کلید قدیمی
> نباید دوباره امضا کند.

#### local.properties

فایل `local.properties.example` را به `local.properties` کپی کنید و
مقدارها را پر کنید (این فایل در git نیست):

```properties
sdk.dir=/path/to/Android/Sdk
myket.rsa.key=کلید-عمومی-RSA-مایکت
bazaar.rsa.key=کلید-عمومی-RSA-بازار
segasim.storeFile=app/segagame-release.jks
segasim.storePassword=رمز-کلید
segasim.keyAlias=segagame
segasim.keyPassword=رمز-کلید
```

- کلیدهای RSA را از پنل همان اپ و همان بسته بردارید؛ کلید اپ قدیمی
  (`ir.segasim`) به این بسته منتقل نمی‌شود.
- اگر کلید RSA خالی یا `PASTE_...` باشد، برنامه به‌جای خاموش‌کردن
  بی‌صدا امنیت، با پیام واضح اتصال را رد می‌کند.
- RSA «کلید عمومی» است و داخل APK می‌رود؛ رمز نیست. ولی کلید امضا
  (`*.jks`) و رمزش راز هستند.

#### ساخت

```bash
# لینوکس/مک
./gradlew assembleBazaarRelease
./gradlew assembleMyketRelease

# ویندوز
gradlew.bat assembleBazaarRelease
gradlew.bat assembleMyketRelease
```

خروجی‌ها:

```
app/build/outputs/apk/bazaar/release/app-bazaar-arm64-v8a-release.apk
app/build/outputs/apk/myket/release/app-myket-arm64-v8a-release.apk
```

نسخهٔ Universal هم کنار همین‌ها ساخته می‌شود. قبل از هر آپلود
`versionCode` را در `app/build.gradle.kts` زیاد کنید.

#### چیزهایی که پنل‌ها معمولاً می‌خواهند

- ثبت اپ جدید با بستهٔ `com.techno.segagame` (نه بستهٔ قدیمی `ir.segasim`)
- نام اپ، توضیح کوتاه و کامل، دسته‌بندی و رده‌بندی سنی
- آیکون ۵۱۲×۵۱۲، تصاویر اسکرین‌شات و بنر طبق فرم پنل
- سیاست حریم خصوصی و ایمیل پشتیبانی
- APK امضاشده با همان کلیدی که SHA-256 آن ثبت شده
- بستهٔ دقیق `com.techno.segagame` و نسخهٔ جدیدتر
- برای خرید: IAB فعال، محصول `PremiumSegaGame` از نوع غیرمصرفی و
  وضعیت «فعال» (نه پیش‌نویس)
- معمولاً یک APK اولیه باید آپلود/ثبت شود تا IAB و محصول فعال شود
- برای تست خرید، حساب واردشده در فروشگاه و (در مایکت) VPN خاموش لازم است

### ۱) بازار (Cafe Bazaar)

1. در `https://pishkhan.cafebazaar.ir` اپ را با بستهٔ
   `com.techno.segagame` بسازید.
2. اول APK را آپلود کنید (یا پیش‌نویس بسازید) و SHA-256 کلید امضا را
   در بخش کلید امضا ثبت کنید.
3. به تب **In-App Billing** بروید (یا مستقیم:
   `https://pishkhan.cafebazaar.ir/apps/com.techno.segagame/in-app-billing`)،
   IAB را فعال کنید و کلید عمومی RSA را کپی کنید؛ آن را در
   `bazaar.rsa.key` بگذارید.
4. محصولی با شناسهٔ دقیق `PremiumSegaGame`، نوع **غیرمصرفی** و
   وضعیت فعال بسازید.
5. با `assembleBazaarRelease` خروجی بگیرید و همان APK امضاشده را
   آپلود/نصب کنید.
6. بازار را نصب و با حساب خریدار وارد شوید. برای اینکه برنامه
   ارائه‌دهندهٔ بازار را انتخاب کند، از بازار نصب کنید یا با installer
   بازار نصب کنید:

```bash
adb install -r -i com.farsitel.bazaar \
  app/build/outputs/apk/bazaar/release/app-bazaar-arm64-v8a-release.apk
```

7. خرید را تست کنید، سپس اپ را حذف/نصب کنید و «بازیابی خرید» را بزنید.
   محصول غیرمصرفی است و نباید consume شود.

مستندات: [Poolakey](https://github.com/cafebazaar/Poolakey) ·
[راهنمای IAB بازار](https://developers.cafebazaar.ir/fa/guidelines/in-app-billing)

### ۲) مایکت

1. در `https://developer.myket.ir` اپ را با بستهٔ
   `com.techno.segagame` ثبت کنید.
2. IAB را فعال کنید و کلید عمومی RSA پنل را در `myket.rsa.key`
   بگذارید.
3. محصول `PremiumSegaGame` را با نوع **غیرمصرفی** و وضعیت فعال بسازید.
4. با `assembleMyketRelease` خروجی بگیرید و APK امضاشده را آپلود کنید.
5. مایکت را نصب و وارد حساب شوید؛ برنامه را از مایکت نصب کنید یا:

```bash
adb install -r -i ir.mservices.market \
  app/build/outputs/apk/myket/release/app-myket-arm64-v8a-release.apk
```

6. خرید را با **VPN خاموش** تست کنید. بعد از حذف/نصب دوباره،
   «بازیابی خرید» باید قفل را باز کند.

#### خطاهای رایج مایکت

| کد/پیام | معنی | کار |
|---|---|---|
| `3` | Billing Unavailable | مایکت نصب/وارد نشده یا IAB فعال نیست |
| `5` | Developer Error | بسته/ SKU/ امضا با پنل هم‌خوان نیست |
| `-1003` | امضای رسید رد شد | کلید RSA اشتباه است یا مربوط به بستهٔ قدیمی |
| «قبلاً خریداری شده» | محصول غیرمصرفی owned است | کد آن را به‌عنوان موفقیت باز می‌کند |
| «کلید RSA تنظیم نشده» | `myket.rsa.key` خالی/placeholder است | کلید پنل را در local.properties بگذارید |

مستندات: [IAB مایکت](https://myket.ir/kb/en/pages/adding-in-app-purchase-in-java-2/) ·
[چند فروشگاهی](https://myket.ir/kb/en/pages/implementing-in-app-payment-for-several-android-stores-2/) ·
[تأیید سمت سرور](https://myket.ir/kb/en/pages/verification-of-in-app-purchases-on-the-server/)

> SDK مایکت و Poolakey امضای رسید را در کلاینت بررسی می‌کنند. برای
> امنیت کامل‌تر (جلوگیری از APK دست‌کاری‌شده) باید رسید را به سرور خودتان
> بفرستید؛ مایکت endpoint
> `GET https://developer.myket.ir/api/applications/{PACKAGE}/purchases/products/{SKU}/tokens/{TOKEN}`
> با هدر `X-Access-Token` دارد و بازار هم REST API دارد. این پروژه
> فعلاً بک‌اند ندارد و فقط بررسی کلاینتی SDK فعال است.

### ۳) نسخهٔ تست شخصی (Unlocked)

برای تست همهٔ قابلیت‌ها بدون خرید، build type جداگانهٔ `unlocked` هست:

```bash
./gradlew assembleMyketUnlocked
# یا
./gradlew assembleBazaarUnlocked
```

خروجی:

```
app/build/outputs/apk/myket/unlocked/app-myket-arm64-v8a-unlocked.apk
```

ویژگی‌ها:

- `applicationId` = `com.techno.segagame.unlocked` (کنار نسخهٔ فروشگاه
  نصب می‌شود و داده‌هایش جدا است)
- نام نمایشی «سگاگیم تست» و `versionName` با پسوند `-unlocked`
- `BuildConfig.UNLOCKED_BUILD = true`؛ همهٔ بازی‌های پریمیوم، تقلب‌ها،
  دونفره و نت‌پلی بدون تماس با فروشگاه باز است
- فقط رسیدهای `PURCHASED` قفل را باز می‌کنند؛ خرید refunded/canceled
  نادیده گرفته می‌شود
- در صفحهٔ حساب پیام «نسخهٔ تست شخصی» نشان داده می‌شود
- **هرگز این APK را در بازار/مایکت آپلود نکنید.** برای تست خرید واقعی
  از `bazaarRelease` یا `myketRelease` استفاده کنید.
- اگر `local.properties` کلید امضا داشته باشد با همان کلید امضا می‌شود؛
  وگرنه با کلید debug. برای نصب روی HyperOS همان کلید release بهتر است.

```bash
adb install -r \
  app/build/outputs/apk/myket/unlocked/app-myket-arm64-v8a-unlocked.apk
```

### ۴) چک‌لیست قبل از انتشار

- [ ] `applicationId` در APK و پنل هر دو `com.techno.segagame` است.
- [ ] `versionCode` از نسخهٔ قبلی بیشتر است.
- [ ] APK با کلید `segagame-release.jks` امضا شده و SHA-256 در پنل ثبت است.
- [ ] IAB در پنل فعال و محصول `PremiumSegaGame` غیرمصرفی و فعال است.
- [ ] `myket.rsa.key` و `bazaar.rsa.key` از پنل همان بسته هستند.
- [ ] خرید، لغو خرید، حذف/نصب و «بازیابی خرید» تست شده‌اند.
- [ ] تست مایکت با VPN خاموش انجام شده است.
- [ ] APK `unlocked` اشتباهی آپلود نشده است.
- [ ] سیاست حریم خصوصی، آیکون، اسکرین‌شات و توضیحات پنل کامل است.
- [ ] مجوز/حقوق دارایی‌ها و هستهٔ غیرتجاری بررسی شده است (`NOTICE.md`).

## مجوز و ملاحظات قانونی

⚠️ هسته Genesis Plus GX **غیرتجاری** است (ممنوعیت فروش + انتشار سورس
کامل). بنابراین فروش بسته‌ی پریمیوم با این هسته **نقض مجوز** است؛ برای
انتشار تجاری باید مجوز کتبی از نگارنده‌ی هسته بگیرید یا هسته‌ی تجاری
مجاز جایگزین کنید. جزئیات: `NOTICE.md`.

⚠️ کاورها، فایل‌های تقلب، راهنماهای HTML و تکسچرهای دسته از اپ «سگا
استیشن» (`com.rahmati.sega`) استخراج شده‌اند. حقوق آن‌ها متعلق به سگا و
صاحبان اصلی است و وضعیت اجازه‌ی توزیع مشخص نیست. برای انتشار عمومی باید
اجازه بگیرید یا با دارایی‌های دارای مجوز/ساخته‌ی خودتان جایگزین کنید.

⚠️ لوگو و صدای اسپلش از ویدیوی معرفی SEGA گرفته شده‌اند و علامت تجاری/حق
تکثیر SEGA هستند؛ برای انتشار تجاری هم باید جایگزین یا مجوزدار شوند.

⚠️ **هیچ ROM تجاری در مخزن یا APK نیست.** استفاده از ROM بدون کارتریج
قانونی خودت مجاز نیست. نام بازی‌ها و علائم تجاری متعلق به صاحبان آن‌هاست.

## تاریخچه

### ۰.۸.۰
- کاتالوگ ۱۱۷ بازی (۱۸ رایگان + ۹۹ پریمیوم) با کاور، تقلب و راهنما.
- چهار صفحه‌ی بازطراحی‌شده با گرید و قفل بلور.
- تنظیمات کامل دسته/شبیه‌ساز و ویرایشگر چیدمان.
- منوی درون‌بازی با ذخیره/بارگذاری/تقلب/رازها/ریست/خروج.
- نت‌پلی دو گوشی با انتقال ROM و ورودی P1/P2.
- اسپلش انیمیشنی سفید + صدا (Compose، جای VideoView).
- آماده‌سازی بازار/مایکت: کلید RSA بازار از local.properties، بررسی
  وضعیت/پکیج رسید و ردکردن خرید refunded، خطای واضح برای RSA تنظیم‌نشده،
  و build type جداگانهٔ «unlocked» برای تست شخصی.
- افزایش نسخه به ۰.۸.۰ (versionCode 8).

### ۰.۷.۰
- دسته‌ی لمسی کامل، Save State/SRAM و نت‌پلی اولیه.

### ۰.۵.۰
- بسته‌ی پریمیوم، نوار ناوبری چهار تب و دسته‌ی سگا.
- در نسخه‌های بعدی، ROMهای باندل‌شده حذف و کاتالوگ جایگزین شد.
