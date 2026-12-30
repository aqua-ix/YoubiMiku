package companion.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.navigation.compose.*

private val immediate = setOf("picker", displayPage, timerPage, "expanded")

@Composable
fun rememberAndroidPages(): PageStack {
    val controller = rememberNavController()
    val entry by controller.currentBackStackEntryAsState()
    val current = entry?.destination?.route ?: "home"
    return PageStack(current, { route ->
        controller.navigate(route) { launchSingleTop = true }
    }, {
        if (controller.previousBackStackEntry != null) controller.popBackStack()
    }) { content ->
        val latest by rememberUpdatedState(content)
        NavHost(controller, startDestination = "home") {
            for (route in pages) {
                composable(route, enterTransition = {
                    val from = initialState.destination.route
                    when {
                        route in immediate || from in immediate -> EnterTransition.None
                        route == "history" || from == "history" -> fadeIn(tween(220))
                        else -> null
                    }
                }, exitTransition = {
                    val to = targetState.destination.route
                    when {
                        route in immediate || to in immediate -> ExitTransition.None
                        route == "history" || to == "history" -> fadeOut(tween(180))
                        else -> null
                    }
                }) { latest(route) }
            }
        }
    }
}
