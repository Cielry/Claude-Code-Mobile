package com.lyuan.cc.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class HomeMigrationTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun movesLegacyContentIntoEmptyHome() {
        val legacy = tmp.newFolder("legacy")
        val target = tmp.newFolder("home")
        File(legacy, ".claude").mkdirs()
        File(legacy, ".claude/CLAUDE.md").writeText("hello")
        File(legacy, ".claude.json").writeText("{}")

        HomeMigration.merge(legacy, target)

        assertEquals("hello", File(target, ".claude/CLAUDE.md").readText())
        assertEquals("{}", File(target, ".claude.json").readText())
    }

    @Test
    fun mergesWithoutOverwritingNewerFiles() {
        val legacy = tmp.newFolder("legacy")
        val target = tmp.newFolder("home")
        File(legacy, ".claude").mkdirs()
        File(target, ".claude").mkdirs()
        File(legacy, ".claude/settings.json").writeText("old")
        File(target, ".claude/settings.json").writeText("new")
        File(legacy, ".claude/statusline.sh").writeText("script")

        HomeMigration.merge(legacy, target)

        assertEquals("new", File(target, ".claude/settings.json").readText())
        assertEquals("script", File(target, ".claude/statusline.sh").readText())
        assertTrue(File(target, ".claude").isDirectory)
        assertFalse(File(target, "missing").exists())
    }
}