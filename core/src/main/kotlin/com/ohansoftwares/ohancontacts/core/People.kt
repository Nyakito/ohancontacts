package com.ohansoftwares.ohancontacts.core

import java.text.Normalizer

data class Phone(val number: String, val label: String = "Mobile")
data class Email(val address: String, val label: String = "Personal")

/** One contact as the app shows it, merged across the accounts that hold it. */
data class Person(
    val id: Long,
    val lookup: String,
    val name: String,
    val phones: List<Phone> = emptyList(),
    val emails: List<Email> = emptyList(),
    val starred: Boolean = false,
    val photo: String? = null,
    val added: Long = 0,
    val birthday: Birthday? = null,
    /** The groups (labels) this person is in, by id. */
    val groups: Set<Long> = emptySet(),
    /** The accounts holding this person, as [Sources.key]s: a Google account, WhatsApp, the phone. */
    val sources: Set<String> = emptySet(),
    /** Changes whenever the photo does, though [photo]'s address stays the same. */
    val photoId: Long = 0,
)

/** What a phone number is: the chips under each number in the edit panel. */
object Labels {
    const val MOBILE = "Mobile"
    val PHONE = listOf(MOBILE, "WhatsApp", "Work", "Office", "Home", "Other")

    /** The chip a label lights up, or null when it is the person's own words (a custom label). */
    fun chip(label: String): String? = PHONE.firstOrNull { it.equals(label.trim(), ignoreCase = true) }

    /** The one number meant for WhatsApp, when exactly one is labelled so. */
    fun whatsapp(phones: List<Phone>): Phone? = phones.filter { it.label.trim().equals("WhatsApp", true) }.singleOrNull()
}

/**
 * Which accounts' contacts the list shows. You hide sources rather than pick them, so an
 * account added later shows until you say otherwise.
 */
object Sources {
    fun key(type: String?, name: String?) = "${type.orEmpty()}|${name.orEmpty()}"
    fun type(key: String) = key.substringBefore('|')
    fun name(key: String) = key.substringAfter('|')

    /** Shown when any account holding them is shown; people with no known account always are. */
    fun visible(list: List<Person>, hidden: Set<String>): List<Person> =
        if (hidden.isEmpty()) list else list.filter { p -> p.sources.isEmpty() || p.sources.any { it !in hidden } }

    /** How many people each account holds, most first. */
    fun counts(list: List<Person>): List<Pair<String, Int>> {
        val n = HashMap<String, Int>()
        for (p in list) for (s in p.sources) n[s] = (n[s] ?: 0) + 1
        return n.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key to it.value }
    }

    /** Hiding [key] is refused when it would leave nothing on; returns the new hidden set. */
    fun toggle(all: Collection<String>, hidden: Set<String>, key: String): Set<String> =
        if (key in hidden) hidden - key
        else if (all.count { it !in hidden && it != key } == 0) hidden
        else hidden + key
}

/** A label such as "Family". The same title in two accounts is one group here, with both ids. */
data class Group(val title: String, val ids: Set<Long>) {
    fun has(p: Person) = p.groups.any { it in ids }
}

/** Searching, sorting and grouping the list. Plain Kotlin, so it is tested without a phone. */
object People {

    /** Lower case without accents, so "Zoë" matches "zoe". */
    private val MARKS = Regex("\\p{M}+")
    internal val SPACES = Regex("\\s+")
    internal val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")

    /** Called for every name on every sort and search, so plain ASCII skips the Unicode work. */
    fun fold(s: String): String =
        if (s.all { it.code < 128 }) s.lowercase()
        else Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase()

    fun digits(s: String) = s.filter { it.isDigit() }

    /**
     * Whether a typed number matches a stored one, ignoring spaces and dashes and
     * whether either side has the country code: "0712 345" finds "+254 712 345 678",
     * and "+254712" finds "0712 345 678".
     */
    fun numberMatches(query: String, number: String): Boolean {
        val q = digits(query)
        val n = digits(number)
        if (q.length < 3 || n.isEmpty()) return false
        if (n.contains(q)) return true
        // A local number typed with its leading 0 ("0733") matches right after a 1–3 digit country code.
        val noTrunk = q.trimStart('0')
        if (q.startsWith("0") && noTrunk.length >= 2 && n.indexOf(noTrunk) in 1..3) return true
        if (noTrunk.length >= 5 && n.contains(noTrunk)) return true
        // The query has a country code (1 to 3 digits) that the stored number lacks.
        if (query.trimStart().startsWith("+") || q.length >= 10) {
            for (k in 1..3) {
                val rest = q.drop(k)
                if (rest.length >= 5 && n.trimStart('0').contains(rest)) return true
            }
        }
        return false
    }

    /** How well a person matches, higher is better; 0 means not at all. */
    fun score(p: Person, query: String): Int {
        val q = fold(query.trim())
        if (q.isEmpty()) return 1
        val name = fold(p.name)
        val words = name.split(' ', '-', '.').filter { it.isNotEmpty() }
        val parts = q.split(' ').filter { it.isNotEmpty() }
        return when {
            name.startsWith(q) -> 100
            // Every typed word starts some word of the name: "ot am" finds "Amani Otieno".
            parts.all { part -> words.any { it.startsWith(part) } } -> 80
            initials(p.name).lowercase().startsWith(q.replace(" ", "")) && q.length >= 2 -> 60
            name.contains(q) -> 40
            p.phones.any { numberMatches(query, it.number) } -> 30
            p.emails.any { fold(it.address).contains(q) } -> 20
            else -> 0
        }
    }

    fun search(list: List<Person>, query: String): List<Person> {
        if (query.isBlank()) return list
        return list.map { it to score(it, query) }.filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<Person, Int>> { it.second }.thenBy { sortKey(it.first.name) })
            .map { it.first }
    }

    /** Names sort by letters, ignoring case, accents and leading symbols. */
    fun sortKey(name: String) = fold(name).trimStart { !it.isLetterOrDigit() }

    /** Each name's key is worked out once, not on every comparison (40,000 of them for 1,800 people). */
    fun sorted(list: List<Person>): List<Person> =
        list.map { p -> val k = sortKey(p.name); Triple(p, sectionOf(k) == "#", k) }
            .sortedWith(compareBy<Triple<Person, Boolean, String>>({ it.second }, { it.third }))
            .map { it.first }

    /** The letter a name is filed under: A to Z, or # for anything else. */
    fun section(name: String): String = sectionOf(sortKey(name))

    private fun sectionOf(key: String): String {
        val c = key.firstOrNull()?.uppercaseChar() ?: return "#"
        return if (c in 'A'..'Z') c.toString() else "#"
    }

    /** Up to two initials: "Amani Otieno" → "AO", "kim" → "K", "+254 700" → "#". */
    fun initials(name: String): String {
        val words = name.trim().split(SPACES).filter { w -> w.firstOrNull()?.isLetter() == true }
        if (words.isEmpty()) return "#"
        val first = words.first().first().uppercaseChar()
        val last = if (words.size > 1) words.last().first().uppercaseChar().toString() else ""
        return "$first$last"
    }

    /** The letters to show on the side scroller: only those that have someone. */
    fun letters(list: List<Person>): List<String> = list.map { section(it.name) }.distinct()
}

/** What the edit panel holds before it is saved. */
data class Draft(
    val name: String = "",
    val phones: List<Phone> = listOf(Phone("")),
    val emails: List<Email> = emptyList(),
    /** As typed in the edit panel; [Birthday.parse] reads it. */
    val birthday: String = "",
    /** From a backup: whether they were a favourite, and the groups they were in, by title. */
    val starred: Boolean = false,
    val groups: List<String> = emptyList(),
    /** Where a new contact is saved, as a [Sources.key]; null for the phone's default account. */
    val account: String? = null,
) {
    /** The draft with blank rows removed and text trimmed. */
    fun cleaned() = copy(
        name = name.trim().replace(People.SPACES, " "),
        phones = phones.map { it.copy(number = it.number.trim(), label = it.label.trim().replace(People.SPACES, " ").ifEmpty { Labels.MOBILE }) }.filter { People.digits(it.number).isNotEmpty() },
        emails = emails.map { it.copy(address = it.address.trim()) }.filter { it.address.isNotEmpty() },
        birthday = birthday.trim(),
        groups = groups.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
    )

    /** Why it can't be saved yet, in words, or null when it can. */
    fun problem(): String? {
        val c = cleaned()
        if (c.name.isEmpty() && c.phones.isEmpty() && c.emails.isEmpty()) return "Add a name or a number"
        c.emails.firstOrNull { !People.EMAIL.matches(it.address) }?.let { return "Check the email ${it.address}" }
        c.phones.firstOrNull { People.digits(it.number).length < 3 }?.let { return "Check the number ${it.number}" }
        if (c.birthday.isNotEmpty() && Birthday.parse(c.birthday) == null) return "Write the birthday like 14 March or 14 March 1990"
        return null
    }

    companion object {
        fun of(p: Person) = Draft(p.name, p.phones.ifEmpty { listOf(Phone("")) }, p.emails, p.birthday?.words() ?: "")
    }
}
