package com.ohansoftwares.ohancontacts

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ohansoftwares.ohancontacts.core.Draft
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
    /**
     * The person whose page is open, as id and lookup key. Sync and Android's joining of
     * duplicates can change a contact's id at any moment; the lookup key still finds it.
     */
    private var openKey by mutableStateOf<Pair<Long, String>?>(null)
    var note by mutableStateOf<String?>(null)

    val open: Person? get() = openKey?.let { (id, key) -> people.firstOrNull { it.lookup == key } ?: people.firstOrNull { it.id == id } }
    val isOpen get() = openKey != null

    fun show(p: Person) { openKey = p.id to p.lookup }
    fun close() { openKey = null }

    /** After a reload, find the open person again if their id and key both changed. */
    private suspend fun follow() {
        val k = openKey ?: return
        if (open != null) return
        val found = withContext(Dispatchers.IO) { runCatching { source.resolve(k.first, k.second) }.getOrNull() }
        openKey = found
    }
    val shown: List<Person> get() = People.search(people, query)
    val favourites: List<Person> get() = people.filter { it.starred }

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
            val list = withContext(Dispatchers.IO) { runCatching { source.load() }.getOrDefault(people) }
            people = list
            loaded = true
            follow()
        }
    }

    private fun write(done: String? = null, block: () -> Unit) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching(block).onFailure { Log.w("OhanContacts", "write failed", it) }.isSuccess }
            note = if (ok) done else "Couldn't save. Try again."
            reload()
        }
    }

    fun save(existing: Person?, d: Draft) {
        if (existing == null) scope.launch {
            val done = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = source.create(d) ?: error("no row")
                    source.load() to source.contactOf(raw)
                }.onFailure { Log.w("OhanContacts", "create failed", it) }.getOrNull()
            }
            if (done == null) note = "Couldn't save. Try again."
            else { people = done.first; loaded = true; openKey = done.second; note = "Saved"; follow() }
        } else {
            // Show the change at once; the reload after saving confirms it.
            val c = d.cleaned()
            people = People.sorted(people.map { if (it.id == existing.id) it.copy(name = c.name.ifEmpty { it.name }, phones = c.phones, emails = c.emails) else it })
            write("Saved") { source.update(existing, d) }
        }
    }

    fun delete(p: Person) { openKey = null; people = people.filter { it.id != p.id }; write("Deleted ${p.name}") { source.delete(p) } }
    fun star(p: Person) {
        people = people.map { if (it.id == p.id) it.copy(starred = !p.starred) else it }
        starWrite(p)
    }
    private fun starWrite(p: Person) = write(if (p.starred) "Removed from favourites" else "Added to favourites") { source.star(p, !p.starred) }

    // Reaching people. Calls go through the dialer, so this app never dials by itself.
    fun call(number: String) = go(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    fun message(number: String) = go(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))))
    fun email(address: String) = go(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:" + Uri.encode(address))))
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
