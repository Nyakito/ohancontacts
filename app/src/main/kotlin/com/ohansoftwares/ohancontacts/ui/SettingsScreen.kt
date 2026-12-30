package com.ohansoftwares.ohancontacts.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.ohansoftwares.ohancontacts.AppName
import com.ohansoftwares.ohancontacts.Model

@Composable
fun SettingsScreen(model: Model, onReminders: (Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = remember { NameState(context) }
    SettingsPage(onBack, panels = {
        Panel(name.open, onClose = { name.open = false }, title = "App name") {
            NamePanel(name.current) { n -> AppName.choose(context, n); name.current = n; name.open = false; model.note = "${n.label} when you leave the app" }
        }
    }) {
        Group("General") {
            NameSetting(name.current) { name.open = true }
        }
        Group("Reminders") {
            SettingSwitch(Icons.CAKE, "Birthday reminders",
                if (model.reminders) "A note at 9:00 on the day. If GeminiDate reminds you too, keep one on" else "Off",
                model.reminders, onReminders)
            if (model.reminders && model.autostart == false) AutostartCard(model)
        }
        About("OhanContacts", "https://github.com/Nyakito/ohancontacts",
            "No internet, no ads. Your contacts stay on this phone and in the accounts you sync them to.") { model.note = it }
    }
}
