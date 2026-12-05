package com.lyuan.cc.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkbenchLaunchTest {

    private val paths = WorkbenchEnvPaths(
        envDir = "/data/user/0/com.lyuan.cc/files/env",
        loader = "/data/app/lib/libld_linux.so",
        libDir = "/data/user/0/com.lyuan.cc/files/rt/lib",
        native = "/data/user/0/com.lyuan.cc/files/rt/bin/claude-native",
        outputDir = "/storage/emulated/0/Android/data/com.lyuan.cc/files/ccm",
    )

    @Test
    fun prefersBundledBash() {
        assertEquals(
            "/files/env/bin/bash",
            WorkbenchLaunch.chooseShell("/files/env/bin/bash", true),
        )
        assertEquals(
            WorkbenchLaunch.SYSTEM_SH,
            WorkbenchLaunch.chooseShell("/files/env/bin/bash", false),
        )
    }

    @Test
    fun bashUsesRcFileToAvoidVersionPrompt() {
        val argv = WorkbenchLaunch.argv(
            "/files/env/bin/bash",
            usingBundledBash = true,
            bashRcPath = "/files/shell/bashrc",
        )
        assertEquals(
            listOf("/files/env/bin/bash", "--rcfile", "/files/shell/bashrc", "-i"),
            argv.toList(),
        )
    }

    @Test
    fun bashRcShowsDollarAtHomeAndPathElsewhere() {
        assertTrue(WorkbenchLaunch.BASH_RC.contains("PROMPT_COMMAND=_ccm_prompt"))
        assertTrue(WorkbenchLaunch.BASH_RC.contains("_ccm_home=\$(cd \"\$HOME\" && pwd -P)"))
        assertTrue(WorkbenchLaunch.BASH_RC.contains("\$(pwd -P)"))
        assertTrue(WorkbenchLaunch.BASH_RC.contains("PS1='$ '"))
        assertTrue(WorkbenchLaunch.BASH_RC.contains("PS1='\\w \\$ '"))
    }

    @Test
    fun systemShellUsesNoRcFile() {
        assertEquals(
            listOf(WorkbenchLaunch.SYSTEM_SH),
            WorkbenchLaunch.argv(
                WorkbenchLaunch.SYSTEM_SH,
                usingBundledBash = false,
                bashRcPath = "/files/shell/bashrc",
            ).toList(),
        )
    }

    @Test
    fun envKeepsBundledToolSupport() {
        val env = WorkbenchLaunch.envFor(
            "/data/user/0/com.lyuan.cc/files/rt/work",
            "/files/env/bin/bash",
            paths,
        ).toList()
        assertTrue(env.contains("HOME=/data/user/0/com.lyuan.cc/files/rt/work"))
        assertTrue(env.contains("PATH=/data/user/0/com.lyuan.cc/files/env/bin:/system/bin"))
        assertTrue(env.contains("CCM_ENV_DIR=/data/user/0/com.lyuan.cc/files/env"))
        assertTrue(env.contains("CCM_LD=/data/app/lib/libld_linux.so"))
        assertTrue(env.contains("PS1=$ "))
        assertFalse(env.any { it.startsWith("ANTHROPIC_") })
        assertFalse(env.any { it.contains("token", ignoreCase = true) })
    }

    @Test
    fun claudeKeyMatchesLegacyFormat() {
        val spec = SessionSpec(
            conversationId = "c1",
            workspace = "/w",
            baseUrl = "https://api",
            token = "secret",
            modelId = "m1",
            smallModelId = "s1",
            effort = "low",
            protocol = "anthropic",
            providerModels = listOf("m1"),
        )
        val expected = buildString {
            append("/w").append('\u0000')
            append("anthropic").append('\u0000')
            append("https://api").append('\u0000')
            append("m1").append('\u0000')
            append("s1").append('\u0000')
            append("low").append('\u0000')
            append("secret".hashCode())
        }
        assertEquals(expected, SessionKeys.claude(spec))
        assertEquals(expected, SessionKeys.of(TerminalTarget.Agent(spec)))
    }
}