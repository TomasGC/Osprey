package app.osprey.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private val ICON_SIZE = 24.dp

// Material Symbols (Outlined, weight 400, 24 px), Apache License 2.0, https://github.com/google/material-design-icons.
// The files draw in a 960 by 960 box whose origin is at its lower left, so the group moves them down by 960.
private const val VIEWPORT = 960f

/** The icons of both apps. They take the colour of the text around them (`LocalContentColor`). */
object OspreyIcons {
    val menu = icon("Menu", "M120-240v-80h720v80H120Zm0-200v-80h720v80H120Zm0-200v-80h720v80H120Z")
    val history = icon(
        "History",
        "M480-120q-138 0-240.5-91.5T122-440h82q14 104 92.5 172T480-200q117 0 198.5-81.5" +
        "T760-480q0-117-81.5-198.5T480-760q-69 0-129 32t-101 88h110v80H120v-240h80v94" +
        "q51-64 124.5-99T480-840q75 0 140.5 28.5t114 77q48.5 48.5 77 114T840-480" +
        "q0 75-28.5 140.5t-77 114q-48.5 48.5-114 77T480-120Zm112-192L440-464v-216h80v184" +
        "l128 128-56 56Z",
    )
    val settings = icon(
        "Settings",
        "M440-120v-240h80v80h320v80H520v80h-80Zm-320-80v-80h240v80H120Zm160-160v-80H120v-80" +
        "h160v-80h80v240h-80Zm160-80v-80h400v80H440Zm160-160v-240h80v80h160v80H680v80h-80Z" +
        "m-480-80v-80h400v80H120Z",
    )
    val trash = icon(
        "Trash",
        "M280-120q-33 0-56.5-23.5T200-200v-520h-40v-80h200v-40h240v40h200v80h-40v520" +
        "q0 33-23.5 56.5T680-120H280Zm400-600H280v520h400v-520ZM360-280h80v-360h-80v360Z" +
        "m160 0h80v-360h-80v360ZM280-720v520-520Z",
    )
    val close = icon(
        "Close",
        "m256-200-56-56 224-224-224-224 56-56 224 224 224-224 56 56-224 224 224 224-56 56-224-224-224 224" +
        "Z",
    )
    val info = icon(
        "Info",
        "M440-280h80v-240h-80v240Zm40-320q17 0 28.5-11.5T520-640q0-17-11.5-28.5T480-680" +
        "q-17 0-28.5 11.5T440-640q0 17 11.5 28.5T480-600Zm0 520q-83 0-156-31.5T197-197" +
        "q-54-54-85.5-127T80-480q0-83 31.5-156T197-763q54-54 127-85.5T480-880q83 0 156 31.5" +
        "T763-763q54 54 85.5 127T880-480q0 83-31.5 156T763-197q-54 54-127 85.5T480-80Zm0-80" +
        "q134 0 227-93t93-227q0-134-93-227t-227-93q-134 0-227 93t-93 227q0 134 93 227t227 93Z" +
        "m0-320Z",
    )
    val play = icon("Play", "M320-200v-560l440 280-440 280Zm80-280Zm0 134 210-134-210-134v268Z")
    val check = icon("Check", "M382-240 154-468l57-57 171 171 367-367 57 57-424 424Z")
    val rotateLeft = icon(
        "Rotate left",
        "M440-80q-50-5-96-24.5T256-156l56-58q29 21 61.5 34t66.5 18v82Zm80 0v-82" +
        "q104-15 172-93.5T760-438q0-117-81.5-198.5T480-718h-8" +
        "l64 64-56 56-160-160 160-160 56 58-62 62h6q75 0 140.5 28.5t114 77q48.5 48.5 77 114" +
        "T840-438q0 137-91 238.5T520-80ZM198-214q-32-42-51.5-88T122-398h82q5 34 18 66.5" +
        "t34 61.5l-58 56Zm-76-264q6-51 25-98t51-86l58 56q-21 29-34 61.5T204-478h-82Z",
    )
    val rotateRight = icon(
        "Rotate right",
        "M522-80v-82q34-5 66.5-18t61.5-34l56 58q-42 32-88 51.5T522-80Zm-80 0Q304-98 213-199.5" +
        "T122-438q0-75 28.5-140.5t77-114q48.5-48.5 114-77T482-798h6" +
        "l-62-62 56-58 160 160-160 160-56-56 64-64h-8q-117 0-198.5 81.5T202-438" +
        "q0 104 68 182.5T442-162v82Zm322-134-58-56q21-29 34-61.5t18-66.5h82q-5 50-24.5 96" +
        "T764-214Zm76-264h-82q-5-34-18-66.5T706-606l58-56q32 39 51 86t25 98Z",
    )

    private fun icon(name: String, pathData: String): ImageVector =
        ImageVector.Builder(name, ICON_SIZE, ICON_SIZE, VIEWPORT, VIEWPORT).apply {
            addGroup(translationY = VIEWPORT)
            addPath(PathParser().parsePathString(pathData).toNodes(), fill = SolidColor(Color.Black))
            clearGroup()
        }.build()
}
