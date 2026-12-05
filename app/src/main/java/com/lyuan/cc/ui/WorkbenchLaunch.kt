package com.lyuan.cc.ui

import java.io.File

/** 工作台启动所需的应用内路径。 */
data class WorkbenchEnvPaths(
    val envDir: String,
    val loader: String,
    val libDir: String,
    val native: String,
    val outputDir: String,
)

/** 工作台终端的命令与环境构建，保持纯 Kotlin 便于单元测试。 */
object WorkbenchLaunch {

    const val SYSTEM_SH = "/system/bin/sh"

    /**
     * 替代 bash 默认的 `bash-5.3$`：在 HOME 只显示 `$`，
     * 进入其他目录后才显示当前路径。
     */
    val BASH_RC: String = """
        _ccm_home=${'$'}(cd "${'$'}HOME" && pwd -P)
        _ccm_prompt() {
          if [ "${'$'}(pwd -P)" = "${'$'}_ccm_home" ]; then
            PS1='${'$'} '
          else
            PS1='\w \${'$'} '
          fi
        }
        PROMPT_COMMAND=_ccm_prompt
        _ccm_prompt
    """.trimIndent() + "\n"

    const val SHELL_PS1 = "$ "

    fun chooseShell(
        bundledBashPath: String,
        bundledBashExists: Boolean,
    ): String = if (bundledBashExists) bundledBashPath else SYSTEM_SH

    fun argv(
        shellPath: String,
        usingBundledBash: Boolean,
        bashRcPath: String? = null,
    ): Array<String> = when {
        usingBundledBash && bashRcPath != null ->
            arrayOf(shellPath, "--rcfile", bashRcPath, "-i")
        usingBundledBash -> arrayOf(shellPath, "-i")
        else -> arrayOf(shellPath)
    }

    /** 写入应用私有的 bashrc；内容不变时不重复写。 */
    fun writeBashRc(file: File) {
        if (file.isFile && file.readText() == BASH_RC) return
        file.parentFile?.mkdirs()
        file.writeText(BASH_RC)
    }

    fun envFor(
        workspace: String,
        shellPath: String,
        paths: WorkbenchEnvPaths,
    ): Array<String> {
        val values = linkedMapOf(
            "HOME" to workspace,
            "TMPDIR" to workspace,
            "SHELL" to shellPath,
            "PS1" to SHELL_PS1,
            "TERM" to "xterm-256color",
            "LANG" to "C.UTF-8",
            "TZ" to "Asia/Shanghai",
            // 应用身份可以访问私有目录，保留环境页工具与内置 bash 的启动变量。
            "PATH" to "${paths.envDir}/bin:/system/bin",
            "CCM_ENV_DIR" to paths.envDir,
            "CCM_LD" to paths.loader,
            "CCM_LIBDIR" to paths.libDir,
            "CCM_NATIVE" to paths.native,
            "CCM_OUTPUT_DIR" to paths.outputDir,
        )
        return values.map { (key, value) -> "$key=$value" }.toTypedArray()
    }
}