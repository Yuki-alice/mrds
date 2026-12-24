package com.app.mrds.core

import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey

/** Minimal semantics-tree queries for ImageComposeScene tests without compose.uiTest. */
internal object SemanticsQuery {
    private fun <T> SemanticsConfiguration.value(key: SemanticsPropertyKey<T>): T? =
        if (key in this) this[key] else null

    private fun descendants(node: SemanticsNode): List<SemanticsNode> =
        listOf(node) + node.children.flatMap(::descendants)

    fun findByDesc(root: SemanticsNode, desc: String): SemanticsNode? =
        descendants(root).firstOrNull { node ->
            node.config.value(SemanticsProperties.ContentDescription)?.any { it == desc } == true
        }

    fun findByText(root: SemanticsNode, text: String): SemanticsNode? =
        descendants(root).firstOrNull { node ->
            node.config.value(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    fun click(node: SemanticsNode): Boolean {
        var current: SemanticsNode? = node
        while (current != null) {
            val fn = current.config.value(SemanticsActions.OnClick)?.action
            if (fn != null) return fn.invoke()
            current = current.parent
        }
        return false
    }

    fun texts(root: SemanticsNode): List<String> =
        descendants(root).flatMap { node ->
            node.config.value(SemanticsProperties.Text)?.map { it.text }.orEmpty()
        }
}
