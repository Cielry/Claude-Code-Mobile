package com.lyuan.cc.ui

/** 主终端区域当前显示的会话：Claude 对话或普通工作台终端。 */
sealed interface TerminalTarget {
    val sessionId: String
    val workspace: String

    data class Agent(val spec: SessionSpec) : TerminalTarget {
        override val sessionId: String get() = spec.conversationId
        override val workspace: String get() = spec.workspace
    }

    data class Workbench(
        val id: String,
        val title: String,
        override val workspace: String,
    ) : TerminalTarget {
        override val sessionId: String get() = id
    }
}

object SessionKeys {

    fun of(target: TerminalTarget): String = when (target) {
        is TerminalTarget.Agent -> claude(target.spec)
        is TerminalTarget.Workbench -> workbench(target.workspace)
    }

    /** 必须与旧版 TerminalSessions.specKey 完全一致，避免升级后会话被误重建。 */
    fun claude(spec: SessionSpec): String = buildString {
        append(spec.workspace).append('\u0000')
        append(spec.protocol).append('\u0000')
        append(spec.baseUrl).append('\u0000')
        append(spec.modelId).append('\u0000')
        append(spec.smallModelId).append('\u0000')
        append(spec.effort.orEmpty()).append('\u0000')
        append(spec.token.hashCode())
    }

    fun workbench(workspace: String): String =
        "workbench\u0000$workspace"
}