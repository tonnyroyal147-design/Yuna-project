package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.WebSearchClient
import com.example.knowledge.KnowledgeDocumentImporter
import com.example.knowledge.KnowledgeLibraryDatabase
import com.example.model.ActionLogCategory
import com.example.model.ActionLogEntry
import com.example.model.ActionLogSanitizer
import com.example.model.ChattyModeController
import com.example.model.MemoryRecord
import com.example.model.ParsedToolIntent
import com.example.model.YunaToolCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YunaStages6To8Test {

    @Test
    fun actionLogSanitizer_redactsSecretsAndCapsAt100() {
        val rawApiKey = "Connected with api_key=sk-1234567890abcdefghij and AIzaSyDummyKeyValue123456789012"
        val sanitized = ActionLogSanitizer.sanitize(rawApiKey)
        assertFalse(sanitized.contains("sk-1234567890"))
        assertFalse(sanitized.contains("AIzaSyDummyKeyValue"))
        assertTrue(sanitized.contains("[redacted]"))

        val rawSecrets = "password=mySecretPassword1 pin: 1234 otp=654321 card 4111 1111 1111 1111"
        val sanitizedSecrets = ActionLogSanitizer.sanitize(rawSecrets)
        assertFalse(sanitizedSecrets.contains("mySecretPassword1"))
        assertFalse(sanitizedSecrets.contains("654321"))
        assertFalse(sanitizedSecrets.contains("4111 1111 1111 1111"))

        var log = emptyList<ActionLogEntry>()
        for (i in 1..120) {
            log = ActionLogSanitizer.appendEntry(
                current = log,
                category = ActionLogCategory.TOOL,
                title = "Action $i",
                detail = "Detail $i",
                timestampMs = 1_700_000_000_000L + i
            )
        }
        assertEquals(100, log.size)
        assertEquals("Action 120", log.first().title)
    }

    @Test
    fun toolCommandParser_parsesSafeDraftIntents() {
        assertEquals(
            ParsedToolIntent.WebSearch("jetpack compose fts4"),
            YunaToolCommandParser.parse("search the web for jetpack compose fts4")
        )
        assertEquals(
            ParsedToolIntent.AddCalendarEvent("Dentist Friday 3pm"),
            YunaToolCommandParser.parse("add to calendar: Dentist Friday 3pm")
        )
        assertEquals(
            ParsedToolIntent.Navigate("Westlands Mall"),
            YunaToolCommandParser.parse("navigate to Westlands Mall")
        )
        assertEquals(
            ParsedToolIntent.OpenApp("Spotify"),
            YunaToolCommandParser.parse("open Spotify")
        )
        assertEquals(
            ParsedToolIntent.PrepareCall("+254700000001"),
            YunaToolCommandParser.parse("call +254700000001")
        )
        assertEquals(
            ParsedToolIntent.PrepareSms("+254700000001", "On my way"),
            YunaToolCommandParser.parse("text +254700000001 saying On my way")
        )
        assertEquals(
            ParsedToolIntent.PrepareEmail("alice@example.com", "Project update", ""),
            YunaToolCommandParser.parse("email alice@example.com subject Project update")
        )
    }

    @Test
    fun webSearchClient_parsesRealSourcesAndDeduplicatesUrls() {
        val sampleJson = """
            {
              "Heading": "Kotlin",
              "AbstractText": "Kotlin is a cross-platform, statically typed language.",
              "AbstractURL": "https://en.wikipedia.org/wiki/Kotlin_(programming_language)",
              "RelatedTopics": [
                {
                  "Text": "Kotlin - Official language site for JVM and Android.",
                  "FirstURL": "https://kotlinlang.org/"
                },
                {
                  "Text": "Duplicate Kotlin Wikipedia link",
                  "FirstURL": "https://en.wikipedia.org/wiki/Kotlin_(programming_language)"
                },
                {
                  "Name": "Nested",
                  "Topics": [
                    {
                      "Text": "Jetpack Compose - Modern Android UI toolkit.",
                      "FirstURL": "https://developer.android.com/compose"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsed = WebSearchClient().parseDuckDuckGoJson(sampleJson, maxResults = 6)
        assertEquals(3, parsed.size)
        assertEquals("https://en.wikipedia.org/wiki/Kotlin_(programming_language)", parsed[0].url)
        assertEquals("https://kotlinlang.org/", parsed[1].url)
        assertEquals("https://developer.android.com/compose", parsed[2].url)
    }

    @Test
    fun knowledgeLibraryDatabase_indexesSearchesAndDeletesOfflineGuides() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = KnowledgeLibraryDatabase(app)
        try {
            val guideText = """
                Welcome to the Solar Inverter User Manual.
                Troubleshooting error E42: check the battery fuse and solar array breaker.
                For daily maintenance, wipe dust from the panels every two weeks.
            """.trimIndent()
            val doc = db.upsertDocument(
                id = "doc_test_solar",
                fileName = "solar_manual.md",
                mimeType = "text/markdown",
                sizeBytes = guideText.toByteArray().size.toLong(),
                fullText = guideText
            )
            assertTrue(doc.chunkCount >= 1)
            assertTrue(db.listDocuments().any { it.id == "doc_test_solar" })

            val hits = db.searchRelevantChunks("how to fix error E42 fuse", limit = 3)
            assertTrue(hits.isNotEmpty())
            assertEquals("solar_manual.md", hits.first().fileName)
            assertTrue(hits.first().content.contains("E42"))

            val ftsQuery = KnowledgeLibraryDatabase.buildFtsQuery("What does the manual say about batteries?")
            assertTrue(ftsQuery.contains("manual*"))
            assertTrue(ftsQuery.contains("batteries*"))

            db.deleteDocument("doc_test_solar")
            assertFalse(db.listDocuments().any { it.id == "doc_test_solar" })
            assertTrue(db.searchRelevantChunks("E42").isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun pdfTextExtractor_extractsTjAndArrayTjLiterals() {
        val fakePdf = """
            %PDF-1.4
            BT
            (Solar Manual Introduction) Tj
            [(Battery ) (Maintenance ) (Guide)] TJ
            ET
        """.trimIndent().toByteArray(Charsets.ISO_8859_1)

        val extracted = KnowledgeDocumentImporter.extractPdfTextStrings(fakePdf)
        assertTrue(extracted.contains("Solar Manual Introduction"))
        assertTrue(extracted.contains("Battery Maintenance Guide"))
    }

    @Test
    fun chattyModeController_enforcesDefaultOffCooldownAndQuietGuards() {
        val t0 = 1_700_000_000_000L
        assertFalse(
            ChattyModeController.shouldEmitComment(
                enabled = false,
                isGameActive = false,
                isSleeping = false,
                isBusy = false,
                lastCommentAtMs = 0L,
                nowMs = t0
            )
        )
        assertTrue(
            ChattyModeController.shouldEmitComment(
                enabled = true,
                isGameActive = false,
                isSleeping = false,
                isBusy = false,
                lastCommentAtMs = 0L,
                nowMs = t0
            )
        )
        assertFalse(
            ChattyModeController.shouldEmitComment(
                enabled = true,
                isGameActive = false,
                isSleeping = false,
                isBusy = false,
                lastCommentAtMs = t0,
                nowMs = t0 + 9 * 60_000L
            )
        )
        assertTrue(
            ChattyModeController.shouldEmitComment(
                enabled = true,
                isGameActive = false,
                isSleeping = false,
                isBusy = false,
                lastCommentAtMs = t0,
                nowMs = t0 + 10 * 60_000L
            )
        )
        // Never during games, sleep, or busy states
        assertFalse(ChattyModeController.shouldEmitComment(true, true, false, false, 0L, t0))
        assertFalse(ChattyModeController.shouldEmitComment(true, false, true, false, 0L, t0))
        assertFalse(ChattyModeController.shouldEmitComment(true, false, false, true, 0L, t0))
    }

    @Test
    fun memoryRecord_supportsSourceDateAndFiltering() {
        val records = listOf(
            MemoryRecord(text = "Prefers dark mode", source = "Chat", category = "Preference", createdAtMs = 1_700_000_000_000L),
            MemoryRecord(text = "Solar manual uses E42 code", source = "Screen", category = "Screen", createdAtMs = 1_700_086_400_000L)
        )
        assertTrue(records[0].formattedDate().isNotBlank())
        val match = records.filter { it.source.equals("Screen", ignoreCase = true) }
        assertEquals(1, match.size)
        assertEquals("Solar manual uses E42 code", match.first().text)
    }
}
