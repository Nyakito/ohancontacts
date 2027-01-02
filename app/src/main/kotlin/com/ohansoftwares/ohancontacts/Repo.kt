package com.ohansoftwares.ohancontacts

import android.content.ContentProviderOperation
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract.CommonDataKinds.Email as CEmail
import android.provider.ContactsContract.CommonDataKinds.Phone as CPhone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.GroupMembership
import android.provider.ContactsContract.AggregationExceptions
import android.provider.ContactsContract.Groups
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import android.provider.ContactsContract
import com.ohansoftwares.ohancontacts.core.Sources
import com.ohansoftwares.ohancontacts.core.Birthday
import com.ohansoftwares.ohancontacts.core.Draft
import com.ohansoftwares.ohancontacts.core.Group
import com.ohansoftwares.ohancontacts.core.Email
import com.ohansoftwares.ohancontacts.core.People
import com.ohansoftwares.ohancontacts.core.Person
import com.ohansoftwares.ohancontacts.core.Phone

/** Where contacts come from: the phone's own database, or made-up people for screenshots. */
interface Source {
    fun load(): List<Person>
    /** Saves a new contact; returns its raw contact id. */
    fun create(d: Draft): Long?
    /** The contact (id and lookup key) a raw contact belongs to now. */
    fun contactOf(raw: Long): Pair<Long, String>? = null
    /** Finds a contact again after its id changed, from its old id and lookup key. */
    fun resolve(id: Long, lookup: String): Pair<Long, String>? = null
    fun update(p: Person, d: Draft)
    fun delete(p: Person)
    fun star(p: Person, on: Boolean)
    fun groups(): List<Group> = emptyList()
    fun createGroup(title: String) {}
    fun setGroup(p: Person, g: Group, on: Boolean) {}
    /** Joins people into one contact, the way Android links duplicates. Nothing is deleted. */
    fun merge(people: List<Person>) {}
    /**
     * Sets a contact's photo, a square JPEG, or takes it away when [jpeg] is null. A new
     * contact passes the raw contact [create] gave back; an existing one passes [p].
     */
    fun photo(p: Person?, raw: Long?, jpeg: ByteArray?) {}
    /** The contact another app means by a contacts address (a contact, raw contact or data row). */
    fun find(uri: android.net.Uri): Pair<Long, String>? = null
    /** The accounts a new contact can be saved to, the phone's default first. */
    fun targets(): List<Target> = emptyList()
    fun watch(onChange: () -> Unit) {}
    fun unwatch() {}
}

/** The phone's contacts, across every account, through ContactsContract. */
/**
 * An account a new contact can go to. [syncs] is whether Android syncs its contacts (null when
 * it doesn't apply); [allowed] is false for the phone itself while the phone's default is a cloud
 * account, because Android then refuses contacts kept only on the phone.
 */
data class Target(val key: String, val label: String, val detail: String?, val syncs: Boolean?, val allowed: Boolean, val isDefault: Boolean, val local: Boolean)

class PhoneContacts(context: Context) : Source {
    private val ctx = context.applicationContext
    private val cr: ContentResolver = context.contentResolver
    private val res = context.resources
    private var observer: ContentObserver? = null

    override fun load(): List<Person> {
        val phones = HashMap<Long, MutableList<Phone>>()
        cr.query(CPhone.CONTENT_URI, arrayOf(CPhone.CONTACT_ID, CPhone.NUMBER, CPhone.TYPE, CPhone.LABEL), null, null, CPhone._ID)?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(1) ?: continue
                val label = CPhone.getTypeLabel(res, c.getInt(2), c.getString(3)).toString()
                val list = phones.getOrPut(c.getLong(0)) { mutableListOf() }
                // The same number from two accounts is shown once.
                if (list.none { People.digits(it.number).takeLast(9) == People.digits(number).takeLast(9) }) list += Phone(number, label)
            }
        }
        val emails = HashMap<Long, MutableList<Email>>()
        cr.query(CEmail.CONTENT_URI, arrayOf(CEmail.CONTACT_ID, CEmail.ADDRESS, CEmail.TYPE, CEmail.LABEL), null, null, CEmail._ID)?.use { c ->
            while (c.moveToNext()) {
                val a = c.getString(1) ?: continue
                val list = emails.getOrPut(c.getLong(0)) { mutableListOf() }
                if (list.none { it.address.equals(a, true) }) list += Email(a, CEmail.getTypeLabel(res, c.getInt(2), c.getString(3)).toString())
            }
        }
        val birthdays = HashMap<Long, Birthday>()
        cr.query(Data.CONTENT_URI, arrayOf(Event.CONTACT_ID, Event.START_DATE), "${Data.MIMETYPE}=? AND ${Event.TYPE}=?", arrayOf(Event.CONTENT_ITEM_TYPE, Event.TYPE_BIRTHDAY.toString()), null)?.use { c ->
            while (c.moveToNext()) Birthday.parse(c.getString(1) ?: "")?.let { birthdays.putIfAbsent(c.getLong(0), it) }
        }
        val groups = HashMap<Long, MutableSet<Long>>()
        cr.query(Data.CONTENT_URI, arrayOf(GroupMembership.CONTACT_ID, GroupMembership.GROUP_ROW_ID), "${Data.MIMETYPE}=?", arrayOf(GroupMembership.CONTENT_ITEM_TYPE), null)?.use { c ->
            while (c.moveToNext()) groups.getOrPut(c.getLong(0)) { mutableSetOf() } += c.getLong(1)
        }
        // Which accounts hold each contact (Google, WhatsApp, the phone), for Settings → Contacts to show.
        val sources = HashMap<Long, MutableSet<String>>()
        cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.CONTACT_ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.DELETED}=0", null, null)?.use { c ->
            while (c.moveToNext()) sources.getOrPut(c.getLong(0)) { mutableSetOf() } += Sources.key(c.getString(1), c.getString(2))
        }
        val out = ArrayList<Person>()
        cr.query(
            Contacts.CONTENT_URI,
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED, Contacts.PHOTO_THUMBNAIL_URI, Contacts.CONTACT_LAST_UPDATED_TIMESTAMP, Contacts.PHOTO_ID, Contacts.PHOTO_FILE_ID),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val ps = phones[id].orEmpty(); val es = emails[id].orEmpty()
                val name = c.getString(2)?.takeIf { it.isNotBlank() } ?: ps.firstOrNull()?.number ?: es.firstOrNull()?.address ?: continue
                out += Person(id, c.getString(1) ?: "", name, ps, es, c.getInt(3) == 1, c.getString(4), c.getLong(5), birthdays[id], groups[id].orEmpty(), sources[id].orEmpty(), c.getLong(6) * 1_000_003 + c.getLong(7))
            }
        }
        return People.sorted(out)
    }

    override fun create(d: Draft): Long? {
        val c = d.cleaned()
        val (type, name) = c.account?.let { Sources.type(it).ifEmpty { null } to Sources.name(it).ifEmpty { null } } ?: defaultAccount()
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, type).withValue(RawContacts.ACCOUNT_NAME, name)
                .withValue(RawContacts.STARRED, if (c.starred) 1 else 0).build(),
        )
        if (c.name.isNotEmpty()) ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, c.name).build()
        rows(c, null).forEach { ops += it }
        val result = cr.applyBatch("com.android.contacts", ops)
        val raw = result.firstOrNull()?.uri?.let { ContentUris.parseId(it) }
        if (raw != null && c.groups.isNotEmpty()) runCatching { join(raw, type, name, c.groups) }
        return raw
    }

    /** Restoring a backup: puts a new contact back in its groups, making any the account lacks. */
    private fun join(raw: Long, type: String?, name: String?, titles: List<String>) {
        val sel = (if (type == null) "${Groups.ACCOUNT_TYPE} IS NULL" else "${Groups.ACCOUNT_TYPE}=?") + " AND " +
            (if (name == null) "${Groups.ACCOUNT_NAME} IS NULL" else "${Groups.ACCOUNT_NAME}=?") + " AND ${Groups.DELETED}=0"
        val args = listOfNotNull(type, name).toTypedArray()
        val have = HashMap<String, Long>()
        cr.query(Groups.CONTENT_URI, arrayOf(Groups._ID, Groups.TITLE), sel, args, null)?.use {
            while (it.moveToNext()) it.getString(1)?.let { t -> have.putIfAbsent(t.lowercase(), it.getLong(0)) }
        }
        for (t in titles) {
            val id = have[t.lowercase()] ?: cr.insert(Groups.CONTENT_URI, android.content.ContentValues().apply {
                put(Groups.TITLE, t); put(Groups.GROUP_VISIBLE, 1); put(Groups.ACCOUNT_TYPE, type); put(Groups.ACCOUNT_NAME, name)
            })?.let { ContentUris.parseId(it) }?.also { have[t.lowercase()] = it } ?: continue
            cr.insert(Data.CONTENT_URI, android.content.ContentValues().apply {
                put(Data.RAW_CONTACT_ID, raw); put(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE); put(GroupMembership.GROUP_ROW_ID, id)
            })
        }
    }

    override fun contactOf(raw: Long): Pair<Long, String>? {
        val id = cr.query(ContentUris.withAppendedId(RawContacts.CONTENT_URI, raw), arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        return keyOf(ContentUris.withAppendedId(Contacts.CONTENT_URI, id))
    }

    override fun resolve(id: Long, lookup: String): Pair<Long, String>? =
        Contacts.lookupContact(cr, Contacts.getLookupUri(id, lookup))?.let(::keyOf)

    override fun find(uri: android.net.Uri): Pair<Long, String>? {
        val seg = uri.pathSegments
        return when (seg.firstOrNull()) {
            "raw_contacts" -> seg.getOrNull(1)?.toLongOrNull()?.let(::contactOf)
            "data" -> cr.query(uri, arrayOf(Data.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null }
                ?.let { keyOf(ContentUris.withAppendedId(Contacts.CONTENT_URI, it)) }
            // A lookup address still finds them after sync gives them a new id.
            else -> runCatching { Contacts.lookupContact(cr, uri) }.getOrNull()?.let(::keyOf) ?: keyOf(uri)
        }
    }

    private fun keyOf(uri: android.net.Uri): Pair<Long, String>? =
        cr.query(uri, arrayOf(Contacts._ID, Contacts.LOOKUP_KEY), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) to (it.getString(1) ?: "") else null }

    /**
     * Where new contacts go. Since Android 16 the phone may say "save new contacts to this
     * cloud account", and then a contact without an account is refused.
     */
    private fun defaultAccount(): Pair<String?, String?> {
        if (Build.VERSION.SDK_INT >= 36) runCatching {
            RawContacts.DefaultAccount.getDefaultAccountForNewContacts(cr).account?.let { return it.type to it.name }
        }
        return null to null
    }

    /** Address books people save to by hand; chat apps' accounts (WhatsApp, Telegram, Signal) aren't offered. */
    private val saveTypes = listOf("com.google", "com.xiaomi", "com.android.exchange", "com.google.android.exchange")

    override fun targets(): List<Target> {
        val found = LinkedHashSet<Pair<String, String>>()
        for (t in saveTypes) runCatching { android.accounts.AccountManager.get(ctx).getAccountsByType(t).forEach { found += t to it.name } }
        // Accounts Android won't list to this app still show through the contacts they hold.
        val marks = saveTypes.joinToString(",") { "?" }
        cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.DELETED}=0 AND ${RawContacts.ACCOUNT_TYPE} IN ($marks)", saveTypes.toTypedArray(), null)?.use { c ->
            while (c.moveToNext()) { val t = c.getString(0); val n = c.getString(1); if (t != null && n != null) found += t to n }
        }
        var cloudDefault: Pair<String, String>? = null
        var localAllowed = true
        if (Build.VERSION.SDK_INT >= 36) runCatching {
            val d = RawContacts.DefaultAccount.getDefaultAccountForNewContacts(cr)
            if (d.state == RawContacts.DefaultAccount.DefaultAccountAndState.DEFAULT_ACCOUNT_STATE_CLOUD) {
                localAllowed = false
                d.account?.let { cloudDefault = it.type to it.name; found += it.type to it.name }
            }
        }
        val localType = if (Build.VERSION.SDK_INT >= 35) runCatching { RawContacts.getLocalAccountType(ctx) }.getOrNull() else null
        val localName = if (Build.VERSION.SDK_INT >= 35) runCatching { RawContacts.getLocalAccountName(ctx) }.getOrNull() else null
        val master = runCatching { ContentResolver.getMasterSyncAutomatically() }.getOrNull()
        val cloud = found.map { (t, n) ->
            val on = runCatching { ContentResolver.getSyncAutomatically(android.accounts.Account(n, t), ContactsContract.AUTHORITY) }.getOrNull()
            Target(Sources.key(t, n), SourceNames.label(ctx, Sources.key(t, n)), n, on?.let { it && master != false }, true, cloudDefault == (t to n), false)
        }
        val phone = Target(Sources.key(localType, localName), "Phone", null, null, localAllowed, localAllowed && cloudDefault == null, true)
        return (listOf(phone) + cloud).sortedByDescending { it.isDefault }
    }

    override fun update(p: Person, d: Draft) {
        val c = d.cleaned()
        val raws = cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID), "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(p.id.toString()), null)?.use {
            buildList { while (it.moveToNext()) add(it.getLong(0)) }
        }.orEmpty()
        val raw = raws.firstOrNull() ?: return
        val ops = ArrayList<ContentProviderOperation>()
        // Name: replace on every raw contact, so the merged name changes everywhere.
        ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
            .withSelection("${Data.CONTACT_ID}=? AND ${Data.MIMETYPE} IN (?,?,?)", arrayOf(p.id.toString(), StructuredName.CONTENT_ITEM_TYPE, CPhone.CONTENT_ITEM_TYPE, CEmail.CONTENT_ITEM_TYPE)).build()
        ops += ContentProviderOperation.newDelete(Data.CONTENT_URI)
            .withSelection("${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=? AND ${Event.TYPE}=?", arrayOf(p.id.toString(), Event.CONTENT_ITEM_TYPE, Event.TYPE_BIRTHDAY.toString())).build()
        if (c.name.isNotEmpty()) ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValue(Data.RAW_CONTACT_ID, raw)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, c.name).build()
        rows(c, raw).forEach { ops += it }
        cr.applyBatch("com.android.contacts", ops)
    }

    private fun rows(c: Draft, raw: Long?): List<ContentProviderOperation> {
        fun start() = ContentProviderOperation.newInsert(Data.CONTENT_URI).let { if (raw == null) it.withValueBackReference(Data.RAW_CONTACT_ID, 0) else it.withValue(Data.RAW_CONTACT_ID, raw) }
        return c.phones.map {
            val t = phoneType(it.label)
            start().withValue(Data.MIMETYPE, CPhone.CONTENT_ITEM_TYPE).withValue(CPhone.NUMBER, it.number).withValue(CPhone.TYPE, t)
                .withValue(CPhone.LABEL, if (t == CPhone.TYPE_CUSTOM) it.label else null).build()
        } + c.emails.map {
            val t = emailType(it.label)
            start().withValue(Data.MIMETYPE, CEmail.CONTENT_ITEM_TYPE).withValue(CEmail.ADDRESS, it.address).withValue(CEmail.TYPE, t)
                .withValue(CEmail.LABEL, if (t == CEmail.TYPE_CUSTOM) it.label else null).build()
        } + listOfNotNull(Birthday.parse(c.birthday)?.let {
            start().withValue(Data.MIMETYPE, Event.CONTENT_ITEM_TYPE).withValue(Event.TYPE, Event.TYPE_BIRTHDAY).withValue(Event.START_DATE, it.stored()).build()
        })
    }

    // Android's own kinds keep their type, so other apps read them in their language;
    // anything else, WhatsApp and Office included, is saved as the words given.
    private fun phoneType(l: String) = when (l.lowercase()) {
        "mobile" -> CPhone.TYPE_MOBILE; "home" -> CPhone.TYPE_HOME; "work" -> CPhone.TYPE_WORK; "main" -> CPhone.TYPE_MAIN
        "other" -> CPhone.TYPE_OTHER; "work mobile" -> CPhone.TYPE_WORK_MOBILE; "pager" -> CPhone.TYPE_PAGER
        "work fax" -> CPhone.TYPE_FAX_WORK; "home fax" -> CPhone.TYPE_FAX_HOME; else -> CPhone.TYPE_CUSTOM
    }

    override fun photo(p: Person?, raw: Long?, jpeg: ByteArray?) {
        // The raw contacts the photo can go on: not WhatsApp's, which its sync rewrites.
        val raws = if (raw != null) listOf(raw) else cr.query(
            RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE),
            "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(p?.id.toString()), null,
        )?.use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1).orEmpty()) } }
            .orEmpty().sortedBy { (_, type) -> if (type == "com.whatsapp") 1 else 0 }.map { it.first }
        if (jpeg == null) {
            // Taken away everywhere it can be; an account that won't allow it keeps its own.
            for (r in raws) runCatching {
                cr.delete(Data.CONTENT_URI, "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(r.toString(), Photo.CONTENT_ITEM_TYPE))
            }
            return
        }
        val target = raws.firstOrNull() ?: error("no raw contact")
        val dir = android.net.Uri.withAppendedPath(ContentUris.withAppendedId(RawContacts.CONTENT_URI, target), RawContacts.DisplayPhoto.CONTENT_DIRECTORY)
        cr.openAssetFileDescriptor(dir, "rw")?.use { fd -> fd.createOutputStream().use { it.write(jpeg) } } ?: error("can't write the photo")
        // Another account's photo would otherwise still win on the merged contact. The provider
        // files the photo a moment after the stream closes, so wait for its row.
        repeat(20) {
            val done = cr.update(Data.CONTENT_URI, android.content.ContentValues().apply { put(Data.IS_PRIMARY, 1); put(Data.IS_SUPER_PRIMARY, 1) },
                "${Data.RAW_CONTACT_ID}=? AND ${Data.MIMETYPE}=?", arrayOf(target.toString(), Photo.CONTENT_ITEM_TYPE))
            if (done > 0) return
            Thread.sleep(100)
        }
    }
    private fun emailType(l: String) = when (l.lowercase()) {
        "home", "personal" -> CEmail.TYPE_HOME; "work" -> CEmail.TYPE_WORK; "other" -> CEmail.TYPE_OTHER; else -> CEmail.TYPE_CUSTOM
    }

    override fun delete(p: Person) {
        cr.delete(Contacts.getLookupUri(p.id, p.lookup), null, null)
    }

    override fun star(p: Person, on: Boolean) {
        cr.update(ContentUris.withAppendedId(Contacts.CONTENT_URI, p.id), android.content.ContentValues().apply { put(Contacts.STARRED, if (on) 1 else 0) }, null, null)
    }

    private fun raws(p: Person): List<Triple<Long, String?, String?>> =
        cr.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME), "${RawContacts.CONTACT_ID}=? AND ${RawContacts.DELETED}=0", arrayOf(p.id.toString()), null)?.use {
            buildList { while (it.moveToNext()) add(Triple(it.getLong(0), it.getString(1), it.getString(2))) }
        }.orEmpty()

    override fun groups(): List<Group> {
        val byTitle = LinkedHashMap<String, MutableSet<Long>>()
        cr.query(Groups.CONTENT_URI, arrayOf(Groups._ID, Groups.TITLE, Groups.SYSTEM_ID, Groups.AUTO_ADD, Groups.GROUP_IS_READ_ONLY),
            "${Groups.DELETED}=0", null, "${Groups.TITLE} COLLATE NOCASE")?.use { c ->
            while (c.moveToNext()) {
                val title = c.getString(1)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                // Skip the account's built-in "My Contacts" and "Starred" style groups.
                if (c.getString(2) != null || c.getInt(3) == 1) continue
                // Read-only groups (like Google's "Starred in Android") can't take members from here.
                if (c.getInt(4) == 1 || title.startsWith("Starred in", ignoreCase = true)) continue
                byTitle.getOrPut(title) { mutableSetOf() } += c.getLong(0)
            }
        }
        return byTitle.map { Group(it.key, it.value) }
    }

    override fun createGroup(title: String) {
        val (type, name) = defaultAccount()
        cr.insert(Groups.CONTENT_URI, android.content.ContentValues().apply {
            put(Groups.TITLE, title); put(Groups.GROUP_VISIBLE, 1)
            put(Groups.ACCOUNT_TYPE, type); put(Groups.ACCOUNT_NAME, name)
        })
    }

    override fun setGroup(p: Person, g: Group, on: Boolean) {
        if (!on) {
            cr.delete(Data.CONTENT_URI, "${Data.CONTACT_ID}=? AND ${Data.MIMETYPE}=? AND ${GroupMembership.GROUP_ROW_ID} IN (${g.ids.joinToString(",")})",
                arrayOf(p.id.toString(), GroupMembership.CONTENT_ITEM_TYPE))
            return
        }
        // A membership row joins a raw contact to a group of the same account.
        val accounts = HashMap<Long, Pair<String?, String?>>()
        cr.query(Groups.CONTENT_URI, arrayOf(Groups._ID, Groups.ACCOUNT_TYPE, Groups.ACCOUNT_NAME), "${Groups._ID} IN (${g.ids.joinToString(",")})", null, null)?.use {
            while (it.moveToNext()) accounts[it.getLong(0)] = it.getString(1) to it.getString(2)
        }
        val rs = raws(p)
        val pair = rs.firstNotNullOfOrNull { r -> accounts.entries.firstOrNull { it.value == (r.second to r.third) }?.let { r.first to it.key } }
        val (raw, group) = pair ?: run {
            // None of this person's accounts has the group yet: make it in theirs.
            val r = rs.firstOrNull() ?: return
            val uri = cr.insert(Groups.CONTENT_URI, android.content.ContentValues().apply {
                put(Groups.TITLE, g.title); put(Groups.GROUP_VISIBLE, 1); put(Groups.ACCOUNT_TYPE, r.second); put(Groups.ACCOUNT_NAME, r.third)
            }) ?: return
            r.first to ContentUris.parseId(uri)
        }
        cr.insert(Data.CONTENT_URI, android.content.ContentValues().apply {
            put(Data.RAW_CONTACT_ID, raw); put(Data.MIMETYPE, GroupMembership.CONTENT_ITEM_TYPE); put(GroupMembership.GROUP_ROW_ID, group)
        })
    }

    override fun merge(people: List<Person>) {
        val all = people.map { raws(it).map { r -> r.first } }
        val first = all.firstOrNull()?.firstOrNull() ?: return
        val ops = ArrayList<ContentProviderOperation>()
        for (other in all.drop(1).flatten()) ops += ContentProviderOperation.newUpdate(AggregationExceptions.CONTENT_URI)
            .withValue(AggregationExceptions.TYPE, AggregationExceptions.TYPE_KEEP_TOGETHER)
            .withValue(AggregationExceptions.RAW_CONTACT_ID1, first).withValue(AggregationExceptions.RAW_CONTACT_ID2, other).build()
        if (ops.isNotEmpty()) cr.applyBatch("com.android.contacts", ops)
    }

    override fun watch(onChange: () -> Unit) {
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = onChange() }
        cr.registerContentObserver(Contacts.CONTENT_URI, true, o)
        observer = o
    }

    override fun unwatch() { observer?.let(cr::unregisterContentObserver); observer = null }
}

/** Made-up people, used for screenshots so no one's real contacts are ever published. */
class DemoContacts(private val dir: java.io.File? = null) : Source {
    private var next = 100L
    private val list = listOf(
        Person(1, "1", "Amani Otieno", listOf(Phone("+254 712 345 678"), Phone("+254 798 321 654", "WhatsApp"), Phone("+254 20 555 0101", "Office")), listOf(Email("amani@example.com")), starred = true,
            birthday = demoDay(3, 1994), groups = setOf(901L, 902L)),
        Person(2, "2", "Brian Kiprono", listOf(Phone("+254 733 444 555")), groups = setOf(902L)),
        Person(3, "3", "Chebet Langat", listOf(Phone("+254 701 222 333")), starred = true, birthday = demoDay(0, 1998), groups = setOf(901L)),
        Person(22, "22", "Brian K.", listOf(Phone("0733 444555"))),
        Person(4, "4", "Daniel Mwangi", listOf(Phone("+254 722 100 200"))),
        Person(5, "5", "Esther Achieng", listOf(Phone("+254 711 900 800")), listOf(Email("esther@example.com")), birthday = demoDay(12, null)),
        Person(6, "6", "Faith Njeri", listOf(Phone("+254 799 111 222")), starred = true),
        Person(7, "7", "George Odhiambo", listOf(Phone("+254 700 333 444"))),
        Person(8, "8", "Halima Abdi", listOf(Phone("+254 745 666 777"))),
        Person(9, "9", "Ian Kamau", listOf(Phone("+254 768 121 343"))),
        Person(10, "10", "Joy Wairimu", listOf(Phone("+254 790 565 787")), starred = true, birthday = demoDay(40, 2001), groups = setOf(901L)),
        Person(11, "11", "Kevin Mutua", listOf(Phone("+254 713 909 808"))),
        Person(12, "12", "Lilian Chepkoech", listOf(Phone("+254 724 232 454"))),
        Person(13, "13", "Moses Kiptoo", listOf(Phone("+254 735 676 898"))),
        Person(14, "14", "Nancy Atieno", listOf(Phone("+254 746 101 202"))),
        Person(15, "15", "Omar Hassan", listOf(Phone("+254 757 303 404"))),
        Person(16, "16", "Peter Ndungu", listOf(Phone("+254 768 505 606"))),
        Person(17, "17", "Rose Akinyi", listOf(Phone("+254 779 707 808"))),
        Person(18, "18", "Samuel Kariuki", listOf(Phone("+254 780 909 010"))),
        Person(19, "19", "Tabitha Wanjiku", listOf(Phone("+254 791 212 323"))),
        Person(20, "20", "Wycliffe Barasa", listOf(Phone("+254 702 434 545"))),
        Person(21, "21", "Zawadi Mumbi", listOf(Phone("+254 713 656 767"))),
    ).map { it.copy(sources = demoSources(it.id)) }.toMutableList()
    private var listener: (() -> Unit)? = null

    private var groupList = mutableListOf(Group("Family", setOf(901L)), Group("Work", setOf(902L)))

    override fun load() = People.sorted(list.toList())
    override fun groups() = groupList.toList()
    override fun createGroup(title: String) { groupList += Group(title, setOf(next++)); listener?.invoke() }
    override fun setGroup(p: Person, g: Group, on: Boolean) {
        list.replaceAll { if (it.id == p.id) it.copy(groups = if (on) it.groups + g.ids.first() else it.groups - g.ids) else it }; listener?.invoke()
    }
    override fun merge(people: List<Person>) {
        val keep = people.first()
        val rest = people.drop(1)
        list.replaceAll { if (it.id == keep.id) it.copy(phones = (it.phones + rest.flatMap { r -> r.phones }).distinctBy { p -> People.digits(p.number).takeLast(9) }) else it }
        list.removeAll { r -> rest.any { it.id == r.id } }; listener?.invoke()
    }
    override fun create(d: Draft): Long { val c = d.cleaned(); val id = next++; list += Person(id, "$id", c.name, c.phones, c.emails, starred = c.starred, birthday = Birthday.parse(c.birthday), sources = setOf(c.account ?: DEMO_GOOGLE)); listener?.invoke(); return id }
    override fun contactOf(raw: Long) = raw to "$raw"
    override fun targets() = listOf(
        Target(DEMO_PHONE, "Phone", null, null, allowed = true, isDefault = false, local = true),
        Target(DEMO_GOOGLE, "Google", "you@example.com", syncs = true, allowed = true, isDefault = true, local = false),
        Target(Sources.key("com.google", "work@example.com"), "Google", "work@example.com", syncs = false, allowed = true, isDefault = false, local = false),
    ).sortedByDescending { it.isDefault }
    override fun update(p: Person, d: Draft) { val c = d.cleaned(); list.replaceAll { if (it.id == p.id) it.copy(name = c.name, phones = c.phones, emails = c.emails, birthday = Birthday.parse(c.birthday)) else it }; listener?.invoke() }
    override fun delete(p: Person) { list.removeAll { it.id == p.id }; listener?.invoke() }
    // Photos go in a file of the app's own, so the demo never touches the phone's contacts.
    override fun photo(p: Person?, raw: Long?, jpeg: ByteArray?) {
        val id = p?.id ?: raw ?: return
        val n = next++
        val uri = if (jpeg == null || dir == null) null else java.io.File(dir, "demo-$id-$n.jpg").also { it.writeBytes(jpeg) }.toURI().toString().replace("file:/", "file:///")
        list.replaceAll { if (it.id == id) it.copy(photo = uri, photoId = if (uri == null) 0 else n) else it }; listener?.invoke()
    }
    override fun star(p: Person, on: Boolean) { list.replaceAll { if (it.id == p.id) it.copy(starred = on) else it }; listener?.invoke() }
    override fun watch(onChange: () -> Unit) { listener = onChange }
    override fun unwatch() { listener = null }
}

/** Made-up accounts for the demo, so Settings → Contacts to show has something to pick. */
private val DEMO_GOOGLE = Sources.key("com.google", "you@example.com")
private val DEMO_WHATSAPP = Sources.key("com.whatsapp", "WhatsApp")
private val DEMO_PHONE = Sources.key(null, null)
private fun demoSources(id: Long): Set<String> = when {
    id % 5 == 0L -> setOf(DEMO_PHONE)
    id % 3 == 0L -> setOf(DEMO_WHATSAPP)
    id % 2 == 0L -> setOf(DEMO_GOOGLE, DEMO_WHATSAPP)
    else -> setOf(DEMO_GOOGLE)
}

/** A demo birthday [inDays] from today, so the screenshots always show some coming up. */
private fun demoDay(inDays: Long, year: Int?): Birthday {
    val d = java.time.LocalDate.now().plusDays(inDays)
    return Birthday(d.monthValue, d.dayOfMonth, year)
}
