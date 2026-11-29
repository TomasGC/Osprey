package app.osprey.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.material3.DrawerState
import androidx.compose.runtime.Composable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Added only while the menu is open: the last handler added wins, so it comes before the screen's own. */
@Composable
fun CloseDrawerOnBack(drawerState: DrawerState, scope: CoroutineScope) {
    if (drawerState.isOpen) {
        BackHandler { scope.launch { drawerState.close() } }
    }
}
