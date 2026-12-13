import androidx.compose.ui.window.application
import app.osprey.desktop.OspreyConfig
import app.osprey.desktop.desktopAppState
import app.osprey.desktop.ui.OspreyWindow

private fun parseLibraryArg(args: Array<String>): String? {
    val index = args.indexOf("--library")
    return if (index >= 0 && index + 1 < args.size) args[index + 1] else null
}

fun main(args: Array<String>) {
    // Built and started here, outside composition: `start()` reads Compose state, and a read made while composing
    // subscribes the composing scope to it, so a later write would recompose `application` itself.
    val state = desktopAppState().also {
        OspreyConfig.resolveLibraryPath(parseLibraryArg(args))
        it.start()
    }
    application { OspreyWindow(state) }
}
