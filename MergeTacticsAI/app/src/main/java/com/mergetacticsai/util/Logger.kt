package com.mergetacticsai.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object Logger {
    private val _lines = MutableStateFlow<List<String>>(emptyList())
    val lines: StateFlow<List<String>> = _lines
    /** Дублирует каждую строку в запись катки. */
    @Volatile var sink: ((String) -> Unit)? = null
    fun log(msg: String) { sink?.invoke(msg); _lines.value = (listOf(msg) + _lines.value).take(200) }
    fun clear() { _lines.value = emptyList() }
    /** Весь лог одним текстом (старые строки первыми) — для копирования. */
    fun text(): String = _lines.value.asReversed().joinToString("\n")
}
