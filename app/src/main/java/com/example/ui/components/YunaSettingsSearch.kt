package com.example.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.ui.graphics.vector.ImageVector

enum class SettingsShortcutTarget {
    PAGE_ACCOUNT,
    PAGE_APPEARANCE,
    PAGE_YUNA,
    PAGE_CAPABILITIES,
    PAGE_FLOATING,
    PAGE_SYNC,
    PAGE_APP,
    OPEN_VOICE,
    OPEN_MEMORY
}

data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val categoryLabel: String,
    val keywords: String,
    val icon: ImageVector,
    val target: SettingsShortcutTarget,
    val testTag: String
)

object YunaSettingsCatalog {
    val entries: List<SettingsSearchEntry> = listOf(
        SettingsSearchEntry(
            id = "account_name",
            title = "Account & Name",
            subtitle = "Your name, clear chat, forget me",
            categoryLabel = "Account",
            keywords = "account name profile user clear chat delete forget privacy reset data",
            icon = Icons.Rounded.Person,
            target = SettingsShortcutTarget.PAGE_ACCOUNT,
            testTag = "settings_search_result_account"
        ),
        SettingsSearchEntry(
            id = "appearance",
            title = "Appearance & Room",
            subtitle = "Outfits, accessories, room, dark mode, 2D/3D",
            categoryLabel = "Personalize",
            keywords = "appearance outfit clothes accessory room theme dark light mode 2d 3d vrm auto walk glow pillow",
            icon = Icons.Rounded.Palette,
            target = SettingsShortcutTarget.PAGE_APPEARANCE,
            testTag = "settings_search_result_appearance"
        ),
        SettingsSearchEntry(
            id = "your_yuna",
            title = "Your Yuna",
            subtitle = "Personality, voice replies, calm mode, chatty mode",
            categoryLabel = "Personalize",
            keywords = "yuna personality cuteness voice replies calm chatty climb chibi avatar size",
            icon = Icons.Rounded.Favorite,
            target = SettingsShortcutTarget.PAGE_YUNA,
            testTag = "settings_search_result_yuna"
        ),
        SettingsSearchEntry(
            id = "voice",
            title = "Voice Studio",
            subtitle = "Voice profile, pitch, formant, wake word, cloning",
            categoryLabel = "Voice & Memory",
            keywords = "voice pitch formant speed clone piper elevenlabs tts wake word microphone offline",
            icon = Icons.Rounded.GraphicEq,
            target = SettingsShortcutTarget.OPEN_VOICE,
            testTag = "settings_search_result_voice"
        ),
        SettingsSearchEntry(
            id = "memory",
            title = "Memory",
            subtitle = "Review, edit, or delete facts Yuna remembers",
            categoryLabel = "Voice & Memory",
            keywords = "memory facts notes preferences remember recall edit delete",
            icon = Icons.Rounded.Psychology,
            target = SettingsShortcutTarget.OPEN_MEMORY,
            testTag = "settings_search_result_memory"
        ),
        SettingsSearchEntry(
            id = "capabilities",
            title = "Capabilities & AI",
            subtitle = "AI models, Hands mode, Call Assistant, streaming, music",
            categoryLabel = "Tools & System",
            keywords = "capabilities ai models gemini offline private hands mode call assistant screening streaming music accessibility widget",
            icon = Icons.Rounded.Tune,
            target = SettingsShortcutTarget.PAGE_CAPABILITIES,
            testTag = "settings_search_result_capabilities"
        ),
        SettingsSearchEntry(
            id = "floating",
            title = "Floating Ball",
            subtitle = "Overlay size, opacity, speech bubble, pinned shortcuts",
            categoryLabel = "Tools & System",
            keywords = "floating ball overlay bubble opacity size shortcuts pop out accessibility ledge",
            icon = Icons.Rounded.Widgets,
            target = SettingsShortcutTarget.PAGE_FLOATING,
            testTag = "settings_search_result_floating"
        ),
        SettingsSearchEntry(
            id = "sync",
            title = "Sync & Data",
            subtitle = "Backup folder, sync now, restore, export",
            categoryLabel = "Tools & System",
            keywords = "sync backup folder restore export import data drive storage",
            icon = Icons.Rounded.Refresh,
            target = SettingsShortcutTarget.PAGE_SYNC,
            testTag = "settings_search_result_sync"
        ),
        SettingsSearchEntry(
            id = "app_updates",
            title = "App & Updates",
            subtitle = "Version info, GitHub update check, Android permissions",
            categoryLabel = "Tools & System",
            keywords = "app update version github check permissions settings info",
            icon = Icons.Rounded.AutoAwesome,
            target = SettingsShortcutTarget.PAGE_APP,
            testTag = "settings_search_result_app"
        )
    )

    fun filter(query: String): List<SettingsSearchEntry> {
        val cleaned = query.trim().lowercase()
        if (cleaned.isEmpty()) return emptyList()
        val tokens = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return entries.filter { entry ->
            val haystack = "${entry.title} ${entry.subtitle} ${entry.categoryLabel} ${entry.keywords}".lowercase()
            tokens.all { haystack.contains(it) }
        }
    }
}
