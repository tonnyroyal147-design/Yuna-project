package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.model.CallDirection
import com.example.model.CallEventLog
import com.example.model.CallPlatform
import com.example.model.CallerPersonProfile
import com.example.service.CallJournalDocumentStore
import com.example.service.SocialCallLauncher
import com.example.wake.DirectChatCommandRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YunaCallJournalTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        CallJournalDocumentStore.clearAll(context)
    }

    @Test
    fun appendCallEntry_writesMarkdownDocumentAndMergesReturningCaller() {
        val first = CallEventLog(
            id = "c1",
            timestampMs = 1_735_600_000_000L,
            callerLabel = "Mom",
            phoneNumber = "+15551234567",
            languageCode = "en-US",
            languageName = "English",
            actionTaken = "Answered",
            greetingUsed = "Hello!",
            platform = CallPlatform.WHATSAPP.displayName,
            direction = CallDirection.ANSWERED.label,
            relationship = "Mother",
            notes = "Asked about Sunday dinner"
        )
        val snap1 = CallJournalDocumentStore.appendCallEntry(context, first)

        val docFile = File(snap1.filePath)
        assertTrue(docFile.exists())
        val docText = docFile.readText(Charsets.UTF_8)
        assertTrue(docText.contains("# Yuna Call Journal"))
        assertTrue(docText.contains("## People I Know"))
        assertTrue(docText.contains("## Call History"))
        assertTrue(docText.contains("Mom"))
        assertTrue(docText.contains("Mother"))
        assertTrue(docText.contains("WhatsApp"))
        assertTrue(docText.contains("Answered"))
        assertTrue(docText.contains("Asked about Sunday dinner"))
        assertEquals(1, snap1.people.size)
        assertEquals(1, snap1.people.first().callCount)

        // Second call with only the phone number should recognize Mom and increment callCount
        val second = CallEventLog(
            id = "c2",
            timestampMs = 1_735_603_600_000L,
            callerLabel = "+15551234567",
            phoneNumber = "+15551234567",
            languageCode = "en-US",
            languageName = "English",
            actionTaken = "Incoming call",
            greetingUsed = "Hello!",
            platform = CallPlatform.PHONE.displayName,
            direction = CallDirection.INCOMING.label,
            notes = "Remind to bring dessert"
        )
        val snap2 = CallJournalDocumentStore.appendCallEntry(context, second)
        assertEquals(1, snap2.people.size)
        val learned = snap2.people.first()
        assertEquals("Mom", learned.displayName)
        assertEquals("Mother", learned.relationship)
        assertEquals(2, learned.callCount)
        assertTrue(learned.notes.contains("Sunday dinner"))
        assertTrue(learned.notes.contains("bring dessert"))
    }

    @Test
    fun directChatCommandRouter_routesSocialCallsAndAnswersCallerQueries() {
        CallJournalDocumentStore.upsertPersonProfile(
            context,
            CallerPersonProfile(
                id = "p_mom",
                displayName = "Mom",
                phoneOrHandle = "+15551234567",
                relationship = "Mother",
                preferredPlatform = CallPlatform.WHATSAPP.displayName,
                notes = "Prefers evening calls",
                callCount = 2,
                lastCalledAtMs = 1_735_603_600_000L
            )
        )

        val callReply = DirectChatCommandRouter.handle(context, "call Mom on WhatsApp", isLocked = false)
        assertNotNull(callReply)
        assertTrue(callReply!!.contains("WhatsApp"))
        assertTrue(callReply.contains("Call Journal"))

        val whoCalledReply = DirectChatCommandRouter.handle(context, "who called me", isLocked = false)
        assertNotNull(whoCalledReply)
        assertTrue(whoCalledReply!!.contains("Mom"))
        assertTrue(whoCalledReply.contains("WhatsApp"))

        val whoIsReply = DirectChatCommandRouter.handle(context, "who is Mom", isLocked = false)
        assertNotNull(whoIsReply)
        assertTrue(whoIsReply!!.contains("Mother"))
        assertTrue(whoIsReply.contains("Prefers evening calls"))
    }

    @Test
    fun socialCallLauncher_resolvesSavedPersonTarget() {
        CallJournalDocumentStore.upsertPersonProfile(
            context,
            CallerPersonProfile(
                id = "p_alex",
                displayName = "Alex",
                phoneOrHandle = "@alex_dev",
                relationship = "Teammate",
                preferredPlatform = CallPlatform.TELEGRAM.displayName,
                notes = "Project sync",
                callCount = 1,
                lastCalledAtMs = 1_735_603_600_000L
            )
        )

        val result = SocialCallLauncher.placeCall(context, CallPlatform.TELEGRAM, "Alex")
        assertEquals("Alex", result.resolvedName)
        assertEquals("@alex_dev", result.resolvedTarget)
        assertEquals("Teammate", result.relationship)
        assertEquals(CallPlatform.TELEGRAM, result.platform)
    }
}
