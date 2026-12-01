package com.travelmate.app

import com.travelmate.app.data.WipeList
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** "Erase all data" must cover every settings file and private file the app creates, or the file must be on the documented keep list. */
class WipeCoverageTest {
    private val src = File("src/main/java").takeIf { it.isDirectory } ?: File("app/src/main/java")
    private val intentExtras = setOf("tm_group", "tm_sub", "tm_skip_lock")      // names of intent extras, not settings files
    private val sources get() = src.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    @Test fun everySettingsFileIsWipedOrDeliberatelyKept() {
        val known = WipeList.prefs.toSet() + WipeList.keptPrefs
        val rx = Regex("\"(tm_[a-z_]+|destination_[a-z]+|camera_translate)\"")
        val missing = sources.flatMap { f -> rx.findAll(f.readText()).map { it.groupValues[1] to f.name }.toList() }
            .filter { it.first !in known && it.first !in intentExtras }
        assertTrue("settings files neither wiped nor listed as kept: $missing", missing.isEmpty())
        assertTrue(WipeList.prefs.none { it in WipeList.keptPrefs })
    }

    @Test fun everyPrivateFileOrFolderIsWipedOrDeliberatelyKept() {
        val known = WipeList.files.toSet() + WipeList.keptFiles
        val rx = Regex("File\\([^\\n]*filesDir[^\\n]*?\"([A-Za-z0-9_.\\-]+)\"")
        val found = sources.flatMap { f -> rx.findAll(f.readText()).map { it.groupValues[1] to f.name }.toList() }
        val missing = found.filter { it.first !in known }
        assertTrue("files/ entries neither wiped nor listed as kept: $missing", missing.isEmpty())
        assertTrue(found.isNotEmpty())
    }

    @Test fun personalFilesAreInTheWipeList() {
        listOf("conversations.json", "notes.json", "trip_plans.json").forEach { assertTrue(it, it in WipeList.files) }
        listOf("tm_people", "tm_place_notes", "tm_prefs", "tm_expiry").forEach { assertTrue(it, it in WipeList.prefs) }
    }
}
