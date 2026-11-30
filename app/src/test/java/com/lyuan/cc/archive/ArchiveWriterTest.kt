package com.lyuan.cc.archive

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveWriterTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun sanitizeSessionIdKeepsSafeChars() {
        assertEquals("abc-123_x", ArchiveWriter.sanitizeSessionId("abc-123_x"))
        assertEquals("a_b_c", ArchiveWriter.sanitizeSessionId("a b/c"))
        assertTrue(ArchiveWriter.sanitizeSessionId("").isNotEmpty())
    }

    @Test
    fun extractRendersTextAndToolBlocks() {
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", "你好"))
            .put(
                JSONObject()
                    .put("type", "tool_use")
                    .put("name", "Bash")
                    .put("input", JSONObject().put("command", "ls")),
            )
            .put(
                JSONObject()
                    .put("type", "tool_result")
                    .put("content", "输出"),
            )
            .put(JSONObject().put("type", "image"))
            .put(JSONObject().put("type", "thinking").put("thinking", "内部推理"))

        val text = ArchiveWriter.extract(content)
        assertTrue(text.contains("你好"))
        assertTrue(text.contains("[工具调用：Bash]"))
        assertTrue(text.contains("\"command\": \"ls\""))
        assertTrue(text.contains("[工具结果]\n输出"))
        assertTrue(text.contains("[包含图片内容]"))
        assertFalse(text.contains("内部推理"))
    }

    @Test
    fun entriesFromKeepsUserAndAssistantOnly() {
        val lines = sequenceOf(
            """{"type":"user","message":{"role":"user","content":"问题"},"timestamp":"t1"}""",
            """{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"回答"}]},"timestamp":"t2"}""",
            """{"type":"system","subtype":"turn_duration"}""",
            """{"type":"assistant","message":{"role":"assistant","content":[{"type":"thinking","thinking":"x"}]}}""",
        )
        val entries = ArchiveWriter.entriesFrom(lines)
        assertEquals(2, entries.size)
        assertEquals("user", entries[0].role)
        assertEquals("问题", entries[0].content)
        assertEquals("t1", entries[0].timestamp)
        assertEquals("回答", entries[1].content)
    }

    @Test
    fun renderMatchesOldArchiveHeaderAndAppendsLastReply() {
        val entries = listOf(
            ArchiveWriter.Entry("user", "问题", "2026-11-30T12:00:00.000Z"),
        )
        val text = ArchiveWriter.render(
            cwd = "/storage/emulated/0/测试",
            sessionId = "sid-1",
            entries = entries,
            lastReply = "最后回复",
            now = 1_800_000_000_000L,
        )
        assertTrue(text.startsWith("Claude Code 会话存档\n项目目录：/storage/emulated/0/测试\n"))
        assertTrue(text.contains("会话 ID：sid-1"))
        assertTrue(text.contains("========== 用户 =========="))
        assertTrue(text.contains("时间：2026-11-30T12:00:00.000Z"))
        assertTrue(text.contains("========== Claude =========="))
        assertTrue(text.contains("最后回复"))
    }

    @Test
    fun renderDoesNotDuplicateLastReply() {
        val entries = listOf(ArchiveWriter.Entry("assistant", "已有回复", ""))
        val text = ArchiveWriter.render("", "sid", entries, "已有回复", 0L)
        assertEquals(1, Regex("已有回复").findAll(text).count())
    }

    @Test
    fun writeCreatesTxtAndJsonlInWorkspace() {
        val workspace = temp.newFolder("workspace")
        val transcript = temp.newFile("session.jsonl")
        transcript.writeText(
            listOf(
                """{"type":"user","message":{"role":"user","content":"问"},"timestamp":"t1"}""",
                """{"type":"assistant","message":{"role":"assistant","content":[{"type":"text","text":"答"}]},"timestamp":"t2"}""",
            ).joinToString("\n") + "\n",
            Charsets.UTF_8,
        )
        val event = JSONObject()
            .put("cwd", workspace.absolutePath)
            .put("session_id", "abc-123")
            .put("transcript_path", transcript.absolutePath)
            .put("last_assistant_message", "答")

        ArchiveWriter.write(event.toString(), now = 1_800_000_000_000L)

        val dir = File(workspace, "conversation-archives")
        val txt = File(dir, "session_abc-123.txt")
        val jsonl = File(dir, "session_abc-123.jsonl")
        assertTrue(txt.isFile)
        assertTrue(jsonl.isFile)
        assertEquals(transcript.readText(), jsonl.readText())
        assertTrue(txt.readText().contains("答"))
    }

    @Test
    fun processorConsumesMarkerFile() {
        val home = temp.newFolder("home")
        val workspace = temp.newFolder("work")
        val transcript = temp.newFile("t.jsonl").apply {
            writeText("""{"type":"user","message":{"role":"user","content":"hi"}}""" + "\n")
        }
        val markers = StopArchiveProcessor.markersDir(home).apply { mkdirs() }
        val event = JSONObject()
            .put("cwd", workspace.absolutePath)
            .put("session_id", "s1")
            .put("transcript_path", transcript.absolutePath)
            .put("last_assistant_message", "ok")
        File(markers, "1.json").writeText(event.toString())

        StopArchiveProcessor.process(markers)

        assertFalse(File(markers, "1.json").exists())
        assertTrue(File(workspace, "conversation-archives/session_s1.txt").isFile)
    }
}