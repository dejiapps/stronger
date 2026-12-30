package app.stronger.ui

import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.State
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.launch
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.stronger.ui.components.FloatingNavBar
import app.stronger.ui.components.LocalBottomBarInset
import app.stronger.ui.components.LocalNavBarFabs
import app.stronger.ui.components.NavBarFabs
import app.stronger.ui.components.NavBarItem
import app.stronger.ui.components.bottomBlur
import app.stronger.ui.components.rememberBlurEnabled
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import app.stronger.ui.components.ToastHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.stronger.container
import app.stronger.data.Session
import app.stronger.data.elapsedMillis
import app.stronger.data.isPaused
import app.stronger.ui.components.HSpace
import app.stronger.ui.exercises.ExerciseDetailScreen
import app.stronger.ui.exercises.ExercisesScreen
import app.stronger.ui.history.HistoryScreen
import app.stronger.ui.history.WorkoutDetailScreen
import app.stronger.ui.profile.BodyScreen
import app.stronger.ui.profile.CloudSyncScreen
import app.stronger.ui.profile.HealthScreen
import app.stronger.ui.profile.ProfileScreen
import app.stronger.ui.profile.SettingsScreen
import app.stronger.ui.profile.UpdateDialog
import app.stronger.ui.workout.EditorMode
import app.stronger.ui.workout.FinishedScreen
import app.stronger.ui.workout.SessionEditorRoute
import app.stronger.ui.workout.WorkoutHomeScreen
import app.stronger.ui.workout.ProgramEditorScreen
import app.stronger.ui.workout.ProgramWeeksScreen
import app.stronger.ui.workout.ProgramsScreen
import app.stronger.ui.workout.TemplatesScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** The four tabs, side by side on one screen so they can be swiped between. */
@Serializable object TabsRoute
@Serializable object LiveWorkout
@Serializable data class TemplateEditor(val id: Long = -1)
@Serializable object TemplatesRoute
@Serializable object ProgramsRoute
@Serializable data class ProgramEditor(val id: Long)
@Serializable data class ProgramWeeks(val id: Long)
@Serializable data class ExerciseDetail(val id: Long)
@Serializable data class WorkoutDetail(val id: Long)
@Serializable data class EditWorkout(val id: Long)
@Serializable data class Finished(val id: Long, val trimmedMs: Long = 0)
@Serializable object SettingsRoute
@Serializable object BodyRoute
@Serializable object CloudSyncRoute
@Serializable object HealthRoute

/** Navigation actions screens may take, so they never touch the controller directly. */
class Nav(private val c: NavHostController, private val host: Lifecycle) {
    /** Leaves the current screen. A second tap while it's already leaving does nothing, rather than closing one more. */
    fun back() {
        val leaving = c.currentBackStackEntry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == false
        if (leaving && host.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        c.popBackStack()
    }

    /** Opens the workout in progress: the screen it's already on, if there is one, unless going back to it would drop an edit. */
    fun liveWorkout() {
        val editing = has<EditWorkout>() || has<TemplateEditor>()
        if (!editing && c.popBackStack<LiveWorkout>(inclusive = false)) return
        c.navigate(LiveWorkout) { launchSingleTop = true }
    }

    private inline fun <reified T : Any> has() = runCatching { c.getBackStackEntry<T>() }.isSuccess

    fun template(id: Long = -1) = c.navigate(TemplateEditor(id))
    fun templates() = c.navigate(TemplatesRoute)
    fun programs() = c.navigate(ProgramsRoute)
    fun program(id: Long) = c.navigate(ProgramEditor(id))
    fun programWeeks(id: Long) = c.navigate(ProgramWeeks(id))
    fun exercise(id: Long) = c.navigate(ExerciseDetail(id))
    fun workout(id: Long) = c.navigate(WorkoutDetail(id))
    fun editWorkout(id: Long) = c.navigate(EditWorkout(id))
    fun settings() = c.navigate(SettingsRoute)
    fun body() = c.navigate(BodyRoute)
    fun cloudSync() = c.navigate(CloudSyncRoute)
    fun health() = c.navigate(HealthRoute)
    fun finished(id: Long, trimmedMs: Long = 0) = c.navigate(Finished(id, trimmedMs)) { popUpTo(LiveWorkout) { inclusive = true } }
}

private class Tab(val label: String, val selected: ImageVector, val unselected: ImageVector, val screen: @Composable (Nav) -> Unit)

private val tabs = listOf(
    Tab("Workout", Icons.Filled.PlayCircle, Icons.Outlined.PlayCircle) { WorkoutHomeScreen(it) },
    Tab("History", Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth) { HistoryScreen(it) },
    Tab("Exercises", Icons.Filled.FitnessCenter, Icons.Outlined.FitnessCenter) { ExercisesScreen(it) },
    Tab("Profile", Icons.Filled.Person, Icons.Outlined.Person) { ProfileScreen(it) },
)

@Composable
fun StrongerNav(openWorkoutRequests: StateFlow<Int>) {
    val controller = rememberNavController()
    val host = LocalLifecycleOwner.current.lifecycle
    val nav = remember(controller, host) { Nav(controller, host) }
    val active = LocalContext.current.container.active
    val session by active.session.collectAsStateWithLifecycle()
    val openRequests by openWorkoutRequests.collectAsStateWithLifecycle()
    LaunchedEffect(openRequests) { if (openRequests > 0 && active.isActive) nav.liveWorkout() }

    val entry by controller.currentBackStackEntryAsState()
    val dest = entry?.destination
    val onTab = dest?.hasRoute(TabsRoute::class) == true
    // Which tab is showing: swiping turns the pages, and so does tapping a tab in the toolbar.
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    val selectedTab = pager.currentPage

    // Never over a workout or its results: updating closes the app.
    if (onTab && session == null) UpdateDialog(LocalContext.current.container.updater)

    val fabs = remember { NavBarFabs() }
    // The toolbar's height, kept while it slides away so the tab leaving with it doesn't jump.
    var barInset by remember { mutableStateOf(0.dp) }

    Scaffold(
        snackbarHost = { ToastHost(LocalContext.current.container.toaster) },
        bottomBar = {
            AnimatedVisibility(onTab, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedVisibility(session != null && selectedTab != 0, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        session?.let { WorkoutMiniBar(it, nav::liveWorkout) }
                    }
                    FloatingNavBar(
                        items = tabs.mapIndexed { i, t -> NavBarItem(t.label, if (i == selectedTab) t.selected else t.unselected) { scope.launch { pager.animateScrollToPage(i) } } },
                        selectedIndex = selectedTab,
                        fab = fabs.byTab[tabs[selectedTab].label],
                    )
                }
            }
        },
    ) { padding ->
        if (onTab) barInset = padding.calculateBottomPadding()
        // What scrolls under the floating toolbar blurs and fades into the background.
        val blurHeight by animateDpAsState(if (onTab) barInset + 24.dp else 0.dp, label = "blur")
        // The tabs run to the bottom edge, under the toolbar; every other screen stops at the system's navigation bar.
        // (The screens below read these rather than capture them: a graph that captured a changing inset
        // would be rebuilt whenever the keyboard opens, and the field being typed in would lose focus.)
        CompositionLocalProvider(LocalNavBarFabs provides fabs, LocalBottomBarInset provides barInset) {
            NavHost(
                controller,
                startDestination = TabsRoute,
                modifier = Modifier.bottomBlur(blurHeight, rememberBlurEnabled()),
                // A page arrives from the right over the screen below, which stays put. Going back (the
                // back gesture drives the same animation) it shrinks into a card, then slides off to the right.
                enterTransition = { slideInHorizontally { it } + scaleIn(tween(delayMillis = SLIDE_DELAY), initialScale = PAGE_SHRINK) },
                exitTransition = { fadeOut(targetAlpha = 1f) },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = { pageLeaves() },
                // The back gesture has animations of its own, which only shrink the page unless they're set too.
                // (A single screen can't set them, so the live workout's is chosen here.)
                predictivePopEnterTransition = { EnterTransition.None },
                predictivePopExitTransition = { if (initialState.destination.hasRoute(LiveWorkout::class)) workoutLeaves() else pageLeaves() },
            ) {
                // (Nor may the graph capture which tab is showing: only the pager's state, which stays the same object.)
                composable<TabsRoute> { TabPages(pager, nav) }
                composable<LiveWorkout>(
                    enterTransition = { slideInVertically { it / 3 } + fadeIn() },
                    popExitTransition = { workoutLeaves() },
                ) { Page { SessionEditorRoute(EditorMode.Live, nav) } }
                composable<TemplateEditor> { Page { SessionEditorRoute(EditorMode.Template(it.toRoute<TemplateEditor>().id), nav) } }
                composable<TemplatesRoute> { Page { TemplatesScreen(nav) } }
                composable<ProgramsRoute> { Page { ProgramsScreen(nav) } }
                composable<ProgramEditor> { Page { ProgramEditorScreen(it.toRoute<ProgramEditor>().id, nav) } }
                composable<ProgramWeeks> { Page { ProgramWeeksScreen(it.toRoute<ProgramWeeks>().id, nav) } }
                composable<EditWorkout> { Page { SessionEditorRoute(EditorMode.History(it.toRoute<EditWorkout>().id), nav) } }
                composable<ExerciseDetail> { Page { ExerciseDetailScreen(it.toRoute<ExerciseDetail>().id, nav) } }
                composable<WorkoutDetail> { Page { WorkoutDetailScreen(it.toRoute<WorkoutDetail>().id, nav) } }
                composable<Finished> { Page { it.toRoute<Finished>().let { f -> FinishedScreen(f.id, nav, f.trimmedMs) } } }
                composable<SettingsRoute> { Page { SettingsScreen(nav) } }
                composable<BodyRoute> { Page { BodyScreen(nav) } }
                composable<CloudSyncRoute> { Page { CloudSyncScreen(nav) } }
                composable<HealthRoute> { Page { HealthScreen(nav) } }
            }
        }
    }
}

/** The four tabs side by side: a swipe left or right turns to the next one. */
@Composable
private fun TabPages(pager: PagerState, nav: Nav) {
    val scope = rememberCoroutineScope()
    // Back from another tab goes to Workout first, as it did when each tab was its own screen.
    BackHandler(pager.currentPage != 0) { scope.launch { pager.animateScrollToPage(0) } }
    // A search left open on one tab shouldn't keep the keyboard up over the next.
    val focus = LocalFocusManager.current
    LaunchedEffect(pager.currentPage) { focus.clearFocus() }
    HorizontalPager(pager, key = { tabs[it].label }) { tabs[it].screen(nav) }
}

/** Opens Settings, from the app bar of every tab. */
@Composable
fun SettingsButton(nav: Nav) {
    IconButton(shapes = IconButtonDefaults.shapes(), onClick = { nav.settings() }) { Icon(Icons.Filled.Settings, "Settings") }
}

/** How small a page gets before it slides away, and how long it shrinks before the slide starts. */
private const val PAGE_SHRINK = 0.85f
private const val SLIDE_DELAY = 150

private fun pageLeaves() = scaleOut(targetScale = PAGE_SHRINK) + slideOutHorizontally(tween(delayMillis = SLIDE_DELAY)) { it }

/** The live workout came up from below, so it leaves that way. */
private fun workoutLeaves() = scaleOut(targetScale = 0.95f) + slideOutVertically(tween(delayMillis = SLIDE_DELAY)) { it }

/**
 * A screen that isn't a tab: it stops at the system's navigation bar, and has no toolbar to clear.
 * While it arrives or leaves it's a card, with the screen's own corners and a shadow, over the screen below.
 */
@Composable
private fun AnimatedContentScope.Page(content: @Composable () -> Unit) {
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val moving = transition.currentState != transition.targetState || transition.isSeeking
    val card = if (moving) {
        val shape = RoundedCornerShape(screenCornerRadius())
        Modifier.shadow(8.dp, shape).clip(shape)
    } else Modifier
    CompositionLocalProvider(LocalBottomBarInset provides 0.dp) {
        Box(card.background(MaterialTheme.colorScheme.background).padding(bottom = navBar)) { content() }
    }
}

/** The radius of the display's rounded corners, or a guess where the system doesn't say. */
@Composable
private fun screenCornerRadius() = with(LocalDensity.current) {
    val px = LocalView.current.rootWindowInsets?.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.radius
    px?.takeIf { it > 0 }?.toDp() ?: 28.dp
}

@Composable
fun rememberNow(intervalMillis: Long = 1000): Long = rememberClock(intervalMillis).value

/** The time, ticking every [intervalMillis], for reading only where it's shown: whatever reads it redraws on each tick. */
@Composable
fun rememberClock(intervalMillis: Long = 1000): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(intervalMillis - value % intervalMillis)
    }
}

@Composable
private fun WorkoutMiniBar(session: Session, onOpen: () -> Unit) {
    val now = rememberNow()
    val restLeft = session.restEndsAt?.let { ((it - now) / 1000).takeIf { s -> s >= 0 } }
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(session.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1)
                Text(
                    (if (session.isPaused) "Paused · " else "") + formatClock(session.elapsedMillis(now) / 1000),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (restLeft != null) {
                Icon(Icons.Filled.Timer, null, Modifier.size(20.dp))
                HSpace(6.dp)
                Text(formatClock(restLeft), style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}
