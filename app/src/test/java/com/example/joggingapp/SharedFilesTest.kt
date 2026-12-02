package com.example.joggingapp

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SharedFilesTest {
    @get:Rule val dir = TemporaryFolder()

    @Test
    fun onlySharedCopiesOlderThanAnHourAreDeleted() {
        val hour = 60 * 60 * 1000L
        val written = 1_700_000_000_000L
        val backup = dir.newFile("joggin_backup.json").apply { setLastModified(written) }
        val log = dir.newFile("joggin_log.txt").apply { setLastModified(written + hour / 2) }
        val other = dir.newFile("share_route.png").apply { setLastModified(written) }

        deleteOldSharedFiles(dir.root, written + hour - 1000)
        assertEquals(true, backup.exists())

        deleteOldSharedFiles(dir.root, written + hour)
        assertEquals(listOf(false, true, true), listOf(backup, log, other).map { it.exists() })
    }
}
