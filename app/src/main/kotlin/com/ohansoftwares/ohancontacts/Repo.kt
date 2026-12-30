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
import android.provider.ContactsContract.Contacts
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.ohansoftwares.ohancontacts.core.Draft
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
    fun watch(onChange: () -> Unit) {}
    fun unwatch() {}
}

/** The phone's contacts, across every account, through ContactsContract. */
class PhoneContacts(context: Context) : Source {
    private val cr: ContentResolver = context.contentResolver
    private val res = context.resources
    private var observer: ContentObserver? = null

    override fun load(): List<Person> {
        val phones = HashMap<Long, MutableList<Phone>>()
        cr.query(CPhone.CONTENT_URI, arrayOf(CPhone.CONTACT_ID, CPhone.NUMBER, CPhone.TYPE, CPhone.LABEL), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val number = c.getString(1) ?: continue
                val label = CPhone.getTypeLabel(res, c.getInt(2), c.getString(3)).toString()
                val list = phones.getOrPut(c.getLong(0)) { mutableListOf() }
                // The same number from two accounts is shown once.
                if (list.none { People.digits(it.number).takeLast(9) == People.digits(number).takeLast(9) }) list += Phone(number, label)
            }
        }
        val emails = HashMap<Long, MutableList<Email>>()
        cr.query(CEmail.CONTENT_URI, arrayOf(CEmail.CONTACT_ID, CEmail.ADDRESS, CEmail.TYPE, CEmail.LABEL), null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val a = c.getString(1) ?: continue
                val list = emails.getOrPut(c.getLong(0)) { mutableListOf() }
                if (list.none { it.address.equals(a, true) }) list += Email(a, CEmail.getTypeLabel(res, c.getInt(2), c.getString(3)).toString())
            }
        }
        val out = ArrayList<Person>()
        cr.query(
            Contacts.CONTENT_URI,
            arrayOf(Contacts._ID, Contacts.LOOKUP_KEY, Contacts.DISPLAY_NAME_PRIMARY, Contacts.STARRED, Contacts.PHOTO_THUMBNAIL_URI, Contacts.CONTACT_LAST_UPDATED_TIMESTAMP),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val ps = phones[id].orEmpty(); val es = emails[id].orEmpty()
                val name = c.getString(2)?.takeIf { it.isNotBlank() } ?: ps.firstOrNull()?.number ?: es.firstOrNull()?.address ?: continue
                out += Person(id, c.getString(1) ?: "", name, ps, es, c.getInt(3) == 1, c.getString(4), c.getLong(5))
            }
        }
        return People.sorted(out)
    }

    override fun create(d: Draft): Long? {
        val c = d.cleaned()
        val (type, name) = defaultAccount()
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(RawContacts.CONTENT_URI)
                .withValue(RawContacts.ACCOUNT_TYPE, type).withValue(RawContacts.ACCOUNT_NAME, name).build(),
        )
        if (c.name.isNotEmpty()) ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, 0)
            .withValue(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME, c.name).build()
        rows(c, null).forEach { ops += it }
        val result = cr.applyBatch("com.android.contacts", ops)
        return result.firstOrNull()?.uri?.let { ContentUris.parseId(it) }
    }

    override fun contactOf(raw: Long): Pair<Long, String>? {
        val id = cr.query(ContentUris.withAppendedId(RawContacts.CONTENT_URI, raw), arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return null
        return keyOf(ContentUris.withAppendedId(Contacts.CONTENT_URI, id))
    }

    override fun resolve(id: Long, lookup: String): Pair<Long, String>? =
        Contacts.lookupContact(cr, Contacts.getLookupUri(id, lookup))?.let(::keyOf)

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
        }
    }

    private fun phoneType(l: String) = when (l.lowercase()) {
        "mobile" -> CPhone.TYPE_MOBILE; "home" -> CPhone.TYPE_HOME; "work" -> CPhone.TYPE_WORK; "main" -> CPhone.TYPE_MAIN
        "other" -> CPhone.TYPE_OTHER; else -> CPhone.TYPE_CUSTOM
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

    override fun watch(onChange: () -> Unit) {
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = onChange() }
        cr.registerContentObserver(Contacts.CONTENT_URI, true, o)
        observer = o
    }

    override fun unwatch() { observer?.let(cr::unregisterContentObserver); observer = null }
}

/** Made-up people, used for screenshots so no one's real contacts are ever published. */
class DemoContacts : Source {
    private var next = 100L
    private val list = mutableListOf(
        Person(1, "1", "Amani Otieno", listOf(Phone("+254 712 345 678"), Phone("+254 20 555 0101", "Work")), listOf(Email("amani@example.com")), starred = true),
        Person(2, "2", "Brian Kiprono", listOf(Phone("+254 733 444 555"))),
        Person(3, "3", "Chebet Langat", listOf(Phone("+254 701 222 333")), starred = true),
        Person(4, "4", "Daniel Mwangi", listOf(Phone("+254 722 100 200"))),
        Person(5, "5", "Esther Achieng", listOf(Phone("+254 711 900 800")), listOf(Email("esther@example.com"))),
        Person(6, "6", "Faith Njeri", listOf(Phone("+254 799 111 222")), starred = true),
        Person(7, "7", "George Odhiambo", listOf(Phone("+254 700 333 444"))),
        Person(8, "8", "Halima Abdi", listOf(Phone("+254 745 666 777"))),
        Person(9, "9", "Ian Kamau", listOf(Phone("+254 768 121 343"))),
        Person(10, "10", "Joy Wairimu", listOf(Phone("+254 790 565 787")), starred = true),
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
    )
    private var listener: (() -> Unit)? = null

    override fun load() = People.sorted(list.toList())
    override fun create(d: Draft): Long { val c = d.cleaned(); val id = next++; list += Person(id, "$id", c.name, c.phones, c.emails); listener?.invoke(); return id }
    override fun contactOf(raw: Long) = raw to "$raw"
    override fun update(p: Person, d: Draft) { val c = d.cleaned(); list.replaceAll { if (it.id == p.id) it.copy(name = c.name, phones = c.phones, emails = c.emails) else it }; listener?.invoke() }
    override fun delete(p: Person) { list.removeAll { it.id == p.id }; listener?.invoke() }
    override fun star(p: Person, on: Boolean) { list.replaceAll { if (it.id == p.id) it.copy(starred = on) else it }; listener?.invoke() }
    override fun watch(onChange: () -> Unit) { listener = onChange }
    override fun unwatch() { listener = null }
}
