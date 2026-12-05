package com.lyuan.cc.ui

import com.termux.terminal.TerminalSession
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient

/**
 * 按会话保存终端。切换会话时只把 TerminalView 重新绑定到对应会话，
 * 不结束进程，因此每个会话保有独立的 PTY、进程与屏幕内容。
 */
object TerminalSessions {

    class Handle(val sessionId: String, val specKey: String) {
        @Volatile var session: TerminalSession? = null
        @Volatile var viewClient: TerminalViewClient? = null
        @Volatile var view: TerminalView? = null
        @Volatile var onTap: () -> Unit = {}
        @Volatile var onFinished: () -> Unit = {}
        @Volatile var shiftDown: () -> Boolean = { false }
        @Volatile var ctrlDown: () -> Boolean = { false }
        @Volatile var altDown: () -> Boolean = { false }
        /** 会话附带的资源清理（如 OpenAI 转换代理），必须可重复调用。 */
        @Volatile var closeAction: (() -> Unit)? = null
    }

    private val handles = LinkedHashMap<String, Handle>()

    fun specKey(target: TerminalTarget): String = SessionKeys.of(target)

    @Synchronized
    fun get(sessionId: String): Handle? = handles[sessionId]

    @Synchronized
    fun put(handle: Handle) {
        val old = handles.put(handle.sessionId, handle)
        if (old != null && old !== handle) finish(old)
    }

    @Synchronized
    fun close(sessionId: String) {
        handles.remove(sessionId)?.let(::finish)
    }

    /** TerminalView 被销毁或切换到别的会话时，解除引用，避免回调打到旧视图。 */
    @Synchronized
    fun detachView(view: TerminalView) {
        handles.values.forEach { if (it.view === view) it.view = null }
    }

    private fun finish(handle: Handle) {
        handle.view = null
        handle.session?.finishIfRunning()
        handle.session = null
        runCatching { handle.closeAction?.invoke() }
        handle.closeAction = null
    }
}