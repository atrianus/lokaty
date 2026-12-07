package pl.piggo.app.data

import android.content.Context

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Ustawienia samej aplikacji (nie strategii): wprowadzenie, powiadomienia, sieć, motyw. Zostają tylko na tym telefonie. */
data class UserPrefs(
    val onboarded: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val multiLegNotify: Boolean = true,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

class AppPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("lokaty_prefs", Context.MODE_PRIVATE)

    fun load(): UserPrefs = UserPrefs(
        onboarded = sp.getBoolean("onboarded", false),
        notificationsEnabled = sp.getBoolean("notifications", true),
        multiLegNotify = sp.getBoolean("multi_leg_notify", true),
        wifiOnly = sp.getBoolean("wifi_only", false),
        theme = ThemeMode.values().firstOrNull { it.name == sp.getString("theme", null) } ?: ThemeMode.SYSTEM,
    )

    fun save(p: UserPrefs) {
        sp.edit()
            .putBoolean("onboarded", p.onboarded)
            .putBoolean("notifications", p.notificationsEnabled)
            .putBoolean("multi_leg_notify", p.multiLegNotify)
            .putBoolean("wifi_only", p.wifiOnly)
            .putString("theme", p.theme.name)
            .apply()
    }
}
