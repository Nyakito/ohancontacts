package com.ohansoftwares.ohancontacts.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.ohansoftwares.ohancontacts.Model
import com.ohansoftwares.ohancontacts.core.Birthdays
import com.ohansoftwares.ohancontacts.core.Group
import com.ohansoftwares.ohancontacts.core.Person
import com.ohansoftwares.ohancontacts.core.VCard
import java.time.LocalDate

/** The tools behind the ⋯ button. */
@Composable
fun ColumnScope.Tools(model: Model, onBirthdays: () -> Unit, onDuplicates: () -> Unit, onImport: () -> Unit, onExport: () -> Unit, onNewGroup: () -> Unit, onReminders: (Boolean) -> Unit) {
    val soon = remember(model.people) { Birthdays.upcoming(model.people, LocalDate.now()).count { it.inDays <= 30 } }
    val dupes = remember(model.people, model.notSame) { model.duplicates.size }
    Column(Modifier.card()) {
        Item("Birthdays", if (soon == 0) "None in the next month" else "$soon in the next month", onClick = onBirthdays) { Icon(Icons.CAKE, color = Grey) }
        Rule()
        Item("Birthday reminders", if (model.reminders) "A note at 9:00 on the day" else "Off", onClick = { onReminders(!model.reminders) }) {
            Toggle(model.reminders) { onReminders(it) }
        }
        if (model.reminders && model.autostart == false) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp).background(Raised, RoundedCornerShape(20.dp))
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Say("Turn on Autostart", size = 15.sp, weight = 500)
                    Say("HyperOS holds reminders back until OhanContacts may start by itself", size = 13.sp, color = Grey)
                }
                Spacer(Modifier.width(8.dp))
                Pill("Open") { model.openAutostart() }
            }
        }
        Rule()
        Item("Duplicates", if (dupes == 0) "None found" else "$dupes to look at", onClick = onDuplicates) { if (dupes > 0) LiveDot() else Icon(Icons.CHECK, color = Faint) }
        Rule()
        Item("New group", "A label such as Family or Work", onClick = onNewGroup) { Icon(Icons.PLUS, color = Grey) }
    }
    Spacer(Modifier.height(12.dp))
    Column(Modifier.card()) {
        Item(if (model.group != null) "Back up ${model.group!!.title}" else "Back up everyone", "One .vcf file with favourites, groups and birthdays. Any phone can read it", onClick = onExport) { Icon(Icons.SHARE, color = Grey) }
        Rule()
        Item("Restore or import", "Adds everyone in a .vcf file who isn't here yet", onClick = onImport) { Icon(Icons.DOWNLOAD, color = Grey) }
    }
}

/** Chips under the search box that narrow the list to one group. */
@Composable
fun GroupChips(model: Model) {
    // Only groups with people in them earn a chip; the Labels panel still lists every group.
    val shown = remember(model.people, model.groups) {
        model.groups.map { g -> g to model.people.count { g.has(it) } }.filter { it.second > 0 }
    }
    if (shown.isEmpty()) return
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
        item { Chip("All", model.group == null) { model.group = null } }
        items(shown, key = { it.first.title }) { (g, n) ->
            Chip("${g.title}  $n", model.group?.title == g.title) { model.group = if (model.group?.title == g.title) null else g }
        }
    }
}

@Composable
private fun Chip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.press(text, sink = 0.94f, onClick = onClick).background(if (on) White else Card, CircleShape).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Say(text, size = 14.sp, weight = 500, color = if (on) Black else Grey)
    }
}

/** A page over the list, with a back arrow. */
@Composable
private fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Black).statusBarsPadding().navigationBarsPadding()) {
        Header(title, onBack = onBack)
        content()
    }
}

@Composable
fun BirthdaysPage(model: Model, onBack: () -> Unit) = Page("Birthdays", onBack) {
    val list = remember(model.people) { Birthdays.upcoming(model.people, LocalDate.now()) }
    if (list.isEmpty()) { Empty("NO BIRTHDAYS", "Add a birthday when you edit a contact, and it shows here."); return@Page }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        items(list, key = { it.person.id }) { s ->
            val today = s.inDays == 0
            Row(Modifier.fillMaxWidth().press(s.person.name, sink = 0.98f) { onBack(); model.show(s.person) }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).then(if (today) Modifier.border(2.dp, White, CircleShape) else Modifier), contentAlignment = Alignment.Center) { Face(s.person, 46.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Say(s.person.name, size = 17.sp, lines = 1)
                    Say(listOfNotNull(s.turns?.let { "Turns $it" }, s.person.birthday!!.words().substringBeforeLast(" ${s.person.birthday!!.year}")).joinToString(" · "), size = 13.sp, color = Grey, lines = 1)
                }
                Say(Birthdays.whenText(s), size = 14.sp, weight = 500, color = if (s.inDays <= 7) White else Grey)
            }
        }
    }
}

@Composable
fun DuplicatesPage(model: Model, onBack: () -> Unit) = Page("Duplicates", onBack) {
    val list = remember(model.people, model.notSame) { model.duplicates }
    if (list.isEmpty()) { Empty("ALL TIDY", "No one seems to be saved twice."); return@Page }
    Say("Merging links them into one contact, the way Android does. Nothing is deleted, and every number and email is kept.",
        Modifier.padding(horizontal = 24.dp, vertical = 4.dp), size = 13.sp, color = Faint)
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(list, key = { m -> m.people.joinToString { it.lookup } }) { m ->
            Column(Modifier.card().padding(vertical = 8.dp)) {
                Caption(m.reason, Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp))
                m.people.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Face(p, 40.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Say(p.name, size = 16.sp, lines = 1)
                            Say((p.phones.map { it.number } + p.emails.map { it.address }).joinToString(" · ").ifEmpty { "No number" }, size = 13.sp, color = Grey, lines = 1)
                        }
                    }
                }
                Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("Not the same", Modifier.weight(1f), dark = true) { model.notTheSame(m) }
                    Pill("Merge", Modifier.weight(1f)) { model.merge(m) }
                }
            }
        }
    }
}

/** The groups a person is in: tap to add or remove. */
@Composable
fun ColumnScope.Labels(model: Model, p: Person, onNewGroup: () -> Unit) {
    if (model.groups.isEmpty()) Say("No groups yet.", color = Grey, modifier = Modifier.padding(bottom = 12.dp))
    else Column(Modifier.card().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
        model.groups.forEachIndexed { i, g ->
            if (i > 0) Rule()
            val on = g.has(p)
            Item(g.title, onClick = { model.setGroup(p, g, !on) }) { Toggle(on) { model.setGroup(p, g, it) } }
        }
    }
    Spacer(Modifier.height(12.dp))
    Pill("New group", Modifier.fillMaxWidth(), dark = true, onClick = onNewGroup)
}

/** Groups on a person's page, as small chips. */
@Composable
fun GroupLine(groups: List<Group>, p: Person, onEdit: () -> Unit) {
    val mine = groups.filter { it.has(p) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card().press("Groups", sink = 0.98f, onClick = onEdit).padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Say(if (mine.isEmpty()) "Add to a group" else mine.joinToString(" · ") { it.title }, size = 16.sp, lines = 2)
            Say("Groups", size = 13.sp, color = Grey)
        }
        Icon(Icons.EDIT, size = 20.dp, color = Grey)
    }
}

/**
 * A contact's QR code, drawn as dots on white so any camera reads it. It holds the
 * same vCard the Share button sends, so scanning it saves the contact.
 */
@Composable
fun ShareCard(p: Person, onSend: () -> Unit) {
    val matrix = remember(p) {
        runCatching {
            QRCodeWriter().encode(VCard.write(p), BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.CHARACTER_SET to "UTF-8"))
        }.getOrNull()
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (matrix != null) Box(
            Modifier.fillMaxWidth(0.82f).aspectRatio(1f).clip(RoundedCornerShape(28.dp)).background(White).padding(22.dp)
                .semantics { contentDescription = "QR code for ${p.name}" },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val n = matrix.width
                val cell = size.minDimension / n
                fun finder(x: Int, y: Int) = (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
                for (y in 0 until n) for (x in 0 until n) {
                    if (matrix.get(x, y) && !finder(x, y)) drawCircle(Color.Black, cell * 0.46f, Offset((x + 0.5f) * cell, (y + 0.5f) * cell))
                }
                // The three corner squares stay solid, rounded: scanners find the code by them.
                for ((fx, fy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) {
                    val o = Offset(fx * cell, fy * cell)
                    drawRoundRect(Color.Black, o + Offset(cell / 2, cell / 2), Size(cell * 6, cell * 6), CornerRadius(cell * 1.6f), style = Stroke(cell))
                    drawRoundRect(Color.Black, o + Offset(cell * 2, cell * 2), Size(cell * 3, cell * 3), CornerRadius(cell * 0.9f))
                }
            }
        } else Say("This contact is too big for a QR code. Send it as a file instead.", color = Grey, align = TextAlign.Center)
        Spacer(Modifier.height(14.dp))
        Say("Scan with any phone's camera to save ${p.name.substringBefore(' ')}.", size = 13.sp, color = Faint, align = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Pill("Send as a file", Modifier.fillMaxWidth(), onClick = onSend)
    }
}

/** A small text panel body: one field and a button. */
@Composable
fun NewGroup(onMake: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Field(name, { name = it }, "Name, like Family", autoFocus = true, onDone = { if (name.isNotBlank()) onMake(name) })
    Spacer(Modifier.height(16.dp))
    Pill("Make group", Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { onMake(name) }
}

