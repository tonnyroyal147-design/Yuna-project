package com.example

import com.example.model.MemoryKind
import com.example.model.MemoryPhrases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryPhrasesTest {

    @Test
    fun extract_capturesNamesPreferencesAndProjects() {
        val notes = MemoryPhrases.extract(
            "My name is Zoë. I love reading fantasy. I'm working on a garden."
        )

        assertEquals(
            listOf(
                MemoryKind.NAME to "Zoë",
                MemoryKind.PREFERENCE to "topic: loves reading fantasy",
                MemoryKind.PREFERENCE to "area: working on a garden"
            ),
            notes.map { it.kind to it.value }
        )
    }

    @Test
    fun extract_skipsQuestionsSensitiveFactsAndVaguePreferences() {
        assertTrue(MemoryPhrases.extract("Do you remember that I like tea?").isEmpty())
        assertTrue(MemoryPhrases.extract("My password is 12345").isEmpty())
        assertTrue(MemoryPhrases.extract("I really like them").isEmpty())
    }
}
