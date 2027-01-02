package com.ohansoftwares.ohancontacts.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LabelsTest {
    @Test fun chipsMatchWhateverTheCase() {
        assertEquals("WhatsApp", Labels.chip("whatsapp"))
        assertEquals("Office", Labels.chip(" Office "))
        assertEquals("Mobile", Labels.chip("Mobile"))
    }

    @Test fun ownWordsAreNoChip() {
        assertNull(Labels.chip("Safaricom"))
        assertNull(Labels.chip("Work mobile"))
    }

    @Test fun cleanedKeepsLabels() {
        val d = Draft("Amani", listOf(Phone("0712 345 678", "Work"), Phone("+254 700 111 222", "WhatsApp"), Phone(" 0733 ", "  my   sister ")))
        assertEquals(listOf("Work", "WhatsApp", "my sister"), d.cleaned().phones.map { it.label })
    }

    @Test fun blankLabelIsMobile() {
        assertEquals("Mobile", Draft("Amani", listOf(Phone("0712 345 678", "  "))).cleaned().phones.single().label)
    }

    @Test fun editingKeepsEachNumbersLabel() {
        val p = Person(1, "k", "Amani", listOf(Phone("0712", "Home"), Phone("0733", "Pager")))
        assertEquals(listOf("Home", "Pager"), Draft.of(p).cleaned().phones.map { it.label })
    }

    @Test fun whatsappNumberOnlyWhenThereIsOne() {
        val a = Phone("0712", "Mobile"); val b = Phone("0733", "WhatsApp"); val c = Phone("0744", "whatsapp")
        assertEquals(b, Labels.whatsapp(listOf(a, b)))
        assertNull(Labels.whatsapp(listOf(a)))
        assertNull(Labels.whatsapp(listOf(b, c)))
    }
}
