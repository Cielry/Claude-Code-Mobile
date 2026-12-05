package com.lyuan.cc.data

import android.content.Context
import java.io.File

/** 工作台终端与文件提供器共用的应用主目录，类似 Termux 的 files/home。 */
object TerminalHome {

    fun dir(context: Context): File = File(context.filesDir, "home").apply { mkdirs() }

    fun path(context: Context): String = dir(context).absolutePath
}