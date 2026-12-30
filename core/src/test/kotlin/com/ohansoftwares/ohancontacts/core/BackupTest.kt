package com.ohansoftwares.ohancontacts.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackupTest {
    @Test fun favouritesAndGroupsComeBack() {
        val p = Person(1, "a", "Amina Otieno", listOf(Phone("+254 712 345 678")), starred = true, birthday = Birthday(3, 14))
        val text = VCard.write(listOf(p)) { listOf("Family", "Work, old") }
        assertTrue("CATEGORIES:Family,Work\\, old" in text)
        val d = VCard.read(text).single()
        assertTrue(d.starred)
        assertEquals(listOf("Family", "Work, old"), d.groups)
        assertEquals("14 March", d.birthday)
    }

    @Test fun plainCardsStayPlain() {
        val d = VCard.read(VCard.write(Person(2, "b", "Ben", listOf(Phone("0712 000 111"))))).single()
        assertFalse(d.starred)
        assertEquals(emptyList(), d.groups)
    }

    @Test fun googleExportCategories() {
        val d = VCard.read("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Cleo\r\nTEL:0712 999 000\r\nCATEGORIES:myContacts,starred,Book club\r\nEND:VCARD\r\n").single()
        assertTrue(d.starred)
        assertEquals(listOf("Book club"), d.groups)
    }

    @Test fun cleanedKeepsTheBackup() {
        val d = Draft("  Dee ", listOf(Phone("0712 1")), starred = true, groups = listOf(" Family ", "", "Family")).cleaned()
        assertTrue(d.starred)
        assertEquals(listOf("Family"), d.groups)
    }
}
