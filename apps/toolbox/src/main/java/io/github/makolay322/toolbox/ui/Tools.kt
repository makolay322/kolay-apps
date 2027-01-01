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
    const val PHOTOS = "photos"
    const val YOUTUBE = "youtube"

    val all: List<Tool> = listOf(
        Tool(UPDATER, R.string.tool_updater_title, R.string.tool_updater_sub, KolayIcons.Download),
        Tool(PHOTOS, R.string.photos, R.string.photo_folder, KolayIcons.Gallery),
        Tool(YOUTUBE, R.string.youtube, R.string.youtube_privacy, KolayIcons.Link),
    )
}
