NOTICE — قانونی و مجوزها
========================

هسته شبیه‌سازی
--------------
این پروژه از هسته **Genesis Plus GX** (نسخه libretro، کامیت c2838c7)
به‌صورت vendored استفاده می‌کند، زیر پوشه:
  app/src/main/cpp/core-src/

Genesis Plus GX
Copyright (c) 1998-2003 Charles MacDonald
Copyright (c) 2007-2026 Eke-Eke
برخی بخش‌ها (c) Nicola Salmoria و تیم MAME

متن کامل مجوز: app/src/main/cpp/core-src/LICENSE.txt

خلاصه محدودیت‌های مهم مجوز:
  * غیرتجاری (Non-commercial): نمی‌توان این کد یا اپلیکیشن حاصل از آن را
    فروخت یا در محصول/فعالیت تجاری به کار برد.
  * Share-alike: هر توزیع باید سورس کامل، شامل سورس تمام اجزا، را همراه
    خود داشته باشد.

نتیجه عملی برای این پروژه:
  * انتشار اپ باید رایگان و متن‌باز باشد، با همین بسته سورس.
  * امکان درخواست مجوز کتبی از نگارنده (Eke-Eke) برای هر مورد دیگر وجود دارد.

بازی‌ها و ROM
-------------
هیچ ROM تجاری سگا (Mega Drive / Master System / Game Gear / Mega CD)
در این اپ توزیع نمی‌شود و نباید شود. کاتالوگ آنلاین فقط شامل بازی‌های
homebrew یا freely-licensed است که نویسنده‌شان ROM را آزاد توزیع کرده،
مثلاً:
  * Cave Story (Mega Drive port) — github.com/andwn/cave-story-md
  * فهرست homebrew: segaretro.org "List of Sega Mega Drive homebrew games"
کاربر می‌تواند فایل ROM متعلق به خودش را با SAF از حافظه دستگاه وارد کند
(استفاده شخصی از کارتریج قانونی خودش).

رکوردهای Streets of Rage 1/2 در کاتالوگ پریمیوم فقط برای باز شدن پس از
خرید و انتخاب حالت دونفره هستند؛ فایل ROM آن‌ها در مخزن نیست. برای تست
محلی، فایل قانونی خودت را با نام‌های
  app/src/main/assets/games/premium/streets_of_rage_1.md
  app/src/main/assets/games/premium/streets_of_rage_2.md
بگذار (این پوشه در .gitignore است). کاربر عادی هم می‌تواند ROM خودش را
از «بازی‌های من» اضافه کند و با دکمه‌ی «دونفره» اجرا کند.

تکسچرهای دسته‌ی لمسی
--------------------
تصاویر app/src/main/assets/gamepad/Textures/*.png از اپ «سگا استیشن»
(com.rahmati.sega) گرفته شده‌اند تا ظاهر دسته با آن یکسان باشد. وضعیت
لایسنس این تصاویر مشخص نیست؛ پیش از انتشار عمومی باید اجازه‌ی صاحب اثر
گرفته شود یا با تصاویر جایگزینِ دارای مجوز عوض شوند.
