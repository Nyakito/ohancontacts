package com.ohansoftwares.ohancontacts.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BirthdayTest {
    @Test fun parsesStoredAndTyped() {
        assertEquals(Birthday(3, 14, 1990), Birthday.parse("1990-03-14"))
        assertEquals(Birthday(3, 14), Birthday.parse("--03-14"))
        assertEquals(Birthday(3, 14), Birthday.parse("--0314"))
        assertEquals(Birthday(3, 14, 1990), Birthday.parse("19900314"))
        assertEquals(Birthday(3, 14, 1990), Birthday.parse("14 March 1990"))
        assertEquals(Birthday(3, 14), Birthday.parse("14 mar"))
        assertEquals(Birthday(3, 14), Birthday.parse("March 14th"))
        assertEquals(Birthday(3, 14, 1990), Birthday.parse("14/03/1990"))
        assertEquals(Birthday(3, 4), Birthday.parse("4.3."))
        assertNull(Birthday.parse("31 April"))
        assertNull(Birthday.parse("29 Feb 2023"))
        assertNull(Birthday.parse("soon"))
    }

    @Test fun storesAndShows() {
        assertEquals("1990-03-14", Birthday(3, 14, 1990).stored())
        assertEquals("--03-14", Birthday(3, 14).stored())
        assertEquals("14 March 1990", Birthday(3, 14, 1990).words())
        assertEquals(Birthday(3, 14, 1990), Birthday.parse(Birthday(3, 14, 1990).words()))
    }

    @Test fun nextAndAge() {
        val today = LocalDate.of(2026, 12, 30)
        assertEquals(0, Birthday(12, 30).daysUntil(today))
        assertEquals(3, Birthday(1, 2, 2000).daysUntil(today))
        assertEquals(27, Birthday(1, 2, 2000).turns(today))
        assertEquals(LocalDate.of(2027, 2, 28), Birthday(2, 29, 2000).next(today))
        assertEquals(LocalDate.of(2028, 2, 29), Birthday(2, 29, 2000).next(LocalDate.of(2028, 1, 1)))
    }

    @Test fun upcomingIsSoonestFirst() {
        val today = LocalDate.of(2026, 12, 30)
        val list = listOf(
            Person(1, "1", "Late", birthday = Birthday(12, 1)),
            Person(2, "2", "Soon", birthday = Birthday(1, 1)),
            Person(3, "3", "None"),
            Person(4, "4", "Now", birthday = Birthday(12, 30)),
        )
        val u = Birthdays.upcoming(list, today)
        assertEquals(listOf("Now", "Soon", "Late"), u.map { it.person.name })
        assertEquals("Today", Birthdays.whenText(u[0]))
        assertEquals("In 2 days", Birthdays.whenText(u[1]))
        assertEquals("1 December", Birthdays.whenText(u[2]))
    }
}

class VCardTest {
    private val amani = Person(1, "1", "Amani Otieno", listOf(Phone("+254 712 345 678"), Phone("+254 20 555 0101", "Work")),
        listOf(Email("amani@example.com")), birthday = Birthday(3, 14, 1990))

    @Test fun writesVersion3() {
        val v = VCard.write(amani)
        assertTrue(v.startsWith("BEGIN:VCARD\r\nVERSION:3.0\r\nFN:Amani Otieno\r\nN:Otieno;Amani;;;\r\n"))
        assertTrue("TEL;TYPE=CELL:+254 712 345 678\r\n" in v)
        assertTrue("TEL;TYPE=WORK:+254 20 555 0101\r\n" in v)
        assertTrue("EMAIL;TYPE=INTERNET,HOME:amani@example.com\r\n" in v)
        assertTrue("BDAY:1990-03-14\r\n" in v)
    }

    @Test fun roundTrips() {
        val d = VCard.read(VCard.write(listOf(amani, Person(2, "2", "Kim; \"K\", Jr", listOf(Phone("0700 111 222")))))).map { it.cleaned() }
        assertEquals(2, d.size)
        assertEquals("Amani Otieno", d[0].name)
        assertEquals(listOf(Phone("+254 712 345 678", "Mobile"), Phone("+254 20 555 0101", "Work")), d[0].phones)
        assertEquals("14 March 1990", d[0].birthday)
        assertEquals("Kim; \"K\", Jr", d[1].name)
    }

    @Test fun readsOtherPhones() {
        val v21 = """
            BEGIN:VCARD
            VERSION:2.1
            N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:Mw=C3=A9ngi;Zo=C3=AB;;;
            TEL;CELL;PREF:+254700000001
            TEL;HOME:020 1234
            END:VCARD
            BEGIN:VCARD
            VERSION:4.0
            FN:Brian
             Kiprono
            item1.TEL;VALUE=uri;TYPE="voice,work":tel:+254-733-444-555
            EMAIL;TYPE=work:brian@example.com
            BDAY:--0705
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            NOTE:nothing useful
            END:VCARD
        """.trimIndent()
        val d = VCard.read(v21)
        assertEquals(2, d.size)
        assertEquals("Zoë Mwéngi", d[0].name)
        assertEquals(listOf(Phone("+254700000001", "Mobile"), Phone("020 1234", "Home")), d[0].phones)
        assertEquals("BrianKiprono", d[1].name) // folded line joins exactly
        assertEquals(listOf(Phone("+254-733-444-555", "Work")), d[1].phones)
        assertEquals("Work", d[1].emails.single().label)
        assertEquals("5 July", d[1].birthday)
    }

    @Test fun foldsLongLines() {
        val long = Person(3, "3", "A".repeat(100))
        val lines = VCard.write(long).split("\r\n")
        assertTrue(lines.all { it.toByteArray().size <= 75 })
        assertEquals("A".repeat(100), VCard.read(VCard.write(long)).single().name)
    }
}

class DuplicatesTest {
    @Test fun findsSameNumberEmailOrName() {
        val list = listOf(
            Person(1, "1", "Amani Otieno", listOf(Phone("+254 712 345 678"))),
            Person(2, "2", "Amani O", listOf(Phone("0712 345678"))),
            Person(3, "3", "Brian", emails = listOf(Email("b@example.com"))),
            Person(4, "4", "Brian K", emails = listOf(Email("B@Example.com "))),
            Person(5, "5", "Chebet Langat"),
            Person(6, "6", "chebet  langat"),
            Person(7, "7", "Daniel", listOf(Phone("+254 722 100 200"))),
            Person(8, "8", "Al"), Person(9, "9", "Al"), // too short to call a match
        )
        val d = Duplicates.find(list)
        assertEquals(3, d.size)
        assertEquals(listOf(1L, 2L), d[0].people.map { it.id }); assertEquals("Same number", d[0].reason)
        assertEquals(listOf(3L, 4L), d[1].people.map { it.id }); assertEquals("Same email", d[1].reason)
        assertEquals(listOf(5L, 6L), d[2].people.map { it.id }); assertEquals("Same name", d[2].reason)
    }

    @Test fun importSkipsOnlyPeopleAlreadyHere() {
        val here = listOf(
            Person(1, "1", "Amani Otieno", listOf(Phone("+254 712 345 678"))),
            Person(2, "2", "Home", listOf(Phone("020 555 0101"))),
        )
        assertTrue(Duplicates.already(Draft("amani  otieno", listOf(Phone("0712 345678"))), here))
        // Same number, different name: a new person sharing a line, so it is added.
        assertTrue(!Duplicates.already(Draft("Brian", listOf(Phone("020 555 0101"))), here))
        // Same name, different number: could be someone else, so it is added.
        assertTrue(!Duplicates.already(Draft("Amani Otieno", listOf(Phone("0799 000111"))), here))
    }
}
