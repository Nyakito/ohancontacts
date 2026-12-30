package com.ohansoftwares.ohancontacts.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PeopleTest {
    private fun p(name: String, vararg numbers: String, email: String? = null) =
        Person(name.hashCode().toLong(), name, name, numbers.map { Phone(it) }, listOfNotNull(email?.let { Email(it) }))

    private val list = listOf(
        p("Amani Otieno", "+254 712 345 678"),
        p("Zoë Wanjiru", "0722 000 111", email = "zoe@example.com"),
        p("Brian Kip", "0733 444 555"),
        p("otis"),
        p("+254 700 123"),
    )

    @Test fun numbersMatchWithOrWithoutCountryCode() {
        assertTrue(People.numberMatches("0712 345", "+254 712 345 678"))
        assertTrue(People.numberMatches("+254712345", "0712 345 678"))
        assertTrue(People.numberMatches("712-345", "+254712345678"))
        assertFalse(People.numberMatches("12", "+254712345678"))
        assertFalse(People.numberMatches("0799", "+254712345678"))
        assertTrue(People.numberMatches("0733", "+254 733 444 555"))
        assertFalse(People.numberMatches("0733", "+254 711 733 111")) // 733 in the middle is not a match
    }

    @Test fun searchRanksNamesFirst() {
        assertEquals(listOf("otis", "Amani Otieno"), People.search(list, "oti").map { it.name })
        assertEquals("Amani Otieno", People.search(list, "ot am").single().name)
        assertEquals("Zoë Wanjiru", People.search(list, "zoe").single().name)
        assertEquals("Zoë Wanjiru", People.search(list, "example").single().name)
        assertEquals("Brian Kip", People.search(list, "0733").single().name)
        assertEquals("Amani Otieno", People.search(list, "ao").single().name)
    }

    @Test fun sortingAndSections() {
        assertEquals(listOf("Amani Otieno", "Brian Kip", "otis", "Zoë Wanjiru", "+254 700 123"), People.sorted(list).map { it.name })
        assertEquals("Z", People.section("Zoë"))
        assertEquals("#", People.section("+254"))
        assertEquals("E", People.section("Émile"))
        assertEquals(listOf("A", "B", "O", "Z", "#"), People.letters(People.sorted(list)))
    }

    @Test fun initials() {
        assertEquals("AO", People.initials("Amani Otieno"))
        assertEquals("K", People.initials("kim"))
        assertEquals("MW", People.initials("Mary Ann Wambui"))
        assertEquals("#", People.initials("+254 700"))
    }

    @Test fun drafts() {
        assertEquals("Add a name or a number", Draft().problem())
        assertNull(Draft("Kim").problem())
        assertEquals("Check the email kim@", Draft("Kim", emails = listOf(Email("kim@"))).problem())
        assertEquals(Draft("Kim Lee", emptyList(), emptyList()), Draft("  Kim   Lee ", listOf(Phone(" ")), listOf(Email(""))).cleaned())
    }
}
