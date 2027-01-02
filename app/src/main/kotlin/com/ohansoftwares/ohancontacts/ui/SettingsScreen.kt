package com.ohansoftwares.ohancontacts.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.ohansoftwares.ohancontacts.AppName
import com.ohansoftwares.ohancontacts.Model

private const val PEOPLE = "M9 11a3.500 3.500 0 1 0 0.01 0zM3.500 19.500c0-3 2.500-5 5.500-5s5.500 2 5.500 5M16 5.500a3 3 0 0 1 0 6M17.500 14.500c2 0.500 3.500 2.300 3.500 5"

@Composable
fun SettingsScreen(model: Model, onReminders: (Boolean) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = remember { NameState(context) }
    var picking by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    val labels = model.sourceLabels
    SettingsPage(onBack, panels = {
        Panel(name.open, onClose = { name.open = false }, title = "App name") {
            NamePanel(name.current) { n -> AppName.choose(context, n); name.current = n; name.open = false; model.note = "${n.label} when you leave the app" }
        }
        Panel(saving, onClose = { saving = false }, title = "Save new contacts to") {
            Say("Contacts you add here go to this account. A Google account backs them up and puts them on your other devices; OhanContacts itself never goes online.", size = 14.sp, color = Grey)
            Spacer(Modifier.height(12.dp))
            SaveToList(model.targets, model.saveTarget?.key, Card) { t -> if (t.allowed) { model.chooseSaveTo(t) } }
            Spacer(Modifier.height(14.dp))
            Pill("Done", Modifier.fillMaxWidth()) { saving = false }
        }
        Panel(picking, onClose = { picking = false }, title = "Contacts to show") {
            Say("The list shows people saved in the accounts you leave on. Someone in two accounts shows while either is on.", size = 14.sp, color = Grey)
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().heightIn(max = 460.dp).card(24.dp, Raised).verticalScroll(rememberScrollState())) {
                model.sources.forEachIndexed { i, (key, count) ->
                    if (i > 0) Rule(gap = Card)
                    val (label, account) = labels[key] ?: (key to null)
                    val on = key !in model.hidden
                    Item(label, listOfNotNull("$count ${if (count == 1) "person" else "people"}", account).joinToString(" · "), onClick = { model.toggleSource(key) }) {
                        Toggle(on) { model.toggleSource(key) }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Pill("Done", Modifier.fillMaxWidth()) { picking = false }
        }
    }) {
        Group("General") {
            NameSetting(name.current) { name.open = true }
        }
        Group("Contacts") {
            val off = model.sources.filter { it.first in model.hidden }
            val detail = when {
                model.sources.isEmpty() -> "Everyone on this phone"
                off.isEmpty() -> "Every account · ${model.visible.size} people"
                else -> model.sources.filter { it.first !in model.hidden }.map { labels[it.first]?.first ?: it.first }.distinct().joinToString(", ") + " · ${model.visible.size} people"
            }
            Setting(PEOPLE, "Contacts to show", detail, enabled = model.sources.size > 1, onClick = { picking = true })
            Rule()
            val t = model.saveTarget
            Setting(Icons.MAIL, "Save new contacts to",
                t?.let { listOfNotNull(it.detail ?: it.label, when { it.local -> "only on this phone"; it.syncs == false -> "sync off"; else -> "syncs" }).joinToString(" · ") } ?: "The phone's default",
                enabled = model.targets.size > 1, onClick = { saving = true })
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
