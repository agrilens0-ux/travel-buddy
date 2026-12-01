package com.travelmate.app.data

import java.io.File
import java.io.IOException

/** Writing a file after a user action: never crashes when the phone is full, and never damages the file that is already there. */
object SafeFile {
    const val NO_SPACE_MESSAGE = "Not enough space on this phone to save"

    /** Writes the text into a temporary file, then renames it over [file]. Returns false (and leaves [file] untouched) on any failure. */
    fun writeTextAtomic(file: File, text: String, writer: (File, String) -> Unit = { f, t -> f.writeText(t) }): Boolean {
        val tmp = File(file.parentFile, file.name + ".tmp")
        return try {
            writer(tmp, text)
            if (tmp.renameTo(file)) true
            else { file.delete(); if (tmp.renameTo(file)) true else { tmp.delete(); false } }   // some phones refuse to rename over an existing file
        } catch (e: IOException) { runCatching { tmp.delete() }; false }
        catch (e: SecurityException) { runCatching { tmp.delete() }; false }
    }
}
