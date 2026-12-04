package com.example.joggingapp

import java.io.File

private const val KEEP_SHARED_FILE_MS = 60L * 60L * 1000L

/**
 * Removes the copies made for sharing a backup (it holds the live recovery key) or the log.
 * They are kept for an hour because the app they were shared to may still be reading them.
 */
fun deleteOldSharedFiles(cacheDir: File, nowMs: Long = System.currentTimeMillis()) {
    for (name in listOf("joggin_backup.json", "joggin_log.txt")) {
        val file = File(cacheDir, name)
        // A missing file has the time 0. One from the future (clock moved back) goes too.
        if (file.exists() && nowMs - file.lastModified() !in 0 until KEEP_SHARED_FILE_MS) file.delete()
    }
}
