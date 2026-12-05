package ir.segasim.data

import android.content.Context

/** تنظیمات ساده‌ی کاربر (تم، صدا و لرزش دسته). */
class SettingsStore(
    private val context: Context,
) {
    private fun prefs() = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun isDark(): Boolean = prefs().getBoolean(KEY_DARK, true)

    fun setDark(value: Boolean) {
        prefs().edit().putBoolean(KEY_DARK, value).apply()
    }

    fun isMuted(): Boolean = prefs().getBoolean(KEY_MUTED, false)

    fun setMuted(value: Boolean) {
        prefs().edit().putBoolean(KEY_MUTED, value).apply()
    }

    fun isHaptics(): Boolean = prefs().getBoolean(KEY_HAPTICS, true)

    fun setHaptics(value: Boolean) {
        prefs().edit().putBoolean(KEY_HAPTICS, value).apply()
    }

    /** کشیدن تصویر به کل کادر (به‌جای حفظ نسبت اصلی). */
    fun isStretch(): Boolean = prefs().getBoolean(KEY_STRETCH, false)

    fun setStretch(value: Boolean) {
        prefs().edit().putBoolean(KEY_STRETCH, value).apply()
    }

    /** ذخیره‌ی خودکار Save State هنگام رفتن به پس‌زمینه/خروج. */
    fun isAutoSave(): Boolean = prefs().getBoolean(KEY_AUTO_SAVE, true)

    fun setAutoSave(value: Boolean) {
        prefs().edit().putBoolean(KEY_AUTO_SAVE, value).apply()
    }

    private companion object {
        const val KEY_DARK = "dark_theme"
        const val KEY_MUTED = "sound_muted"
        const val KEY_HAPTICS = "gamepad_haptics"
        const val KEY_STRETCH = "video_stretch"
        const val KEY_AUTO_SAVE = "auto_save"
    }
}
