package com.lyuan.cc.archive

import org.json.JSONArray
import org.json.JSONObject

/**
 * 把旧版依赖 Node.js 的 Stop 归档 hook 迁移成「写标记文件」。
 *
 * 旧命令是 `node "$HOME/.claude/hooks/archive-conversation.js"`，而 Node.js 只是
 * 环境页的下载包；重装应用后会丢失，归档随之静默失效。新命令只使用系统 shell：
 * 把 hook 事件写到 App 监控的目录，由应用自己渲染存档。
 */
object StopHookMigrator {

    /** Stop hook 命令；必须与 `assets/claude/settings.json` 中的命令完全一致。 */
    const val STOP_HOOK_COMMAND =
        "mkdir -p \"\$HOME/.claude/stop-markers\" && " +
            "cat > \"\$HOME/.claude/stop-markers/\$\$.tmp\" && " +
            "mv \"\$HOME/.claude/stop-markers/\$\$.tmp\" " +
            "\"\$HOME/.claude/stop-markers/\$\$.json\""

    /**
     * 返回迁移后的 `settings.json` 文本；配置里已经是新命令时返回 null。
     * 不修改 `CLAUDE_CONFIG_VERSION`，因此不会触发 CLAUDE.md 重置。
     */
    fun migrate(settingsJson: String): String? {
        val json = runCatching { JSONObject(settingsJson) }.getOrNull() ?: return null
        val hooks = json.optJSONObject("hooks")
            ?: JSONObject().also { json.put("hooks", it) }
        val current = hooks.optJSONArray("Stop")
            ?.optJSONObject(0)
            ?.optJSONArray("hooks")
            ?.optJSONObject(0)
            ?.optString("command")
        if (current == STOP_HOOK_COMMAND) return null

        hooks.put(
            "Stop",
            JSONArray().put(
                JSONObject().put(
                    "hooks",
                    JSONArray().put(
                        JSONObject()
                            .put("type", "command")
                            .put("command", STOP_HOOK_COMMAND)
                            .put("timeout", 10),
                    ),
                ),
            ),
        )
        return json.toString(2)
    }
}