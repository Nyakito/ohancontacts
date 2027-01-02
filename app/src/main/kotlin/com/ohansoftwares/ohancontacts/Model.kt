package com.ohansoftwares.ohancontacts

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import com.ohansoftwares.ohancontacts.core.Birthdays
import com.ohansoftwares.ohancontacts.core.Sources
import com.ohansoftwares.ohancontacts.core.Birthday
import com.ohansoftwares.ohancontacts.core.Draft
import com.ohansoftwares.ohancontacts.core.Duplicates
import com.ohansoftwares.ohancontacts.core.Group
import com.ohansoftwares.ohancontacts.core.VCard
import java.io.File
import com.ohansoftwares.ohancontacts.core.Labels
import com.ohansoftwares.ohancontacts.core.People
import com.ohansoftwares.ohancontacts.core.Person
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The list, the search, the person open, and every action on them. */
class Model(private val context: Context, private val source: Source, private val scope: CoroutineScope) {
    var people by mutableStateOf<List<Person>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
    var groups by mutableStateOf<List<Group>>(emptyList())
        private set
    /** The group the list is narrowed to, or null for everyone. */
    var group by mutableStateOf<Group?>(null)
    /** Duplicate sets you said are different people, by their ids, so they stay hidden. */
    private val prefs = context.getSharedPreferences("contacts", Context.MODE_PRIVATE)
    var notSame by mutableStateOf(prefs.getStringSet("notSame", emptySet())!!.toSet())
        private set
    /**
     * The person whose page is open, as id and lookup key. Sync and Android's joining of
     * duplicates can change a contact's id at any moment; the lookup key still finds it.
     */
    private var openKey by mutableStateOf<Pair<Long, String>?>(null)
    var note by mutableStateOf<String?>(null)

    val open: Person? get() = openKey?.let { (id, key) -> people.firstOrNull { it.lookup == key } ?: people.firstOrNull { it.id == id } }
    val isOpen get() = openKey != null

    fun show(p: Person) { openKey = p.id to p.lookup }
    /** From a birthday note: open them once the list has them. */
    fun show(id: Long, lookup: String) { query = ""; group = null; openKey = id to lookup }

    var reminders by mutableStateOf(Reminders.on(context))
        private set
    fun turnReminders(on: Boolean) { reminders = on; Reminders.turn(context, on) }
    var autostart by mutableStateOf(Hyper.autostart(context))
        private set
    fun recheck() { autostart = Hyper.autostart(context) }
    fun openAutostart() = Hyper.openAutostart(context)
    fun close() { openKey = null }

    /** A new contact another app asked for (the dialer's Create new contact), filled in. */
    var asked by mutableStateOf<Draft?>(null)

    /** Opens the contact another app pointed at, such as a tap in the dialer. */
    fun show(uri: Uri) = scope.launch {
        val key = withContext(Dispatchers.IO) { runCatching { source.find(uri) }.getOrNull() }
        if (key == null) note = "That contact isn't on this phone any more" else show(key.first, key.second)
    }

    /** After a reload, find the open person again if their id and key both changed. */
    private suspend fun follow() {
        val k = openKey ?: return
        if (open != null) return
        val found = withContext(Dispatchers.IO) { runCatching { source.resolve(k.first, k.second) }.getOrNull() }
        openKey = found
    }
    /** Accounts whose contacts the list leaves out (Settings → Contacts to show). */
    // The demo keeps its own, so trying it never hides anyone's real contacts.
    private val hiddenKey = if (source is PhoneContacts) "hiddenSources" else "demoHiddenSources"
    var hidden by mutableStateOf(prefs.getStringSet(hiddenKey, emptySet())!!.toSet())
        private set
    /** Everyone the list shows: [people] less the hidden accounts. */
    var visible by mutableStateOf<List<Person>>(emptyList())
        private set
    /** Every account holding contacts, with how many, most first. */
    var sources by mutableStateOf<List<Pair<String, Int>>>(emptyList())
        private set
    /** Each account's name for Settings, and its account name where two would read the same. */
    var sourceLabels by mutableStateOf<Map<String, Pair<String, String?>>>(emptyMap())
        private set
    /** Worked out off the main thread after each load: these walk all of [people]. */
    private var found by mutableStateOf<List<Duplicates.Match>>(emptyList())
    var soonBirthdays by mutableStateOf(0)
        private set

    val shown: List<Person> get() = People.search(group?.let { g -> visible.filter { g.has(it) } } ?: visible, query)
    val duplicates: List<Duplicates.Match> get() = found.filter { key(it) !in notSame }
    private fun key(m: Duplicates.Match) = m.people.map { it.lookup }.sorted().joinToString("|")
    val favourites: List<Person> get() = visible.filter { it.starred }

    private fun labels(keys: List<String>): Map<String, Pair<String, String?>> {
        val plain = keys.associateWith { SourceNames.label(context, it) }
        val twice = plain.values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        return plain.mapValues { (k, l) -> l to Sources.name(k).ifEmpty { null }?.takeIf { l in twice || Sources.type(k) == "com.google" } }
    }

    /** The accounts a new contact can go to (Settings → Save new contacts to). */
    var targets by mutableStateOf<List<Target>>(emptyList())
        private set
    // The demo keeps its own, so trying it never changes where real contacts go.
    private val saveKey = if (source is PhoneContacts) "saveTo" else "demoSaveTo"
    /** The account picked for new contacts, or null for the phone's default. */
    var saveTo by mutableStateOf(prefs.getString(saveKey, null))
        private set

    /** Where the next new contact goes: the pick if it's still there and allowed, else the phone's default. */
    val saveTarget: Target? get() = targets.firstOrNull { it.key == saveTo && it.allowed } ?: targets.firstOrNull { it.isDefault } ?: targets.firstOrNull { it.allowed }

    fun chooseSaveTo(t: Target) {
        if (!t.allowed) return
        saveTo = t.key
        prefs.edit().putString(saveKey, t.key).apply()
    }

    /** Again after Settings, where sync or the phone's default account may have changed. */
    fun refreshTargets() = scope.launch {
        val ts = withContext(Dispatchers.IO) { runCatching { source.targets() }.getOrDefault(targets) }
        targets = ts
        val pick = saveTo
        if (pick != null && ts.isNotEmpty() && ts.none { it.key == pick && it.allowed }) {
            saveTo = null
            prefs.edit().remove(saveKey).apply()
            note = "That account is gone. New contacts go to ${ts.firstOrNull { it.isDefault }?.let { it.detail ?: it.label } ?: "the phone's default"}"
        }
    }

    /** Shows or hides one account's contacts; the last one shown stays. */
    fun toggleSource(key: String) {
        val next = Sources.toggle(sources.map { it.first }, hidden, key)
        if (next == hidden) { note = "Keep at least one on"; return }
        hidden = next
        prefs.edit().putStringSet(hiddenKey, next).apply()
        val all = people
        scope.launch { visible = withContext(Dispatchers.Default) { Sources.visible(all, next) } }
    }

    private var reloading: Job? = null

    fun start() {
        source.watch { reload(debounce = true) }
        reload()
    }

    fun stop() = source.unwatch()

    fun reload(debounce: Boolean = false) {
        reloading?.cancel()
        reloading = scope.launch {
            if (debounce) delay(250)
            val (list, gs) = withContext(Dispatchers.IO) { runCatching { source.load() }.getOrDefault(people) to runCatching { source.groups() }.getOrDefault(groups) }
            val hide = hidden
            // The list first: everything else waits until it is on screen.
            val shownNow = withContext(Dispatchers.Default) { Sources.visible(list, hide) }
            people = list
            visible = shownNow
            groups = gs
            group = group?.let { g -> gs.firstOrNull { it.title == g.title } }
            loaded = true
            follow()
            // Then what only the ⋯ menu and Settings need: these walk all of [people].
            val (counts, dupes, soon) = withContext(Dispatchers.Default) {
                Triple(Sources.counts(list), Duplicates.find(list), Birthdays.upcoming(list, java.time.LocalDate.now()).count { it.inDays <= 30 })
            }
            sources = counts
            found = dupes
            soonBirthdays = soon
            sourceLabels = withContext(Dispatchers.IO) { labels(counts.map { it.first }) }
            refreshTargets()
            // Shortcuts and the widget show real favourites, never the demo's.
            if (source is PhoneContacts) withContext(Dispatchers.IO) {
                runCatching { Favourites.shortcuts(context, list) }
                runCatching { Favourites.widgets(context, list) }
            }
        }
    }

    private fun write(done: String? = null, block: () -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching(block).onFailure { Log.w("OhanContacts", "write failed", it) }.isSuccess }
            note = if (ok) done else "Couldn't save. Try again."
            reload()
        }
    }

    fun save(existing: Person?, d: Draft, photo: PhotoEdit = PhotoEdit.Keep) {
        if (existing == null) scope.launch {
            var photoFailed = false
            val done = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = source.create(d) ?: error("no row")
                    // A photo that won't save doesn't undo the contact.
                    if (photo is PhotoEdit.Set) runCatching { source.photo(null, raw, photo.jpeg) }
                        .onFailure { photoFailed = true; Log.w("OhanContacts", "photo failed", it) }
                    source.contactOf(raw) ?: error("no contact")
                }.onFailure { Log.w("OhanContacts", "create failed", it) }.getOrNull()
            }
            if (done == null) { note = "Couldn't save. Try again."; return@launch }
            // Open the new contact straight from the draft; the full reload catches up behind it.
            val c = d.cleaned()
            val made = Person(done.first, done.second, c.name.ifEmpty { c.phones.firstOrNull()?.number ?: c.emails.firstOrNull()?.address.orEmpty() },
                c.phones, c.emails, added = System.currentTimeMillis(), birthday = Birthday.parse(c.birthday))
            people = People.sorted(people + made)
            openKey = done
            note = if (photoFailed) "Saved, but not the photo" else "Saved"
            reload()
        } else {
            // Show the change at once; the reload after saving confirms it.
            val c = d.cleaned()
            people = People.sorted(people.map { if (it.id == existing.id) it.copy(name = c.name.ifEmpty { it.name }, phones = c.phones, emails = c.emails, birthday = Birthday.parse(c.birthday)) else it })
            scope.launch {
                var photoFailed = false
                val ok = withContext(Dispatchers.IO) {
                    // The photo first: saving the name can give the contact a new id. A photo
                    // that won't save doesn't undo the rest of the edit.
                    if (photo != PhotoEdit.Keep) runCatching { source.photo(existing, null, (photo as? PhotoEdit.Set)?.jpeg) }
                        .onFailure { photoFailed = true; Log.w("OhanContacts", "photo failed", it) }
                    runCatching { source.update(existing, d) }.onFailure { Log.w("OhanContacts", "write failed", it) }.isSuccess
                }
                note = when { !ok -> "Couldn't save. Try again."; photoFailed -> "Saved, but not the photo"; else -> "Saved" }
                reload()
            }
        }
    }

    fun delete(p: Person) { openKey = null; people = people.filter { it.id != p.id }; write("Deleted ${p.name}") { source.delete(p) } }
    fun star(p: Person) {
        people = people.map { if (it.id == p.id) it.copy(starred = !p.starred) else it }
        starWrite(p)
    }
    private fun starWrite(p: Person) = write(if (p.starred) "Removed from favourites" else "Added to favourites") { source.star(p, !p.starred) }

    fun setGroup(p: Person, g: Group, on: Boolean) {
        people = people.map { if (it.id == p.id) it.copy(groups = if (on) it.groups + g.ids.first() else it.groups - g.ids) else it }
        write(if (on) "Added to ${g.title}" else "Removed from ${g.title}") { source.setGroup(p, g, on) }
    }

    fun createGroup(title: String) {
        val t = title.trim()
        if (t.isEmpty() || groups.any { it.title.equals(t, true) }) return
        write("Made $t") { source.createGroup(t) }
    }

    fun merge(m: Duplicates.Match) = write("Merged ${m.people.size} into one") { source.merge(m.people) }

    fun notTheSame(m: Duplicates.Match) {
        notSame = notSame + key(m)
        prefs.edit().putStringSet("notSame", notSame).apply()
    }

    /** Reads a .vcf the person picked and adds everyone in it. */
    fun import(uri: Uri) = scope.launch {
        val n = withContext(Dispatchers.IO) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                val drafts = VCard.read(text).filter { it.problem() == null }
                // People already on the phone are left alone, so the same file can be opened twice.
                val fresh = drafts.filterNot { Duplicates.already(it, people) }
                fresh.forEach { source.create(it) }
                fresh.size to drafts.size - fresh.size
            }.onFailure { Log.w("OhanContacts", "import failed", it) }.getOrNull()
        }
        note = when {
            n == null -> "Couldn't read that file"
            n.first == 0 && n.second == 0 -> "No contacts in that file"
            n.first == 0 -> "Everyone in that file is already here"
            n.second == 0 -> if (n.first == 1) "Added 1 contact" else "Added ${n.first} contacts"
            else -> "Added ${n.first}, ${n.second} already here"
        }
        reload()
    }

    /** A .vcf opened from another app, waiting for a yes: the file and how many people are in it. */
    var incoming by mutableStateOf<Pair<Uri, Int>?>(null)

    /** Reads a file opened from elsewhere and asks before adding anyone. */
    fun peek(uri: Uri) = scope.launch {
        val n = withContext(Dispatchers.IO) {
            runCatching { VCard.read(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }).count { it.problem() == null } }
                .onFailure { Log.w("OhanContacts", "peek failed", it) }.getOrNull()
        }
        when (n) { null -> note = "Couldn't read that file"; 0 -> note = "No contacts in that file"; else -> incoming = uri to n }
    }

    /** The titles of the groups someone is in, for a backup. */
    private fun titles(p: Person) = groups.filter { it.has(p) }.map { it.title }

    /** "Contacts 2026-12-30.vcf" for everyone, or the group's name. */
    fun backupName(): String = (group?.title ?: "Contacts") + " " + java.time.LocalDate.now() + ".vcf"

    /** For phones with no file picker: saves the .vcf straight into Downloads. */
    fun exportToDownloads(name: String, who: List<Person>) = scope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/x-vcard")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val cr = context.contentResolver
                val uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)!!
                cr.openOutputStream(uri, "wt")!!.use { it.write(VCard.write(who, ::titles).toByteArray(Charsets.UTF_8)) }
                cr.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            }.onFailure { Log.w("OhanContacts", "download save failed", it) }.isSuccess
        }
        note = if (ok) "Saved ${who.size} to Downloads" else "Couldn't save the file"
    }

    /** Writes everyone, or one group, to a .vcf where the person chose. */
    fun export(uri: Uri, who: List<Person>) = scope.launch {
        val ok = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(VCard.write(who, ::titles).toByteArray(Charsets.UTF_8)) } }.isSuccess
        }
        note = if (ok) "Saved ${who.size} contacts" else "Couldn't save the file"
    }

    /** Sends one contact as a .vcf through whatever app the person picks. */
    fun share(p: Person) {
        val dir = File(context.cacheDir, "share").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, (p.name.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim().ifEmpty { "Contact" }) + ".vcf")
        f.writeText(VCard.write(p))
        val uri = FileProvider.getUriForFile(context, context.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/x-vcard").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        go(Intent.createChooser(send, "Share ${p.name}"))
    }

    // Reaching people. Calls go through the dialer, so this app never dials by itself.
    fun call(number: String) = go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    fun message(number: String) = go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))
    fun email(address: String) = go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(address))))
    /** The number to open WhatsApp on: the one labelled WhatsApp, or the only one there is. */
    fun whatsappNumber(p: Person): String? = (Labels.whatsapp(p.phones) ?: p.phones.singleOrNull())?.number

    fun whatsapp(number: String) {
        val d = People.digits(number)
        val i = if (number.trim().startsWith("+")) Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$d"))
        else Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
        go(i.setPackage(WHATSAPP))
    }

    val hasWhatsApp: Boolean by lazy { runCatching { context.packageManager.getPackageInfo(WHATSAPP, 0); true }.getOrDefault(false) }

    fun copy(text: String) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Contact", text))
        note = "Copied"
    }

    private fun go(i: Intent) {
        try { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: ActivityNotFoundException) { note = "No app on this phone can do that" }
    }

    companion object { const val WHATSAPP = "com.whatsapp" }
}

/** What the edit panel did to the photo. */
sealed interface PhotoEdit {
    data object Keep : PhotoEdit
    data object Remove : PhotoEdit
    /** A new photo, already a small square JPEG. */
    class Set(val jpeg: ByteArray) : PhotoEdit
}
