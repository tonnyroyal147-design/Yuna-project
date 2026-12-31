package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.CallPlatform
import com.example.service.CallAssistantManager
import com.example.service.CallJournalDocumentStore
import com.example.service.CallMemoExtractor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CallMemoExtractorTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CallJournalDocumentStore.clearAll(context)
    }

    @Test
    fun extract_parsesAppositiveRelationshipPlatformAndNotes() {
        val res = CallMemoExtractor.extract(
            "Sarah, my sister, called on WhatsApp about picking up groceries at 5pm"
        )
        assertEquals("Sarah", res.callerName)
        assertEquals("Sister", res.relationship)
        assertEquals(CallPlatform.WHATSAPP, res.platform)
        assertTrue(res.notes.contains("picking up groceries", ignoreCase = true))
    }

    @Test
    fun extract_parsesWhoIsClauseAndTelegramHandle() {
        val res = CallMemoExtractor.extract(
            "Spoke with David Kim who is our client on Telegram @davidk regarding the invoice review"
        )
        assertEquals("David Kim", res.callerName)
        assertEquals("Client", res.relationship)
        assertEquals(CallPlatform.TELEGRAM, res.platform)
        assertEquals("@davidk", res.phoneOrHandle)
        assertTrue(res.notes.contains("invoice review", ignoreCase = true))
    }

    @Test
    fun extract_parsesRoleAsCallerNameWhenLeadingRoleUsed() {
        val res = CallMemoExtractor.extract(
            "Mom called saying dinner starts at 7 tonight"
        )
        assertEquals("Mom", res.callerName)
        assertEquals("Mom", res.relationship)
        assertTrue(res.notes.contains("dinner starts at 7", ignoreCase = true))
    }

    @Test
    fun logManualCallMemo_persistsExtractedCallAndLearnsPersonInDocument() {
        val extracted = CallMemoExtractor.extract(
            "Elena, my manager, called on Zoom about Monday sprint planning"
        )
        val logged = CallAssistantManager.logManualCallMemo(
            context = context,
            platform = extracted.platform ?: CallPlatform.PHONE,
            callerNameOrHandle = extracted.callerName,
            relationship = extracted.relationship,
            notes = extracted.notes
        )
        assertEquals("Elena", logged.callerLabel)
        assertEquals("Manager", logged.relationship)
        assertEquals("Zoom", logged.platform)

        val snap = CallJournalDocumentStore.loadSnapshot(context)
        assertEquals(1, snap.people.size)
        assertEquals("Elena", snap.people.first().displayName)
        assertEquals("Manager", snap.people.first().relationship)
        assertTrue(snap.documentText.contains("Monday sprint planning", ignoreCase = true))
    }
}
