package com.lyuan.cc.archive

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

/**
 * 轮询 Stop hook 写下的标记文件，由 App 生成工作区里的会话存档。
 *
 * Stop hook 只执行 `cat > 标记文件`（不依赖 node / jq / python），
 * 因此即使重装应用、环境页一个包都没装，归档也能工作。
 */
object StopArchiveProcessor {

    private const val POLL_MS = 1000L
    private const val STALE_TMP_MS = 60_000L

    fun markersDir(homeDir: File): File = File(File(homeDir, ".claude"), "stop-markers")

    /** 在应用级作用域里常驻轮询；应用启动时调用一次即可。 */
    fun start(scope: CoroutineScope, homeDir: File) {
        val dir = markersDir(homeDir)
        scope.launch(Dispatchers.IO) {
            while (isActive) {
                runCatching { process(dir) }
                delay(POLL_MS)
            }
        }
    }

    /** 处理目录里所有已完成的标记文件；每个事件只处理一次。 */
    fun process(dir: File) {
        val files = dir.listFiles() ?: return

        files.asSequence()
            .filter { it.isFile && it.name.endsWith(".json") }
            .sortedBy { it.lastModified() }
            .forEach { file ->
                // 标记是累积式存档的一次触发；即便某次写失败，下一轮事件也会包含
                // 之前的完整转录，所以这里不重试已消费的标记。
                runCatching { ArchiveWriter.write(file.readText(Charsets.UTF_8)) }
                file.delete()
            }

        val cutoff = System.currentTimeMillis() - STALE_TMP_MS
        files.asSequence()
            .filter { it.isFile && it.name.endsWith(".tmp") && it.lastModified() < cutoff }
            .forEach { it.delete() }
    }
}