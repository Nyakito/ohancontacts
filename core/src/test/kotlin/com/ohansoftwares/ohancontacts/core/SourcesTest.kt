package com.ohansoftwares.ohancontacts.core

import kotlin.test.assertEquals
import kotlin.test.Test

class SourcesTest {
    private val google = Sources.key("com.google", "me@gmail.com")
    private val telegram = Sources.key("org.telegram.messenger", "123")
    private val ana = Person(1, "a", "Ana", sources = setOf(google, telegram))
    private val ben = Person(2, "b", "Ben", sources = setOf(telegram))
    private val cy = Person(3, "c", "Cy") // account unknown: always shown

    @Test fun showsWhoeverAnyShownAccountHolds() {
        val all = listOf(ana, ben, cy)
        assertEquals(all, Sources.visible(all, emptySet()))
        // Telegram hidden: Ana stays through Google, Ben goes.
        assertEquals(listOf(ana, cy), Sources.visible(all, setOf(telegram)))
        // Google hidden: Ana is still in Telegram, which is shown.
        assertEquals(all, Sources.visible(all, setOf(google)))
        assertEquals(listOf(cy), Sources.visible(all, setOf(google, telegram)))
    }

    @Test fun countsAndKeys() {
        assertEquals(listOf(telegram to 2, google to 1), Sources.counts(listOf(ana, ben, cy)))
        assertEquals("com.google", Sources.type(google))
        assertEquals("me@gmail.com", Sources.name(google))
        assertEquals("|", Sources.key(null, null))
    }

    @Test fun neverHidesTheLastOne() {
        val all = listOf(google, telegram)
        assertEquals(setOf(telegram), Sources.toggle(all, emptySet(), telegram))
        assertEquals(setOf(telegram), Sources.toggle(all, setOf(telegram), google))
        assertEquals(emptySet<String>(), Sources.toggle(all, setOf(telegram), telegram))
    }
}
