package com.lyuan.cc.archive

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopHookMigratorTest {

    private val oldSettings = """
        {
          "hooks": {
            "Stop": [
              {
                "hooks": [
                  {
                    "type": "command",
                    "command": "node \"${'$'}HOME/.claude/hooks/archive-conversation.js\"",
                    "timeout": 10
                  }
                ]
              }
            ]
          },
          "statusLine": {
            "type": "command",
            "command": "~/.claude/statusline.sh",
            "padding": 1
          },
          "theme": "dark"
        }
    """.trimIndent()

    @Test
    fun migratesOldNodeHookAndKeepsOtherSettings() {
        val migrated = StopHookMigrator.migrate(oldSettings)
        assertNotNull(migrated)
        val json = JSONObject(migrated!!)
        val command = json.getJSONObject("hooks")
            .getJSONArray("Stop")
            .getJSONObject(0)
            .getJSONArray("hooks")
            .getJSONObject(0)
            .getString("command")
        assertEquals(StopHookMigrator.STOP_HOOK_COMMAND, command)
        assertTrue(command.contains("stop-markers"))
        assertTrue(!command.contains("node"))
        assertEquals("dark", json.getString("theme"))
        assertEquals(
            "~/.claude/statusline.sh",
            json.getJSONObject("statusLine").getString("command"),
        )
    }

    @Test
    fun alreadyMigratedReturnsNull() {
        val settings = """
            {
              "hooks": {
                "Stop": [
                  { "hooks": [ { "type": "command", "command": ${JSONObject.quote(StopHookMigrator.STOP_HOOK_COMMAND)} } ] }
                ]
              }
            }
        """.trimIndent()
        assertNull(StopHookMigrator.migrate(settings))
    }

    @Test
    fun addsHooksWhenMissing() {
        val migrated = StopHookMigrator.migrate("""{"theme":"light"}""")
        assertNotNull(migrated)
        val json = JSONObject(migrated!!)
        assertEquals("light", json.getString("theme"))
        assertEquals(
            StopHookMigrator.STOP_HOOK_COMMAND,
            json.getJSONObject("hooks").getJSONArray("Stop").getJSONObject(0)
                .getJSONArray("hooks").getJSONObject(0).getString("command"),
        )
    }

    @Test
    fun invalidJsonReturnsNull() {
        assertNull(StopHookMigrator.migrate("not json"))
    }
}