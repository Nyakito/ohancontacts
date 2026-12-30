package com.ohansoftwares.ohancontacts.core

/**
 * vCard (.vcf), the file format every contacts app reads. Writes version 3.0; reads 2.1, 3.0
 * and 4.0 as phones and other apps export them, keeping names, numbers, emails and birthdays.
 */
object VCard {

    /** [groups] names the groups each person is in, so a backup keeps them. */
    fun write(people: List<Person>, groups: (Person) -> List<String> = { emptyList() }): String = people.joinToString("") { write(it, groups(it)) }

    fun write(p: Person, groups: List<String> = emptyList()): String {
        val b = StringBuilder()
        fun line(s: String) { b.append(fold(s)).append("\r\n") }
        line("BEGIN:VCARD")
        line("VERSION:3.0")
        line("FN:" + esc(p.name))
        val words = p.name.trim().split(People.SPACES)
        val family = if (words.size > 1) words.last() else ""
        val given = if (words.size > 1) words.dropLast(1).joinToString(" ") else p.name.trim()
        line("N:${esc(family)};${esc(given)};;;")
        p.phones.forEach { line("TEL;TYPE=${telType(it.label)}:${esc(it.number)}") }
        p.emails.forEach { line("EMAIL;TYPE=INTERNET${emailType(it.label)}:${esc(it.address)}") }
        p.birthday?.let { line("BDAY:" + it.stored()) }
        if (groups.isNotEmpty()) line("CATEGORIES:" + groups.joinToString(",") { esc(it) })
        // Other apps ignore X- lines; this one reads it back as a favourite.
        if (p.starred) line("X-STARRED:1")
        line("END:VCARD")
        return b.toString()
    }

    private fun telType(label: String) = when (label.lowercase()) {
        "mobile" -> "CELL"; "home" -> "HOME"; "work" -> "WORK"; "main" -> "PREF"; else -> "VOICE"
    }

    private fun emailType(label: String) = when (label.lowercase()) {
        "home", "personal" -> ",HOME"; "work" -> ",WORK"; else -> ""
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    private fun unesc(s: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                out.append(if (n == 'n' || n == 'N') '\n' else n); i += 2
            } else { out.append(c); i++ }
        }
        return out.toString()
    }

    /** Long lines are folded at 75 bytes with a leading space, as the standard asks. */
    private fun fold(s: String): String {
        val bytes = s.toByteArray(Charsets.UTF_8)
        if (bytes.size <= 75) return s
        val out = StringBuilder()
        var n = 0
        for (ch in s) {
            val w = ch.toString().toByteArray(Charsets.UTF_8).size
            if (n + w > (if (out.isEmpty()) 75 else 74)) { out.append("\r\n "); n = 0 }
            out.append(ch); n += w
        }
        return out.toString()
    }

    /** Reads every card in a file. Cards with nothing usable are skipped. */
    fun read(text: String): List<Draft> {
        // Unfold: a line starting with a space or tab continues the one before; 2.1's
        // quoted-printable soft breaks end a line with "=".
        val raw = text.replace("\r\n", "\n").replace("\r", "\n")
        val lines = mutableListOf<String>()
        for (l in raw.split('\n')) {
            if ((l.startsWith(" ") || l.startsWith("\t")) && lines.isNotEmpty()) lines[lines.size - 1] += l.substring(1)
            else if (lines.isNotEmpty() && lines.last().endsWith("=") && lines.last().contains("QUOTED-PRINTABLE", true)) lines[lines.size - 1] = lines.last().dropLast(1) + l
            else lines += l
        }
        val out = mutableListOf<Draft>()
        var card: MutableList<Pair<Prop, String>>? = null
        for (l in lines) {
            val colon = l.indexOf(':')
            if (colon < 0) continue
            val prop = Prop.of(l.substring(0, colon))
            val value = l.substring(colon + 1)
            when {
                prop.name == "BEGIN" && value.equals("VCARD", true) -> card = mutableListOf()
                prop.name == "END" && value.equals("VCARD", true) -> { card?.let { toDraft(it) }?.let(out::add); card = null }
                else -> card?.add(prop to prop.decode(value))
            }
        }
        return out
    }

    private class Prop(val name: String, val params: List<String>) {
        val types: List<String> get() = params.flatMap { p ->
            val v = if (p.contains('=')) (if (p.substringBefore('=').equals("TYPE", true)) p.substringAfter('=') else "") else p
            v.trim('"').split(',').map { it.uppercase() }
        }.filter { it.isNotEmpty() }

        fun decode(v: String): String {
            if (params.any { it.equals("ENCODING=QUOTED-PRINTABLE", true) || it.equals("QUOTED-PRINTABLE", true) }) {
                val bytes = java.io.ByteArrayOutputStream()
                var i = 0
                while (i < v.length) {
                    if (v[i] == '=' && i + 2 < v.length) {
                        val hex = v.substring(i + 1, i + 3)
                        val b = hex.toIntOrNull(16)
                        if (b != null) { bytes.write(b); i += 3; continue }
                    }
                    bytes.write(v[i].code); i++
                }
                return bytes.toString(Charsets.UTF_8.name())
            }
            return v
        }

        companion object {
            fun of(head: String): Prop {
                val parts = head.split(';')
                // "item1.TEL" → TEL: Apple's grouping prefix.
                return Prop(parts[0].substringAfterLast('.').uppercase(), parts.drop(1))
            }
        }
    }

    private fun toDraft(props: List<Pair<Prop, String>>): Draft? {
        var fn = ""
        var n = ""
        val phones = mutableListOf<Phone>()
        val emails = mutableListOf<Email>()
        var bday = ""
        var starred = false
        val groups = mutableListOf<String>()
        for ((p, v) in props) when (p.name) {
            "FN" -> fn = unesc(v).trim()
            "N" -> {
                val f = splitUnesc(v)
                n = listOf(f.getOrNull(3), f.getOrNull(1), f.getOrNull(2), f.getOrNull(0), f.getOrNull(4)).filter { !it.isNullOrBlank() }.joinToString(" ")
            }
            "TEL" -> {
                val number = unesc(v).removePrefix("tel:").trim()
                if (People.digits(number).isNotEmpty() && phones.none { People.digits(it.number) == People.digits(number) }) {
                    val t = p.types
                    phones += Phone(number, when { "CELL" in t -> "Mobile"; "WORK" in t -> "Work"; "HOME" in t -> "Home"; "PREF" in t || "MAIN" in t -> "Main"; else -> "Mobile" })
                }
            }
            "EMAIL" -> {
                val a = unesc(v).removePrefix("mailto:").trim()
                if (a.isNotEmpty() && emails.none { it.address.equals(a, true) }) emails += Email(a, if ("WORK" in p.types) "Work" else "Personal")
            }
            "BDAY" -> bday = Birthday.parse(v.trim().substringBefore('T'))?.words() ?: ""
            "X-STARRED" -> starred = v.trim() == "1" || v.trim().equals("true", true)
            "CATEGORIES" -> splitList(v).forEach { g ->
                // Google's export marks favourites and its built-in group as categories.
                when (g.lowercase()) { "starred" -> starred = true; "mycontacts", "my contacts" -> {}; else -> if (g !in groups) groups += g }
            }
        }
        val name = fn.ifEmpty { n }
        val d = Draft(name, phones.ifEmpty { emptyList() }, emails, bday, starred, groups)
        val c = d.cleaned()
        return if (c.name.isEmpty() && c.phones.isEmpty() && c.emails.isEmpty()) null else d
    }

    /** "Family,Work\\, old" → [Family, Work, old]: commas split, escaped ones don't. */
    private fun splitList(v: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < v.length) {
            val c = v[i]
            if (c == '\\' && i + 1 < v.length) { cur.append(v[i + 1]); i += 2; continue }
            if (c == ',') { out += cur.toString().trim(); cur.clear() } else cur.append(c)
            i++
        }
        out += cur.toString().trim()
        return out.filter { it.isNotEmpty() }
    }

    private fun splitUnesc(v: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var i = 0
        while (i < v.length) {
            val c = v[i]
            when {
                c == '\\' && i + 1 < v.length -> { cur.append(c).append(v[i + 1]); i += 2; continue }
                c == ';' -> { out += unesc(cur.toString()); cur.clear() }
                else -> cur.append(c)
            }
            i++
        }
        out += unesc(cur.toString())
        return out
    }
}

/** People who are probably the same person, entered twice or synced from two accounts. */
object Duplicates {
    data class Match(val people: List<Person>, val reason: String)

    private val NOT_ALNUM = Regex("[^\\p{L}\\p{N}]+")
    private fun nameKey(name: String) = People.fold(name).replace(NOT_ALNUM, " ").trim()
    private fun numberKey(n: String) = People.digits(n).takeLast(9)

    /**
     * True when a card from a file is someone already saved: the same name, and a number or email
     * in common (or none to compare). Stricter than [find], so importing never drops a new person.
     */
    fun already(d: Draft, people: List<Person>): Boolean {
        val c = d.cleaned()
        val name = nameKey(c.name)
        val nums = c.phones.map { numberKey(it.number) }.filter { it.length >= 7 }.toSet()
        val mails = c.emails.map { it.address.lowercase() }.toSet()
        return people.any { p ->
            nameKey(p.name) == name && (
                (nums.isEmpty() && mails.isEmpty()) ||
                    p.phones.any { numberKey(it.number) in nums } ||
                    p.emails.any { it.address.trim().lowercase() in mails })
        }
    }

    fun find(list: List<Person>): List<Match> {
        val parent = IntArray(list.size) { it }
        fun root(i: Int): Int { var r = i; while (parent[r] != r) r = parent[r]; parent[i] = r; return r }
        val why = HashMap<Int, String>()
        fun join(a: Int, b: Int, reason: String) {
            val ra = root(a); val rb = root(b)
            if (ra != rb) { parent[rb] = ra; why[ra] = why[ra]?.let { if (it == reason) it else "Same name and number" } ?: why[rb] ?: reason }
        }
        fun byKey(reason: String, keys: (Person) -> List<String>) {
            val seen = HashMap<String, Int>()
            list.forEachIndexed { i, p -> keys(p).forEach { k -> seen[k]?.let { join(it, i, reason) } ?: seen.put(k, i) } }
        }
        // Numbers match on their last nine digits, so +254 712… and 0712… are one.
        byKey("Same number") { p -> p.phones.map { People.digits(it.number) }.filter { it.length >= 7 }.map { it.takeLast(9) } }
        byKey("Same email") { p -> p.emails.map { it.address.trim().lowercase() } }
        byKey("Same name") { p -> listOf(nameKey(p.name)).filter { k -> k.count { it.isLetter() } >= 3 } }
        return list.indices.groupBy { root(it) }.filter { it.value.size > 1 }
            .map { (r, members) -> Match(members.map { list[it] }, why[r] ?: "Same name") }
            .sortedBy { People.sortKey(it.people.first().name) }
    }
}
