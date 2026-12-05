package com.lyuan.cc.data

import android.content.Context
import java.io.File

/**
 * beta-2 的工作台主目录是 files/home，而 Claude 的配置仍在 files/rt/home。
 * beta-3 起两者统一为 files/home；这里把旧配置合并过来。
 */
object HomeMigration {

    fun migrate(context: Context) {
        val legacy = File(context.filesDir, "rt/home")
        if (!legacy.exists()) return
        // 已经处理过的旧目录不再重复合并，避免把用户后来删除的文件补回来。
        if (File(legacy, ".ccm-home-migrated").exists()) return
        val target = TerminalHome.dir(context)
        merge(legacy, target)
        val retired = File(legacy.parentFile, "home.migrated")
        if (!legacy.renameTo(retired)) {
            runCatching { File(legacy, ".ccm-home-migrated").createNewFile() }
        }
    }

    internal fun merge(from: File, to: File) {
        if (!from.isDirectory) return
        to.mkdirs()
        from.listFiles()?.forEach { child ->
            val target = File(to, child.name)
            if (!target.exists()) {
                if (!child.renameTo(target)) {
                    runCatching { child.copyRecursively(target, overwrite = false) }
                }
            } else if (child.isDirectory && target.isDirectory) {
                merge(child, target)
            }
        }
    }
}