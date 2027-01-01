package com.example.model

import androidx.annotation.StringRes
import com.example.R
import java.util.UUID

enum class LeadStage(
    val id: String,
    @StringRes val labelRes: Int
) {
    NEW("new", R.string.lead_stage_new),
    CONTACTED("contacted", R.string.lead_stage_contacted),
    FOLLOW_UP("follow_up", R.string.lead_stage_follow_up),
    WON("won", R.string.lead_stage_won),
    PAUSED("paused", R.string.lead_stage_paused);

    fun next(): LeadStage {
        val all = entries
        return all[(all.indexOf(this) + 1) % all.size]
    }

    companion object {
        fun fromId(id: String?): LeadStage =
            entries.firstOrNull { it.id == id } ?: NEW
    }
}

data class OutreachLead(
    val id: String = UUID.randomUUID().toString(),
    val company: String,
    val contactName: String = "",
    val email: String = "",
    val servicePitch: String = "",
    val notes: String = "",
    val stage: LeadStage = LeadStage.NEW,
    val followUpAtMs: Long = 0L,
    val draftSubject: String = "",
    val draftBody: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class DailyTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val done: Boolean = false
)

data class WeatherSnapshot(
    val cityLabel: String = "Nairobi",
    val tempC: Int? = null,
    val condition: String = "",
    val isOfflineFallback: Boolean = false
)

data class OutreachEmailDraft(
    val leadId: String,
    val toEmail: String,
    val subject: String,
    val body: String,
    val isPolishing: Boolean = false
)

object OutreachEmailDrafter {
    fun buildLocalDraft(lead: OutreachLead, senderName: String): OutreachEmailDraft {
        val recipient = lead.contactName.trim().ifBlank { "${lead.company} team" }
        val offer = lead.servicePitch.trim().ifBlank { "helping grow your online presence and bring in more clients" }
        val signOff = senderName.trim().ifBlank { "Best regards" }
        val (subject, body) = when (lead.stage) {
            LeadStage.NEW -> {
                "Quick idea for ${lead.company}" to
                    "Hi $recipient,\n\nI came across ${lead.company} and had a quick idea around $offer. " +
                    "Would you be open to a short 10-minute chat this week to see if it fits your goals?\n\n" +
                    "Best,\n$signOff"
            }
            LeadStage.CONTACTED, LeadStage.FOLLOW_UP -> {
                "Following up: ${lead.company}" to
                    "Hi $recipient,\n\nJust floating this back to the top of your inbox in case things got busy. " +
                    "I'd still love to share a quick plan for $offer whenever you have a few minutes.\n\n" +
                    "Warmly,\n$signOff"
            }
            LeadStage.WON -> {
                "Excited to kick off with ${lead.company}" to
                    "Hi $recipient,\n\nThanks again for choosing to work together! " +
                    "Here's a quick check-in to confirm our next step for $offer so we can hit the ground running.\n\n" +
                    "Cheers,\n$signOff"
            }
            LeadStage.PAUSED -> {
                "Checking back in with ${lead.company}" to
                    "Hi $recipient,\n\nHope things are going well at ${lead.company}. " +
                    "No rush at all — just let me know if $offer is back on your radar this quarter.\n\n" +
                    "Best,\n$signOff"
            }
        }
        return OutreachEmailDraft(
            leadId = lead.id,
            toEmail = lead.email.trim(),
            subject = lead.draftSubject.ifBlank { subject },
            body = lead.draftBody.ifBlank { body }
        )
    }

    fun dueOrOverdueCount(leads: List<OutreachLead>, nowMs: Long): Int =
        leads.count {
            it.stage != LeadStage.WON &&
                it.stage != LeadStage.PAUSED &&
                it.followUpAtMs in 1..nowMs
        }

    fun isDueNow(lead: OutreachLead, nowMs: Long): Boolean =
        lead.stage != LeadStage.WON &&
            lead.stage != LeadStage.PAUSED &&
            lead.followUpAtMs in 1..nowMs
}

object MorningBriefingFormatter {
    fun buildSpokenText(
        userName: String,
        timeLabel: String,
        weather: WeatherSnapshot,
        tasks: List<DailyTask>,
        activeReminders: List<YunaReminder>
    ): String {
        val sb = StringBuilder()
        if (userName.isNotBlank()) {
            sb.append("Good morning, ").append(userName.trim()).append("! ")
        } else {
            sb.append("Good morning! ")
        }
        sb.append("It's ").append(timeLabel).append(". ")
        if (weather.tempC != null && !weather.isOfflineFallback) {
            sb.append("In ").append(weather.cityLabel)
                .append(", it's ").append(weather.tempC).append(" degrees and ")
                .append(weather.condition.lowercase()).append(". ")
        } else {
            sb.append("Weather is offline right now. ")
        }
        val openTasks = tasks.filter { !it.done && it.title.isNotBlank() }.take(3)
        if (openTasks.isNotEmpty()) {
            sb.append("Your top ").append(openTasks.size)
                .append(if (openTasks.size == 1) " task is: " else " tasks are: ")
                .append(openTasks.joinToString(", ") { it.title }).append(". ")
        } else {
            sb.append("No top tasks listed yet. ")
        }
        val dueReminders = activeReminders.filter { it.enabled && !it.fired }
        if (dueReminders.isNotEmpty()) {
            sb.append("You have ").append(dueReminders.size)
                .append(if (dueReminders.size == 1) " reminder: " else " reminders, including ")
                .append(dueReminders.first().message).append(". ")
        } else {
            sb.append("No pending reminders. ")
        }
        sb.append("Let's make today awesome!")
        return sb.toString()
    }
}

enum class LifeGoalArea(val id: String, val label: String) {
    CAREER("career", "Career & Work"),
    LEARNING("learning", "Learning"),
    HEALTH("health", "Health & Energy"),
    CREATIVE("creative", "Creative"),
    FINANCE("finance", "Finance"),
    PERSONAL("personal", "Personal");

    companion object {
        fun fromId(id: String?): LifeGoalArea =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: PERSONAL
    }
}

data class LifeGoal(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val area: LifeGoalArea = LifeGoalArea.PERSONAL,
    val nextStep: String = "",
    val progressPercent: Int = 0,
    val isActive: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

enum class InboxDraftChannel(val id: String, val label: String) {
    SMS("sms", "SMS"),
    EMAIL("email", "Email"),
    CALL("call", "Call Note")
}

data class InboxDraftItem(
    val id: String = UUID.randomUUID().toString(),
    val channel: InboxDraftChannel = InboxDraftChannel.SMS,
    val recipient: String,
    val recipientHandle: String = "",
    val subject: String = "",
    val body: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val isSentOpened: Boolean = false
)

