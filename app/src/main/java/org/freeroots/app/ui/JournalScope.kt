package org.freeroots.app.ui

import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.Project
import org.freeroots.app.data.Tree
import java.time.LocalDate

internal data class JournalScope(
    val tree: Tree? = null, val area: PlantingArea? = null, val project: Project? = null, val date: LocalDate? = null
) {
    val isGlobal: Boolean get() = tree == null && area == null && project == null
}

