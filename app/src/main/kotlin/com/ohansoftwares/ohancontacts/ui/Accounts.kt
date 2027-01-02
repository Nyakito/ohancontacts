package com.ohansoftwares.ohancontacts.ui

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohancontacts.Target

/** Android's screen for where new contacts go, or Settings when the phone has none. */
fun openDefaultAccount(c: Context) {
    runCatching { c.startActivity(Intent(ContactsContract.Settings.ACTION_SET_DEFAULT_ACCOUNT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .recoverCatching { c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Android's sync settings, narrowed to contacts. */
fun openSync(c: Context) {
    runCatching {
        c.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS).putExtra(Settings.EXTRA_AUTHORITIES, arrayOf(ContactsContract.AUTHORITY)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.recoverCatching { c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** What becomes of a contact saved to [t], in a line. */
fun syncWords(t: Target): String = when {
    t.local && !t.allowed -> "Your phone saves new contacts to a cloud account, so Android won't keep one only on the phone. Change the phone's default account to use this."
    t.local -> "Only on this phone. It isn't backed up, and your other devices won't see it."
    t.syncs == false -> "Sync is off for this account, so it stays on this phone until you turn it on."
    else -> "Backed up to ${t.detail ?: t.label}, and on every device signed in to it."
}

/**
 * The accounts a new contact can go to, one row each, with the chosen one marked, and
 * what saving there means under them. [surface] is the colour behind, for the gaps.
 */
@Composable
fun SaveToList(targets: List<Target>, chosen: String?, surface: androidx.compose.ui.graphics.Color, onChoose: (Target) -> Unit) {
    val context = LocalContext.current
    val pick = targets.firstOrNull { it.key == chosen }
    Column {
        targets.forEachIndexed { i, t ->
            val on = t.key == chosen
            Row(
                Modifier.fillMaxWidth().cell(i, targets.size, if (surface == Card) Raised else Card)
                    .press(listOfNotNull(t.label, t.detail).joinToString(" "), sink = 0.98f) { onChoose(t) }
                    .alpha(if (t.allowed) 1f else 0.5f).padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (t.local) Icons.PHONE else Icons.MAIL, size = 20.dp, color = if (on) White else Grey)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Say(t.detail ?: t.label, size = 16.sp, lines = 1)
                    Say(listOfNotNull(if (t.detail != null) t.label else null, if (t.isDefault) "phone's default" else null,
                        when { t.local -> "no sync"; t.syncs == false -> "sync off"; else -> "syncs" }).joinToString(" · "), size = 13.sp, color = Grey, lines = 1)
                }
                Radio(on)
            }
        }
        if (pick != null) {
            Say(syncWords(pick), Modifier.padding(start = 6.dp, top = 10.dp), size = 13.sp, color = if (pick.syncs == false) White else Grey)
            if (pick.syncs == false) Chip("Turn on sync", lead = Icons.REFRESH, modifier = Modifier.padding(top = 8.dp)) { openSync(context) }
        }
        // The phone itself, greyed out while Android refuses phone-only contacts.
        targets.firstOrNull { it.local && !it.allowed }?.let { t ->
            if (pick?.key != t.key) Say(syncWords(t), Modifier.padding(start = 6.dp, top = 10.dp), size = 13.sp, color = Faint)
            Chip("Phone's default account", lead = Icons.SETTINGS, modifier = Modifier.padding(top = 8.dp)) { openDefaultAccount(context) }
        }
    }
}

@Composable
private fun Radio(on: Boolean) {
    Box(
        Modifier.size(22.dp).clip(CircleShape).then(if (on) Modifier.background(Red) else Modifier.border(2.dp, Faint, CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (on) Box(Modifier.size(8.dp).clip(CircleShape).background(White)) }
}
