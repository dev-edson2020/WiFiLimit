package br.com.edson.wifilimit.domain

enum class ParentTab { HOME, LIMITS, NETWORK, SETTINGS }
enum class EntrySurface { DASHBOARD, PARENT_ACCESS, SUPERVISED }
enum class ParentBack { HOME, LOCK, EXIT }

/** The protected child presentation is a user-selected mode, not a synonym for locked PIN. */
object ParentNavigation {
    fun surface(hasPin: Boolean, authorized: Boolean, supervised: Boolean): EntrySurface =
        if (!hasPin || authorized) EntrySurface.DASHBOARD
        else if (supervised) EntrySurface.SUPERVISED
        else EntrySurface.PARENT_ACCESS

    /** A new foreground entry starts at Home; an in-place recreation preserves navigation. */
    fun onEntry(current: ParentTab, newEntry: Boolean): ParentTab =
        if (newEntry) ParentTab.HOME else current

    fun back(current: ParentTab, hasPin: Boolean): ParentBack = when {
        current != ParentTab.HOME -> ParentBack.HOME
        hasPin -> ParentBack.LOCK
        else -> ParentBack.EXIT
    }

    fun select(current: ParentTab, requested: ParentTab, surface: EntrySurface): ParentTab =
        if (surface == EntrySurface.DASHBOARD) requested else current
}
