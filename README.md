# Notepad for Android | دفترچه یادداشت برای اندروید

A simple, fast text editor for Android, styled after the Windows 11 Notepad. Open and save plain text files in any folder on your phone.

یک ویرایشگر متن ساده و سریع برای اندروید، به سبک نوت‌پد ویندوز ۱۱. فایل متنی را در هر پوشه‌ای از گوشی باز و ذخیره کنید.

---

## Features | امکانات

- Multiple tabs, open several files at once | چند برگه (Tab) همزمان
- Menus: File, Edit, View and Settings | منوهای File، Edit، View و Settings
- Find and replace bar: match case, whole word, wrap around | جستجو و جایگزینی با گزینه‌های حساس به حروف و کل کلمه
- Status bar: line and column, character count, zoom, line ending, encoding | نوار وضعیت: سطر و ستون، تعداد نویسه، بزرگ‌نمایی، پایان خط و کدگذاری
- Pinch with two fingers to zoom the text | بزرگ‌نمایی متن با دو انگشت
- Light, dark or system theme | پوسته روشن، تیره یا مطابق سیستم
- Restores your tabs, including unsaved text, when the app reopens | بازیابی خودکار برگه‌ها حتی متن ذخیره‌نشده
- Recent files, save all, print and share | فایل‌های اخیر، ذخیره همه، چاپ و اشتراک‌گذاری
- Choose the encoding when saving: ANSI, UTF-8, UTF-16 | انتخاب کدگذاری هنگام ذخیره
- Reads old ANSI files (for example Persian text saved by Windows Notepad) | خواندن فایل‌های قدیمی ANSI (مثل متن فارسی ذخیره‌شده با نوت‌پد ویندوز)
- Uses the Android system file picker, so no storage permission is needed | بدون نیاز به مجوز دسترسی به حافظه

## Languages | زبان‌ها

English, فارسی, العربية, Türkçe, Deutsch, Français, Español, Русский

The app follows the phone language. You can change it in Settings.
برنامه از زبان گوشی پیروی می‌کند و از بخش Settings هم قابل تغییر است.

## Requirements | نیازمندی‌ها

Android 5.0 (API 21) or newer. One APK works on all processors (Arm, Arm64, x86).
اندروید ۵٫۰ به بالا. یک APK برای همه پردازنده‌ها.

## Install | نصب

1. Open the **Actions** tab, open the latest successful run, and download **Notepad-APK**.
   یا از بخش **Releases** فایل APK را بگیرید.
2. Unzip it and copy `app-debug.apk` to your phone.
3. Open it and allow installing from this source if Android asks.

## Build | ساخت

The APK is built automatically by GitHub Actions on every push (see `.github/workflows/build.yml`). No Android Studio is needed.

To build on your own computer: open the project in Android Studio or run `gradle assembleDebug`.

## Project structure | ساختار پروژه

- `app/src/main/java/com/notepadclassic/app/MainActivity.java`: all app logic
- `app/src/main/res/`: layouts, menus, icons and the translated texts (`values-*`)

## Contact | ارتباط با سازنده

- Developer: MeMohajer
- Email: immohajer@gmail.com

Bug reports and suggestions are welcome. Please open an Issue or send an email.
گزارش خطا و پیشنهادها را با ایمیل یا بخش Issues بفرستید.
