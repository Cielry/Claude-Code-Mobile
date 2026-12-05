package com.lyuan.cc.ui

/** 工作台终端默认标题：终端 1、终端 2……取现有最大编号加一。 */
object WorkbenchNaming {

    private val pattern = Regex("""^终端\s+(\d+)$""")

    fun nextTitle(existingTitles: Collection<String>): String {
        val max = existingTitles.mapNotNull { title ->
            pattern.find(title.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
        }.maxOrNull() ?: 0
        return "终端 ${max + 1}"
    }
}