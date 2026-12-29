package com.klearjournal.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JournalModelsTest {

    @Test
    fun `mood lookup resolves known codes and returns null for unknown`() {
        assertEquals(JournalMood.HAPPY, JournalMood.fromCode("HAPPY"))
        assertEquals(JournalMood.GRATEFUL, JournalMood.fromCode("GRATEFUL"))
        assertNull(JournalMood.fromCode("UNKNOWN"))
        assertNull(JournalMood.fromCode(null))
    }
}
