package com.ohansoftwares.ohancontacts.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohancontacts.Model
import com.ohansoftwares.ohancontacts.core.Draft
import com.ohansoftwares.ohancontacts.core.Email
import com.ohansoftwares.ohancontacts.core.People
import com.ohansoftwares.ohancontacts.core.Person
import com.ohansoftwares.ohancontacts.core.Phone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun App(model: Model, askNotify: ((Boolean) -> Unit) -> Unit) {
    var editing by remember { mutableStateOf<Person?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Person?>(null) }
    var choose by remember { mutableStateOf<Pair<Person, String>?>(null) } // person and action, when they have several numbers
    var tools by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<String?>(null) } // "birthdays", "duplicates" or "settings"
    var newGroup by remember { mutableStateOf(false) }
    var labels by remember { mutableStateOf<Person?>(null) }
    var sharing by remember { mutableStateOf<Person?>(null) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::import) }
    // Some phones ship without the system file picker; a file manager can still answer GET_CONTENT.
    val getFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { it?.let(model::import) }
    val everyone = { model.group?.let { g -> model.people.filter { p -> g.has(p) } } ?: model.people }
    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-vcard")) { uri ->
        uri?.let { model.export(it, everyone()) }
    }
    LaunchedEffect(model.note) { if (model.note != null) { delay(1600); model.note = null } }

    Box(Modifier.fillMaxSize().background(Black)) {
        AnimatedContent(
            model.open, label = "page",
            transitionSpec = {
                if (targetState != null) (slideInHorizontally { it / 3 } + fadeIn()) togetherWith fadeOut()
                else fadeIn() togetherWith (slideOutHorizontally { it / 3 } + fadeOut())
            },
            contentKey = { it?.id },
        ) { p ->
            if (p == null) ListPage(model, onAdd = { creating = true }, onTools = { tools = true }, onReach = { who, action ->
                when {
                    who.phones.isEmpty() -> model.note = "${who.name} has no number"
                    who.phones.size > 1 -> choose = who to action
                    action == "call" -> model.call(who.phones.first().number)
                    else -> model.message(who.phones.first().number)
                }
            })
            else PersonPage(model, p, onEdit = { editing = p }, onDelete = { deleting = p }, onChoose = { a -> choose = p to a }, onLabels = { labels = p }, onShare = { sharing = p })
        }
        if (model.isOpen) BackHandler { model.close() }

        AnimatedVisibility(page != null && !model.isOpen, enter = slideInHorizontally { it / 3 } + fadeIn(), exit = slideOutHorizontally { it / 3 } + fadeOut()) {
            when (page) {
                "birthdays" -> BirthdaysPage(model) { page = null }
                "duplicates" -> DuplicatesPage(model) { page = null }
                "settings" -> SettingsScreen(model, onReminders = { on ->
                    if (on) askNotify { ok -> if (ok) model.turnReminders(true) else model.note = "Notifications are off for OhanContacts" } else model.turnReminders(false)
                }) { page = null }
            }
        }
        if (page != null && !model.isOpen) BackHandler { page = null }

        AnimatedVisibility(
            model.note != null, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
            enter = fadeIn() + slideInVertically { -it }, exit = fadeOut() + slideOutVertically { -it },
        ) { Box(Modifier.clip(CircleShape).background(Raised).padding(horizontal = 18.dp, vertical = 10.dp)) { Say(model.note ?: "", size = 14.sp, weight = 500) } }

        val editOpen = creating || editing != null
        Panel(editOpen, onClose = { creating = false; editing = null }, title = if (editing != null) "Edit" else "New contact") {
            if (editOpen) Editor(remember(editing) { editing?.let(Draft::of) ?: Draft() }) { d ->
                model.save(editing, d); creating = false; editing = null
            }
        }
        Panel(deleting != null, onClose = { deleting = null }, title = "Delete?") {
            val p = deleting
            Say("${p?.name ?: ""} will be removed from this phone and from every account it is saved in.", color = Grey)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Keep", Modifier.weight(1f), dark = true) { deleting = null }
                Pill("Delete", Modifier.weight(1f), danger = true) { p?.let(model::delete); deleting = null }
            }
        }
        Panel(tools, onClose = { tools = false }) {
            Tools(model,
                onBirthdays = { tools = false; page = "birthdays" },
                onDuplicates = { tools = false; page = "duplicates" },
                onImport = {
                    tools = false
                    runCatching { pickFile.launch(arrayOf("text/x-vcard", "text/vcard", "text/directory", "text/plain", "application/octet-stream")) }
                        // Text only: "*/*" can land in the photo picker, which is no use for a .vcf.
                        .recoverCatching { getFile.launch("text/*") }
                        .onFailure { model.note = "Open a .vcf from your files app to add it" }
                },
                onExport = {
                    tools = false
                    val name = model.backupName()
                    runCatching { saveFile.launch(name) }.onFailure { model.exportToDownloads(name, everyone()) }
                },
                onNewGroup = { tools = false; newGroup = true },
                onSettings = { tools = false; page = "settings" })
        }
        Panel(model.incoming != null, onClose = { model.incoming = null }, title = "Add contacts?") {
            val (uri, n) = model.incoming ?: (null to 0)
            Say(if (n == 1) "1 contact in this file will be added to your phone." else "$n contacts in this file will be added to your phone.", color = Grey)
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("Not now", Modifier.weight(1f), dark = true) { model.incoming = null }
                Pill("Add", Modifier.weight(1f)) { uri?.let(model::import); model.incoming = null }
            }
        }
        Panel(labels != null, onClose = { labels = null }, title = "Groups") {
            val p = labels?.let { l -> model.people.firstOrNull { it.id == l.id } ?: l }
            if (p != null) Labels(model, p, onNewGroup = { newGroup = true })
        }
        Panel(newGroup, onClose = { newGroup = false }, title = "New group") {
            if (newGroup) NewGroup { model.createGroup(it); newGroup = false }
        }
        Panel(sharing != null, onClose = { sharing = null }, title = sharing?.name) {
            sharing?.let { p -> ShareCard(p) { model.share(p); sharing = null } }
        }
        Panel(choose != null, onClose = { choose = null }, title = when (choose?.second) { "call" -> "Call"; "message" -> "Message"; else -> "WhatsApp" }) {
            val (p, action) = choose ?: (null to "")
            p?.phones?.forEach { ph ->
                Item(ph.number, ph.label, onClick = {
                    when (action) { "call" -> model.call(ph.number); "message" -> model.message(ph.number); else -> model.whatsapp(ph.number) }
                    choose = null
                })
            }
        }
    }
}

// ---------- The list ----------

private sealed interface Row_ { val key: String }
private data class Head(val letter: String) : Row_ { override val key = "h$letter" }
private data class One(val p: Person) : Row_ { override val key = "p${p.id}" }
private data object Favs : Row_ { override val key = "favs" }

@Composable
private fun ListPage(model: Model, onAdd: () -> Unit, onTools: () -> Unit, onReach: (Person, String) -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val searching = model.query.isNotBlank()
    // Worked out only when the people, the search or the group change, never while scrolling.
    val shown = remember(model.visible, model.query, model.group) { model.shown }
    val hasFavourites = remember(model.visible) { model.visible.any { it.starred } }
    val letters = remember(model.visible) { People.letters(model.visible) }
    val rows = remember(shown, searching, hasFavourites, model.group) {
        buildList<Row_> {
            if (!searching && model.group == null && hasFavourites) add(Favs)
            var last = ""
            for (p in shown) {
                val s = People.section(p.name)
                if (!searching && s != last) { add(Head(s)); last = s }
                add(One(p))
            }
        }
    }
    val letterAt = remember(rows) { rows.withIndex().filter { it.value is Head }.associate { (it.value as Head).letter to it.index } }
    LaunchedEffect(model.query) { state.scrollToItem(0) }
    val keyboard = LocalSoftwareKeyboardController.current
    // Read in a flow, not in composition, so starting and stopping a fling doesn't redraw the page.
    LaunchedEffect(state) { snapshotFlow { state.isScrollInProgress }.collect { if (it) keyboard?.hide() } }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                DotText("Contacts", Modifier.weight(1f), size = 30.sp)
                if (model.loaded) Say("${model.visible.size}", color = Faint, size = 14.sp)
                Spacer(Modifier.width(12.dp))
                RoundButton(Icons.MORE, "Birthdays, duplicates, backup and settings", size = 44.dp, onClick = onTools)
            }
            Field(model.query, { model.query = it }, "Search names, numbers, email", Modifier.padding(horizontal = 16.dp), lead = Icons.SEARCH)
            GroupChips(model)
            Spacer(Modifier.height(8.dp))
            when {
                !model.loaded -> {}
                model.people.isEmpty() -> Empty("NO ONE YET", "Tap + to add your first contact.")
                model.visible.isEmpty() -> Empty("ALL HIDDEN", "Settings → Contacts to show picks whose contacts appear here.")
                shown.isEmpty() && model.group != null && !searching -> Empty("EMPTY GROUP", "Add people to ${model.group!!.title} from their page.")
                shown.isEmpty() -> Empty("NO MATCH", "No one matches “${model.query.trim()}”.")
                else -> LazyColumn(state = state, modifier = Modifier.fillMaxSize().imePadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 120.dp, end = 28.dp)) {
                    items(rows, key = { it.key }, contentType = { it::class }) { r ->
                        when (r) {
                            Favs -> FavouriteRow(model)
                            is Head -> Caption(r.letter, Modifier.padding(start = 24.dp, top = 18.dp, bottom = 6.dp))
                            is One -> Swipe(r.p, onCall = { onReach(r.p, "call") }, onMessage = { onReach(r.p, "message") }) {
                                PersonRow(r.p, highlight = if (searching) model.query else null) { keyboard?.hide(); model.show(r.p) }
                            }
                        }
                    }
                }
            }
        }
        if (!searching && model.group == null && model.visible.size > 12) {
            Scroller(letters, Modifier.align(Alignment.CenterEnd).padding(top = 160.dp, bottom = 120.dp)) { letter ->
                letterAt[letter]?.let { scope.launch { state.scrollToItem(it) } }
            }
        }
        RoundButton(Icons.PLUS, "New contact", Modifier.align(Alignment.BottomEnd).navigationBarsPadding().imePadding().padding(24.dp), on = true, size = 64.dp, onClick = onAdd)
    }
}

@Composable
private fun FavouriteRow(model: Model) {
    val favourites = remember(model.visible) { model.favourites }
    Column {
        Caption("Favourites", Modifier.padding(start = 24.dp, top = 12.dp, bottom = 10.dp))
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(favourites, key = { it.id }) { p ->
                Column(Modifier.width(76.dp).press(p.name, sink = 0.94f) { model.show(p) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Face(p, 68.dp)
                    Spacer(Modifier.height(8.dp))
                    Say(p.name.substringBefore(' '), size = 13.sp, color = Grey, align = TextAlign.Center, lines = 1)
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * Swipe right to call, left to message. The icon behind fills in once you've gone far
 * enough, with a tick, and letting go there does it; short of that the row springs back.
 */
@Composable
private fun Swipe(p: Person, onCall: () -> Unit, onMessage: () -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val x = remember { androidx.compose.animation.core.Animatable(0f) }
    val tick = rememberTick()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val far = with(density) { 96.dp.toPx() }
    var armed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        if (x.value != 0f) {
            val right = x.value > 0
            Row(Modifier.matchParentSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (right) Arrangement.Start else Arrangement.End) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (armed) White else Raised), contentAlignment = Alignment.Center) {
                    Icon(if (right) Icons.PHONE else Icons.MESSAGE, size = 20.dp, color = if (armed) Black else Grey)
                }
            }
        }
        Box(Modifier.fillMaxWidth().graphicsLayer { translationX = x.value }.background(Black)
            .pointerInput(p.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val v = x.value
                        if (armed) { if (v > 0) onCall() else onMessage() }
                        armed = false
                        scope.launch { x.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 500f)) }
                    },
                    onDragCancel = { armed = false; scope.launch { x.animateTo(0f) } },
                ) { change, dx ->
                    change.consume()
                    // Past the mark it drags heavier, so it's clear you've gone far enough.
                    val next = x.value + if (kotlin.math.abs(x.value) > far) dx / 3 else dx
                    scope.launch { x.snapTo(next.coerceIn(-far * 2, far * 2)) }
                    val now = kotlin.math.abs(next) > far
                    if (now != armed) { armed = now; if (now) tick(true) }
                }
            }) { content() }
    }
}

@Composable
private fun PersonRow(p: Person, highlight: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().press(p.name, sink = 0.98f, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Face(p, 46.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Say(p.name, size = 17.sp, lines = 1)
            // While searching, show what matched when it wasn't the name.
            if (highlight != null && !People.fold(p.name).contains(People.fold(highlight.trim()))) {
                val hit = p.phones.firstOrNull { People.numberMatches(highlight, it.number) }?.number ?: p.emails.firstOrNull()?.address
                if (hit != null) Say(hit, size = 13.sp, color = Grey, lines = 1)
            }
        }
        if (p.starred) Icon(Icons.STAR, size = 16.dp, color = Faint)
    }
}

/** The A to Z strip: tap or drag to jump; the letter under your finger shows big. */
@Composable
private fun Scroller(letters: List<String>, modifier: Modifier, onLetter: (String) -> Unit) {
    var height by remember { mutableIntStateOf(1) }
    var active by remember { mutableStateOf<String?>(null) }
    val tick = rememberTick()
    fun pick(y: Float) {
        val i = (y / height * letters.size).toInt().coerceIn(0, letters.lastIndex)
        val l = letters[i]
        if (l != active) { active = l; tick(false); onLetter(l) }
    }
    Box(modifier) {
        Column(
            Modifier.align(Alignment.CenterEnd).width(28.dp).fillMaxHeight().onSizeChanged { height = it.height.coerceAtLeast(1) }
                .pointerInput(letters) {
                    detectVerticalDragGestures(onDragStart = { pick(it.y) }, onDragEnd = { active = null }, onDragCancel = { active = null }) { c, _ -> pick(c.position.y) }
                }
                .pointerInput(letters) { detectTapGestures(onPress = { pick(it.y); tryAwaitRelease(); active = null }) },
            verticalArrangement = Arrangement.SpaceEvenly, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            letters.forEach { DotText(it, size = 11.sp, color = if (it == active) White else Faint) }
        }
        if (active != null) {
            Box(Modifier.align(Alignment.Center).padding(end = 120.dp).size(88.dp).clip(CircleShape).background(White), contentAlignment = Alignment.Center) {
                DotText(active!!, size = 48.sp, color = Black)
            }
        }
    }
}

// ---------- One person ----------

@Composable
private fun PersonPage(model: Model, p: Person, onEdit: () -> Unit, onDelete: () -> Unit, onChoose: (String) -> Unit, onLabels: () -> Unit, onShare: () -> Unit) {
    val first = p.phones.firstOrNull()
    fun reach(action: String, single: (String) -> Unit) { if (p.phones.size > 1) onChoose(action) else first?.let { single(it.number) } }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.BACK, "Back", size = 44.dp) { model.close() }
            Spacer(Modifier.weight(1f))
            RoundButton(Icons.SHARE, "Share", size = 44.dp, onClick = onShare)
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.STAR, if (p.starred) "Remove from favourites" else "Add to favourites", size = 44.dp, on = p.starred) { model.star(p) }
            Spacer(Modifier.width(8.dp))
            RoundButton(Icons.EDIT, "Edit", size = 44.dp, onClick = onEdit)
        }
        Spacer(Modifier.height(12.dp))
        Face(p, 132.dp, Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(18.dp))
        Say(p.name, Modifier.fillMaxWidth().padding(horizontal = 24.dp), size = 30.sp, weight = 500, align = TextAlign.Center, lines = 2)
        first?.let { Say("${it.label} · ${it.number}", Modifier.fillMaxWidth().padding(top = 4.dp), size = 14.sp, color = Grey, align = TextAlign.Center) }
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Action(Icons.PHONE, "Call", enabled = first != null) { reach("call", model::call) }
            Action(Icons.MESSAGE, "Message", enabled = first != null) { reach("message", model::message) }
            Action(Icons.MAIL, "Email", enabled = p.emails.isNotEmpty()) { p.emails.firstOrNull()?.let { model.email(it.address) } }
            if (model.hasWhatsApp) Action(Icons.WHATSAPP, "WhatsApp", enabled = first != null) { reach("whatsapp", model::whatsapp) }
        }
        Spacer(Modifier.height(28.dp))
        if (p.phones.isNotEmpty()) {
            Caption("Phone", Modifier.padding(start = 28.dp, bottom = 8.dp))
            Column(Modifier.padding(horizontal = 16.dp).card()) {
                p.phones.forEachIndexed { i, ph ->
                    if (i > 0) Rule()
                    Row(Modifier.fillMaxWidth().press(sink = 0.98f, onLongClick = { model.copy(ph.number) }) { model.call(ph.number) }.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Say(ph.number, size = 17.sp); Say(ph.label, size = 13.sp, color = Grey) }
                        RoundButton(Icons.MESSAGE, "Message ${ph.number}", size = 40.dp) { model.message(ph.number) }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        if (p.emails.isNotEmpty()) {
            Caption("Email", Modifier.padding(start = 28.dp, bottom = 8.dp))
            Column(Modifier.padding(horizontal = 16.dp).card()) {
                p.emails.forEachIndexed { i, e ->
                    if (i > 0) Rule()
                    Item(e.address, e.label, onClick = { model.email(e.address) })
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        p.birthday?.let { b ->
            val today = java.time.LocalDate.now()
            val inDays = b.daysUntil(today)
            Caption("Birthday", Modifier.padding(start = 28.dp, bottom = 8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp).card().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Say(b.words(), size = 17.sp)
                    Say(listOfNotNull(b.turns(today)?.let { "Turns $it" }, when (inDays) { 0 -> "today"; 1 -> "tomorrow"; else -> "in $inDays days" }).joinToString(" "), size = 13.sp, color = if (inDays <= 7) White else Grey)
                }
                Icon(Icons.CAKE, color = if (inDays == 0) White else Faint)
            }
            Spacer(Modifier.height(18.dp))
        }
        GroupLine(model.groups, p, onLabels)
        Spacer(Modifier.height(18.dp))
        Say("Hold a number to copy it.", Modifier.fillMaxWidth(), size = 13.sp, color = Faint, align = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Pill("Delete contact", Modifier.fillMaxWidth().padding(horizontal = 16.dp), dark = true, onClick = onDelete)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Action(icon: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RoundButton(icon, label, size = 60.dp, enabled = enabled, onClick = onClick)
        Spacer(Modifier.height(8.dp))
        Say(label, size = 13.sp, color = if (enabled) Grey else Faint)
    }
}

/** A contact's photo, or their initials in dots on a dark circle. */
@Composable
fun Face(p: Person, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Rows come and go as you scroll: a photo seen once is drawn again straight from memory.
    val photo by produceState(p.photo?.let(Photos::get), p.photo) {
        val uri = p.photo ?: return@produceState
        if (value == null) value = withContext(Dispatchers.IO) { Photos.load(context, uri) }
    }
    Box(modifier.size(size).clip(CircleShape).background(Raised), contentAlignment = Alignment.Center) {
        val img = photo
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else DotText(People.initials(p.name), size = (size.value * 0.36f).sp, color = if (p.starred) White else Grey)
    }
}

/** Contact photos decoded once and kept, up to about 8 MB. */
private object Photos {
    private val cache = object : android.util.LruCache<String, ImageBitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }

    fun get(uri: String): ImageBitmap? = cache.get(uri)

    fun load(context: android.content.Context, uri: String): ImageBitmap? {
        cache.get(uri)?.let { return it }
        val bitmap = runCatching { context.contentResolver.openInputStream(Uri.parse(uri))?.use { BitmapFactory.decodeStream(it) } }.getOrNull() ?: return null
        bitmap.prepareToDraw() // upload to the GPU now, not on the frame that first shows it
        return bitmap.asImageBitmap().also { cache.put(uri, it) }
    }
}

// ---------- Editing ----------

@Composable
private fun Editor(start: Draft, onSave: (Draft) -> Unit) {
    var d by remember(start) { mutableStateOf(start) }
    var problem by remember { mutableStateOf<String?>(null) }
    Column(Modifier.verticalScroll(rememberScrollState()).widthIn(max = 600.dp)) {
        Caption("Name", Modifier.padding(start = 6.dp, bottom = 8.dp))
        // A new contact starts typing straight into the name.
        Field(d.name, { d = d.copy(name = it); problem = null }, "Full name", autoFocus = start.name.isEmpty() && start.phones.all { it.number.isEmpty() })
        Spacer(Modifier.height(16.dp))
        Caption("Phone", Modifier.padding(start = 6.dp, bottom = 8.dp))
        d.phones.forEachIndexed { i, ph ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Field(ph.number, { v -> d = d.copy(phones = d.phones.toMutableList().also { it[i] = ph.copy(number = v) }); problem = null }, "Number", Modifier.weight(1f), keyboard = KeyboardType.Phone)
                if (d.phones.size > 1) { Spacer(Modifier.width(8.dp)); RoundButton(Icons.CLOSE, "Remove number", size = 44.dp) { d = d.copy(phones = d.phones.filterIndexed { k, _ -> k != i }) } }
            }
        }
        Say("+ Add another number", Modifier.press(sink = 0.97f) { d = d.copy(phones = d.phones + Phone("")) }.padding(6.dp), color = Grey, size = 14.sp)
        Spacer(Modifier.height(12.dp))
        Caption("Email", Modifier.padding(start = 6.dp, bottom = 8.dp))
        d.emails.forEachIndexed { i, e ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Field(e.address, { v -> d = d.copy(emails = d.emails.toMutableList().also { it[i] = e.copy(address = v) }); problem = null }, "Email", Modifier.weight(1f), keyboard = KeyboardType.Email)
                Spacer(Modifier.width(8.dp)); RoundButton(Icons.CLOSE, "Remove email", size = 44.dp) { d = d.copy(emails = d.emails.filterIndexed { k, _ -> k != i }) }
            }
        }
        Say("+ Add an email", Modifier.press(sink = 0.97f) { d = d.copy(emails = d.emails + Email("")) }.padding(6.dp), color = Grey, size = 14.sp)
        Spacer(Modifier.height(12.dp))
        Caption("Birthday", Modifier.padding(start = 6.dp, bottom = 8.dp))
        Field(d.birthday, { d = d.copy(birthday = it); problem = null }, "Like 14 March, or 14 March 1990")
        Spacer(Modifier.height(16.dp))
        problem?.let { Say(it, color = Red, size = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp)) }
        Pill("Save", Modifier.fillMaxWidth()) { val why = d.problem(); if (why != null) problem = why else onSave(d) }
    }
}

@Composable
fun Permission(refused: Boolean, onAsk: () -> Unit) {
    Column(Modifier.fillMaxSize().background(Black).statusBarsPadding().navigationBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
        DotText("Contacts", size = 40.sp)
        Spacer(Modifier.height(16.dp))
        Say("OhanContacts shows and edits the contacts already on your phone. Nothing leaves the phone: the app has no internet access.", color = Grey, size = 17.sp)
        if (refused) { Spacer(Modifier.height(12.dp)); Say("Access was refused. Allow Contacts in the app's settings.", color = Red, size = 15.sp) }
        Spacer(Modifier.height(28.dp))
        Pill(if (refused) "Open settings" else "Allow access", Modifier.fillMaxWidth(), onClick = onAsk)
    }
}
