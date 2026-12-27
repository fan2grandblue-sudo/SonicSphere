package com.sonicsphere.core.navigation

/**
 * Pure navigation history shared by the HTML host and the legacy Compose tools (v0.7.2).
 *
 * Rules:
 *  - one entry per screen: navigating to a screen already in the stack returns to that entry
 *    and drops the entries above it (no duplicate screens, lower entries are kept);
 *  - navigating to the current screen is a no-op;
 *  - [back] pops one entry and returns the new current screen, or null at the root.
 */
class NavigationHistory private constructor(initial: List<String>) {

    private val stack: ArrayList<String> = ArrayList(initial)

    val current: String get() = stack.last()
    val size: Int get() = stack.size
    val canGoBack: Boolean get() = stack.size > 1

    /** Immutable view from root to current, for state restoration and tests. */
    fun snapshot(): List<String> = stack.toList()

    /** Navigates to [page]. Returns true when the current screen actually changed. */
    fun push(page: String): Boolean {
        val target = page.trim()
        if (target.isEmpty() || target == current) return false
        val existing = stack.indexOf(target)
        if (existing >= 0) {
            while (stack.size > existing + 1) stack.removeAt(stack.size - 1)
        } else {
            if (stack.size >= MAX_DEPTH) stack.removeAt(0)
            stack.add(target)
        }
        return true
    }

    /** Goes back one screen. Returns the new current screen, or null when already at the root. */
    fun back(): String? {
        if (!canGoBack) return null
        stack.removeAt(stack.size - 1)
        return current
    }

    /** Replaces the whole stack with a single root entry. */
    fun reset(root: String) {
        val r = root.trim().ifEmpty { "home" }
        stack.clear()
        stack.add(r)
    }

    companion object {
        const val MAX_DEPTH = 16

        fun of(root: String = "home"): NavigationHistory =
            NavigationHistory(listOf(root.trim().ifEmpty { "home" }))

        /** Restores a saved snapshot; empty input falls back to [root]. */
        fun restore(saved: List<String>?, root: String = "home"): NavigationHistory {
            val clean = ArrayList<String>()
            for (p in saved.orEmpty()) {
                val t = p.trim()
                if (t.isNotEmpty() && clean.lastOrNull() != t) clean += t
            }
            return if (clean.isEmpty()) of(root) else NavigationHistory(clean.takeLast(MAX_DEPTH))
        }
    }
}
