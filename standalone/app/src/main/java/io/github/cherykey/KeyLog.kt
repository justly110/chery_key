package io.github.cherykey

import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import java.util.concurrent.CopyOnWriteArrayList

/** 进程内共享连接日志，首页与独立日志页共用同一份数据。 */
object KeyLog {
    private const val MAX_LINES = 500
    private val lines = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun append(message: String) {
        synchronized(this) {
            lines.addLast("${timeFormat.format(Date())} $message")
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        notifyChanged()
    }

    fun clear() {
        synchronized(this) {
            lines.clear()
        }
        notifyChanged()
    }

    fun snapshot(): List<String> = synchronized(this) { lines.toList() }

    fun count(): Int = synchronized(this) { lines.size }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    private fun notifyChanged() {
        listeners.forEach { it() }
    }
}
