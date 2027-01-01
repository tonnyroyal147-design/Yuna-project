package com.example

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.model.MemoryRecord
import com.example.ui.components.YunaMemoryScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
class YunaMemoryBackupTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun viewModel_exportsAndRestoresMemoryBackupJsonWithDeduplication() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore()
        try {
            val vm = ViewModelProvider(
                store,
                ViewModelProvider.AndroidViewModelFactory.getInstance(app)
            )[YunaViewModel::class.java]

            vm.addMemoryRecord("Loves matcha lattes", "Profile")
            vm.addMemoryRecord("Studying Kotlin Compose", "Topics")

            val backupJson = vm.exportMemoryBackupJson()
            assertTrue(backupJson.contains("Loves matcha lattes"))
            assertTrue(backupJson.contains("Studying Kotlin Compose"))

            // Re-importing the exact same backup adds 0 duplicates
            assertEquals(0, vm.importMemoryBackupJson(backupJson))

            // Importing a backup containing one duplicate and one new item merges only the new item
            val mixedJson = """
                {
                  "version": 1,
                  "records": [
                    {"text": "loves matcha lattes", "category": "Profile", "source": "Backup"},
                    {"text": "Prefers concise summaries", "category": "Areas", "source": "Backup"}
                  ]
                }
            """.trimIndent()
            assertEquals(1, vm.importMemoryBackupJson(mixedJson))
            assertTrue(vm.uiState.value.memoryRecords.any { it.text == "Prefers concise summaries" })
            assertEquals(3, vm.uiState.value.memoryRecords.size)
        } finally {
            store.clear()
        }
    }

    @Test
    fun memoryScreen_filtersByCategoryBucketAndRestoresFromBackupDialog() {
        var importedPayload: String? = null
        val records = listOf(
            MemoryRecord(id = "1", text = "My name is Alex", category = "Profile"),
            MemoryRecord(id = "2", text = "Interested in robotics", category = "Topics"),
            MemoryRecord(id = "3", text = "Works on Android apps", category = "Areas")
        )

        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                YunaMemoryScreen(
                    records = records,
                    onAddMemory = { _, _ -> },
                    onEditMemory = { _, _, _ -> },
                    onDeleteMemory = {},
                    onExportBackupJson = { """{"version":1,"records":[]}""" },
                    onImportBackupJson = { raw ->
                        importedPayload = raw
                        1
                    },
                    onDismiss = {}
                )
            }
        }

        // All visible initially
        composeRule.onNodeWithText("My name is Alex").assertIsDisplayed()
        composeRule.onNodeWithText("Interested in robotics").assertIsDisplayed()

        // Filter to Topics only
        composeRule.onNodeWithTag("memory_filter_topics").performClick()
        composeRule.onNodeWithText("Interested in robotics").assertIsDisplayed()
        composeRule.onNodeWithText("My name is Alex").assertDoesNotExist()

        // Open Backup & Restore dialog cleanly
        composeRule.onNodeWithTag("memory_backup_button").performClick()
        composeRule.onNodeWithTag("memory_backup_copy").assertIsDisplayed()
        composeRule.onNodeWithTag("memory_backup_share").assertIsDisplayed()
        composeRule.onNodeWithTag("memory_restore_input").assertIsDisplayed()
    }

    @Test
    fun memoryBackupDialog_copiesAndRestoresJsonPayload() {
        var copied = false
        var importedPayload: String? = null
        composeRule.setContent {
            YunaTheme(darkTheme = false) {
                com.example.ui.components.MemoryBackupDialog(
                    recordCount = 2,
                    onCopyJson = {
                        copied = true
                        """{"version":1,"records":[]}"""
                    },
                    onShareJson = {},
                    onImportJson = { raw ->
                        importedPayload = raw
                        1
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("memory_backup_copy").assertIsDisplayed().performClick()
        assertTrue(copied)
        composeRule.onNodeWithTag("memory_backup_share").assertIsDisplayed()

        val payload = """[{"text":"Drinks espresso","category":"Profile"}]"""
        composeRule.onNodeWithTag("memory_restore_input").performTextReplacement(payload)
        composeRule.onNodeWithTag("memory_restore_confirm").performClick()
        assertEquals(payload, importedPayload)
        composeRule.onNodeWithTag("memory_backup_status").assertIsDisplayed()
    }
}
