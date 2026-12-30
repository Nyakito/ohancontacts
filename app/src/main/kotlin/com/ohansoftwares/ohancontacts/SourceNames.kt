package com.ohansoftwares.ohancontacts

import android.accounts.AccountManager
import android.content.Context
import com.ohansoftwares.ohancontacts.core.Sources

/** What to call an account in Settings: "Google", "WhatsApp", "Phone", from the app that owns it. */
object SourceNames {
    /** Contact accounts whose own label is missing or vague ("Messenger" is Telegram's). */
    private val KNOWN = mapOf(
        "com.google" to "Google",
        "org.telegram.messenger" to "Telegram",
        "org.telegram.messenger.web" to "Telegram",
        "org.thunderdog.challegram" to "Telegram X",
        "com.whatsapp" to "WhatsApp",
        "com.whatsapp.w4b" to "WhatsApp Business",
        "org.thoughtcrime.securesms" to "Signal",
        "com.viber.voip" to "Viber",
        "com.skype.contacts.sync" to "Skype",
        "ch.threema.app" to "Threema",
        "com.facebook.auth.login" to "Facebook",
        "com.facebook.messenger" to "Messenger",
        "com.android.exchange" to "Exchange",
        "com.microsoft.office.outlook.USER_ACCOUNT" to "Outlook",
        "com.xiaomi" to "Xiaomi",
        "com.samsung.android.coreapps" to "Samsung",
    )

    fun label(c: Context, key: String): String {
        val type = Sources.type(key)
        if (type.isEmpty() || type.endsWith(".default") || type.endsWith(".phone") || type == "vnd.sec.contact.phone") return "Phone"
        if ("sim" in type.lowercase()) return "SIM"
        KNOWN[type]?.let { return it }
        val pm = c.packageManager
        // The account's own name for itself, as Settings → Accounts shows it.
        runCatching {
            AccountManager.get(c).authenticatorTypes.firstOrNull { it.type == type }?.let { d ->
                pm.getResourcesForApplication(d.packageName).getString(d.labelId).takeIf { it.isNotBlank() }
                    ?: pm.getApplicationLabel(pm.getApplicationInfo(d.packageName, 0)).toString()
            }
        }.getOrNull()?.let { return it }
        // Many accounts are named after the app that made them.
        runCatching { return pm.getApplicationLabel(pm.getApplicationInfo(type, 0)).toString() }
        return type.substringAfterLast('.').replaceFirstChar { it.uppercase() }
    }
}
