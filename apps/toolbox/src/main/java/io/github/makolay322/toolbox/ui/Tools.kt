package io.github.makolay322.toolbox.ui

import io.github.makolay322.core.ui.icons.KolayIconSpec
import io.github.makolay322.core.ui.icons.KolayIcons
import io.github.makolay322.toolbox.R

/** One entry of the home list. Add a new tool here and handle its id in [ToolboxApp]. */
data class Tool(
    val id: String,
    val titleRes: Int,
    val subtitleRes: Int,
    val icon: KolayIconSpec,
)

object Tools {
    const val UPDATER = "updater"

    val all: List<Tool> = listOf(
        Tool(UPDATER, R.string.tool_updater_title, R.string.tool_updater_sub, KolayIcons.Download),
    )
}
