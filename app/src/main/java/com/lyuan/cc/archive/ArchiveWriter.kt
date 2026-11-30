package com.lyuan.cc.archive

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 把 Claude Code 的会话转录渲染成工作区里的 `conversation-archives/`。
 *
 * 以前由随包 Stop hook 里的 Node.js 脚本完成；Node.js 不是内置包，重装应用后
 * 归档会静默失效。现在 Stop hook 只把事件写到 App 监控的标记目录，渲染在这里完成。
 * 输出格式与旧脚本保持一致。
 */
object ArchiveWriter {

    data class Entry(val role: String, val content: String, val timestamp: String)

    /** 与旧脚本一致：非 `[A-Za-z0-9_-]` 的字符替换为 `_`。 */
    fun sanitizeSessionId(raw: String): String {
        val source = raw.ifBlank { System.currentTimeMillis().toString() }
        return source.replace(Regex("[^A-Za-z0-9_-]"), "_")
    }

    /** 把 content（字符串或内容块数组）转成可读文本。 */
    fun extract(value: Any?): String {
        if (value is String) return value
        if (value !is JSONArray) return ""
        val parts = ArrayList<String>()
        for (index in 0 until value.length()) {
            val block = value.optJSONObject(index) ?: continue
            val text = when (block.optString("type")) {
                "text" -> block.optString("text")
                "tool_use" -> {
                    val name = block.optString("name").ifBlank { "未知工具" }
                    val input = when (val raw = block.opt("input")) {
                        is JSONObject -> raw.toString(2)
                        is JSONArray -> raw.toString(2)
                        null, JSONObject.NULL -> "{}"
                        else -> raw.toString()
                    }
                    "[工具调用：$name]\n$input"
                }
                "tool_result" -> "[工具结果]\n" + extract(block.opt("content"))
                "image" -> "[包含图片内容]"
                // thinking / redacted_thinking 不写入存档。
                else -> ""
            }
            if (text.isNotEmpty()) parts.add(text)
        }
        return parts.joinToString("\n\n")
    }

    /** 从转录行中提取用户/助手消息，与旧脚本的筛选规则一致。 */
    fun entriesFrom(lines: Sequence<String>): List<Entry> {
        val entries = ArrayList<Entry>()
        for (line in lines) {
            if (line.isBlank()) continue
            val row = runCatching { JSONObject(line) }.getOrNull() ?: continue
            val message = row.optJSONObject("message")
            val role = message?.optString("role")?.takeIf { it.isNotBlank() }
                ?: row.optString("type")
            if (role != "user" && role != "assistant") continue
            val content = extract(message?.opt("content") ?: row.opt("content"))
            if (content.isEmpty()) continue
            entries.add(Entry(role, content, row.optString("timestamp")))
        }
        return entries
    }

    fun entriesFromTranscript(file: File): List<Entry> =
        file.bufferedReader(Charsets.UTF_8).useLines { entriesFrom(it) }

    /** 生成存档 TXT；格式与旧 Stop hook 完全相同。 */
    fun render(
        cwd: String,
        sessionId: String,
        entries: List<Entry>,
        lastReply: String?,
        now: Long,
    ): String {
        val all = entries.toMutableList()
        if (!lastReply.isNullOrBlank() &&
            all.none { it.role == "assistant" && it.content == lastReply }
        ) {
            all.add(Entry("assistant", lastReply, isoTime(now)))
        }

        val lines = mutableListOf(
            "Claude Code 会话存档",
            "项目目录：$cwd",
            "会话 ID：$sessionId",
            "最近更新：${formatTime(now)}",
            "",
            "说明：此 TXT 根据当前可读取的会话记录生成。",
            "部分非文本内容、隐藏推理或未写入记录的内容不会出现在 TXT 中。",
            "",
        )
        for (entry in all) {
            lines.add("========== ${if (entry.role == "user") "用户" else "Claude"} ==========")
            if (entry.timestamp.isNotEmpty()) lines.add("时间：${entry.timestamp}")
            lines.add("")
            lines.add(entry.content)
            lines.add("")
        }
        return lines.joinToString("\n")
    }

    /**
     * 读取 Stop hook 事件 JSON，写出 `<cwd>/conversation-archives/session_<id>.txt`
     * 和同名 `.jsonl`。失败时抛异常，由调用方决定是否忽略。
     */
    fun write(eventJson: String, now: Long = System.currentTimeMillis()) {
        val event = JSONObject(eventJson)
        val cwd = event.optString("cwd").trim()
        if (cwd.isEmpty()) return
        val sessionId = sanitizeSessionId(event.optString("session_id"))
        val transcript = event.optString("transcript_path")
            .takeIf { it.isNotBlank() }?.let(::File)
        val entries = transcript?.takeIf { it.isFile }?.let(::entriesFromTranscript)
            ?: emptyList()
        val lastReply = event.optString("last_assistant_message").ifBlank { null }

        val archiveDir = File(cwd, "conversation-archives").apply { mkdirs() }
        File(archiveDir, "session_$sessionId.txt").writeText(
            render(cwd, sessionId, entries, lastReply, now),
            Charsets.UTF_8,
        )
        if (transcript != null && transcript.isFile) {
            transcript.copyTo(File(archiveDir, "session_$sessionId.jsonl"), overwrite = true)
        }
    }

    /** `Asia/Shanghai` 24 小时制，与旧脚本一致。 */
    fun formatTime(time: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        format.timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        return format.format(Date(time))
    }

    private fun isoTime(time: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(time))
    }
}