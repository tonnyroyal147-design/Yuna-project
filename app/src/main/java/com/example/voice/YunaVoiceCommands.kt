package com.example.voice

import com.example.model.YunaMode
import com.example.model.YunaOutfit

sealed interface YunaVoiceCommand {
    data object OpenGames : YunaVoiceCommand
    data object OpenOutfitPicker : YunaVoiceCommand
    data object OpenMoodCheckIn : YunaVoiceCommand
    data class SwitchOutfit(val outfit: YunaOutfit) : YunaVoiceCommand
    data class SwitchMode(val mode: YunaMode) : YunaVoiceCommand
    data object CycleRoom : YunaVoiceCommand
    data object StartFocusTimer : YunaVoiceCommand
    data object PauseFocusTimer : YunaVoiceCommand
    data object ResetFocusTimer : YunaVoiceCommand
    data object Sleep : YunaVoiceCommand
    data object Wake : YunaVoiceCommand
    data object ReadScreen : YunaVoiceCommand
    data class SetHandsFree(val enabled: Boolean) : YunaVoiceCommand
}

/**
 * Lightweight on-device parser for short voice and typed companion commands.
 * Long conversational messages are intentionally left alone so they go to Gemini.
 */
object YunaVoiceCommands {

    fun parse(rawText: String): YunaVoiceCommand? {
        val norm = rawText
            .lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (norm.isBlank()) return null

        val words = norm.split(" ")
        if (words.size > 6 || norm.length > 44) return null

        return when {
            // Hands-free toggles
            norm == "hands free on" || norm == "enable hands free" ||
                norm == "turn on hands free" || norm == "start hands free" ->
                YunaVoiceCommand.SetHandsFree(true)

            norm == "hands free off" || norm == "disable hands free" ||
                norm == "turn off hands free" || norm == "stop hands free" ||
                norm == "stop listening" ->
                YunaVoiceCommand.SetHandsFree(false)

            // Mini-games
            norm == "open games" || norm == "open game" || norm == "show games" ||
                norm == "play games" || norm == "games" || norm.contains("open games") ->
                YunaVoiceCommand.OpenGames

            // Mood check-in
            norm == "mood check in" || norm == "daily check in" || norm == "check in" ||
                norm == "open mood" || norm == "log mood" || norm == "mood tracker" ->
                YunaVoiceCommand.OpenMoodCheckIn

            // Outfit picker sheet
            norm == "open outfits" || norm == "show outfits" || norm == "pick outfit" ||
                norm == "change outfit" || norm == "outfit menu" || norm == "outfits" ->
                YunaVoiceCommand.OpenOutfitPicker

            // Specific outfits
            (norm.contains("idol") && (norm.contains("outfit") || norm.contains("wear") || norm.contains("switch") || norm.contains("change") || words.size <= 2)) ->
                YunaVoiceCommand.SwitchOutfit(YunaOutfit.IDOL)

            (norm.contains("cozy") || norm.contains("cardigan")) &&
                (norm.contains("outfit") || norm.contains("wear") || norm.contains("switch") || norm.contains("change") || words.size <= 2) ->
                YunaVoiceCommand.SwitchOutfit(YunaOutfit.COZY)

            (norm.contains("nightfall") || norm.contains("dark cyber")) &&
                (norm.contains("outfit") || norm.contains("wear") || norm.contains("switch") || norm.contains("change") || words.size <= 2) ->
                YunaVoiceCommand.SwitchOutfit(YunaOutfit.NIGHTFALL)

            (norm.contains("hoodie") || norm.contains("signature") || norm.contains("default outfit")) ->
                YunaVoiceCommand.SwitchOutfit(YunaOutfit.SIGNATURE)

            // Companion modes
            norm == "gaming mode" || norm == "game mode" || norm == "switch to gaming" || norm == "gaming buddy" ->
                YunaVoiceCommand.SwitchMode(YunaMode.GAMING)

            norm == "study mode" || norm == "switch to study" || norm == "study helper" ->
                YunaVoiceCommand.SwitchMode(YunaMode.STUDY)

            norm == "work mode" || norm == "switch to work" || norm == "work assistant" ->
                YunaVoiceCommand.SwitchMode(YunaMode.WORK)

            norm == "chat mode" || norm == "switch to chat" || norm == "just chat" ->
                YunaVoiceCommand.SwitchMode(YunaMode.CHAT)

            // Room backdrop
            norm == "change room" || norm == "next room" || norm == "switch room" || norm == "change backdrop" ->
                YunaVoiceCommand.CycleRoom

            // Focus timer
            norm == "start timer" || norm == "start focus" || norm == "start focus timer" || norm == "resume timer" ->
                YunaVoiceCommand.StartFocusTimer

            norm == "pause timer" || norm == "stop timer" || norm == "pause focus" || norm == "pause focus timer" ->
                YunaVoiceCommand.PauseFocusTimer

            norm == "reset timer" || norm == "reset focus" || norm == "reset focus timer" ->
                YunaVoiceCommand.ResetFocusTimer

            // Sleep / wake
            norm == "go to sleep" || norm == "sleep mode" || norm == "goodnight yuna" || norm == "nap time" || norm == "sleep" ->
                YunaVoiceCommand.Sleep

            norm == "wake up" || norm == "wake up yuna" || norm == "hey yuna" || norm == "hi yuna" ->
                YunaVoiceCommand.Wake

            // One-shot screen reading
            norm.contains("on my screen") || norm.contains("read my screen") ||
                norm.contains("explain my screen") || norm.contains("look at my screen") ||
                norm.contains("describe my screen") || norm.contains("see my screen") ->
                YunaVoiceCommand.ReadScreen

            else -> null
        }
    }
}
