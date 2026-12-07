package pl.piggo.app.data

import android.content.Context

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Ustawienia samej aplikacji (nie strategii): wprowadzenie, powiadomienia, sieć, motyw. Zostają tylko na tym telefonie. */
data class UserPrefs(
    val onboarded: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val multiLegNotify: Boolean = true,
    val maturityReminders: Boolean = true,
    /** Na ile dni przed końcem lokaty przypomnieć (1, 3 albo 7). */
    val maturityDaysBefore: Int = 3,
    val wifiOnly: Boolean = false,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

class AppPrefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("lokaty_prefs", Context.MODE_PRIVATE)

    fun load(): UserPrefs = UserPrefs(
        onboarded = sp.getBoolean("onboarded", false),
        notificationsEnabled = sp.getBoolean("notifications", true),
        multiLegNotify = sp.getBoolean("multi_leg_notify", true),
        maturityReminders = sp.getBoolean("maturity_reminders", true),
        maturityDaysBefore = sp.getInt("maturity_days_before", 3).takeIf { it in listOf(1, 3, 7) } ?: 3,
        wifiOnly = sp.getBoolean("wifi_only", false),
        theme = ThemeMode.values().firstOrNull { it.name == sp.getString("theme", null) } ?: ThemeMode.SYSTEM,
    )

    /** Klucze wysłanych przypomnień o końcu lokaty (żeby każde poszło raz). Tylko na tym telefonie, nie w eksporcie. */
    fun sentReminders(): Set<String> = sp.getStringSet("sent_reminders", emptySet()) ?: emptySet()

    fun markReminderSent(keys: Collection<String>) {
        // Przycinamy do ostatnich 100 kluczy, żeby zbiór nie rósł bez końca.
        val all = (sentReminders() + keys).toList().takeLast(100).toSet()
        sp.edit().putStringSet("sent_reminders", all).apply()
    }

    fun save(p: UserPrefs) {
        sp.edit()
            .putBoolean("onboarded", p.onboarded)
            .putBoolean("notifications", p.notificationsEnabled)
            .putBoolean("multi_leg_notify", p.multiLegNotify)
            .putBoolean("maturity_reminders", p.maturityReminders)
            .putInt("maturity_days_before", p.maturityDaysBefore)
            .putBoolean("wifi_only", p.wifiOnly)
            .putString("theme", p.theme.name)
            .apply()
    }
}
