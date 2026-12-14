package com.app.mrds.core.ui.component

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "${kb.toInt().coerceAtLeast(1)} KB"
    val mb = kb / 1024.0
    if (mb < 1024) {
        val tenths = ((mb * 10.0).toInt()) / 10.0
        return "$tenths MB"
    }
    val gb = mb / 1024.0
    val hundredths = ((gb * 100.0).toInt()) / 100.0
    return "$hundredths GB"
}
