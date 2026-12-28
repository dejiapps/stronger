package app.stronger.ui.workout

import app.stronger.ui.theme.menu
import app.stronger.ui.theme.dialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilledIconButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.stronger.container
import app.stronger.data.DEFAULT_POOL_DRAW
import app.stronger.data.ExerciseEntity
import app.stronger.data.ProgramEntity
import app.stronger.data.TemplateEntity
import app.stronger.data.WorkoutEntity
import app.stronger.data.addDay
import app.stronger.data.addWeek
import app.stronger.data.dayRefs
import app.stronger.data.duplicateWeek
import app.stronger.data.moveDay
import app.stronger.data.removeDay
import app.stronger.data.removeWeek
import app.stronger.data.setDayTemplate
import app.stronger.data.typicalDuration
import app.stronger.data.upNext
import app.stronger.data.weeks
import app.stronger.ui.Nav
import app.stronger.ui.components.EmptyState
import app.stronger.ui.components.HSpace
import app.stronger.ui.components.VSpace
import app.stronger.ui.formatDurationShort
import app.stronger.ui.plural
import app.stronger.ui.theme.card
import app.stronger.ui.theme.listCard
import app.stronger.ui.relativeDay
import kotlinx.coroutines.launch

/** What a program with no name is called on screen. */
private const val UNNAMED = "Unnamed program"

private val ProgramEntity.title get() = name.ifBlank { UNNAMED }

/** "Bench Press, Squat & 2 more", or how a pool draws; "Empty" with no exercises. */
@Composable
private fun templateSummary(t: TemplateEntity, exercises: Map<Long, ExerciseEntity>): String {
    val repo = LocalContext.current.container.repo
    return remember(t.exercisesJson, t.isPool, t.poolDraw, exercises) {
        val names = repo.templateExercises(t).map { exercises[it.exerciseId]?.name ?: "Exercise" }
        when {
            names.isEmpty() -> "Empty"
            t.isPool -> "Pool · draws ${minOf(t.poolDraw ?: DEFAULT_POOL_DRAW, names.size)} of ${names.size}"
            names.size <= 2 -> names.joinToString(" & ")
            else -> names.take(2).joinToString(", ") + " & ${names.size - 2} more"
        }
    }
}

// ---- The Workout tab's card ----

/** The program you're doing: what's up next, with a button to start it, and the rest of that week. */
@Composable
internal fun CurrentProgramCard(
    program: ProgramEntity,
    templates: List<TemplateEntity>,
    exercises: Map<Long, ExerciseEntity>,
    workouts: List<WorkoutEntity>,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onPreview: (TemplateEntity, ProgramSpot) -> Unit,
    onStart: (TemplateEntity, ProgramSpot) -> Unit,
) {
    val repo = LocalContext.current.container.repo
    val byId = remember(templates) { templates.associateBy { it.id } }
    val weeks = remember(program.weeksJson) { program.weeks() }
    val next = remember(weeks, program.nextDayKey, byId) { weeks.upNext(program.nextDayKey) { it in byId } }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.listCard),
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The name opens every week, to do a different day from the one that's next.
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "See all weeks", onClick = onOpen).padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(program.title, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (next != null) {
                            Text(
                                "Week ${next.week + 1} of ${weeks.size} · All weeks", style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit program") }
            }
            if (next == null) {
                Text(
                    "This program has no workouts yet. Add a day to its first week to get going.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 12.dp, top = 4.dp, bottom = 12.dp),
                )
                OutlinedButton(onClick = onEdit, shapes = ButtonDefaults.shapes()) { Text("Add workouts") }
                return@Column
            }
            val t = byId.getValue(next.templateId)
            val spot = ProgramSpot(program.id, next.key)
            VSpace(8.dp)
            Surface(
                onClick = { onPreview(t, spot) },
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth().padding(end = 12.dp),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text("Next up · Day ${next.day + 1}", style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary)
                    Text(t.name, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val lines = remember(t.exercisesJson, exercises) {
                        repo.templateExercises(t).map { it.sets.size to (exercises[it.exerciseId]?.name ?: "Exercise") }
                    }
                    VSpace(4.dp)
                    if (t.isPool) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Shuffle, null, Modifier.size(16.dp))
                            Text(" Draws ${minOf(t.poolDraw ?: DEFAULT_POOL_DRAW, lines.size)} of ${lines.size} exercises", style = MaterialTheme.typography.bodyMedium)
                        }
                    } else {
                        lines.take(4).forEach { (sets, name) ->
                            Text("$sets × $name", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (lines.size > 4) Text("+ ${lines.size - 4} more", style = MaterialTheme.typography.bodyMedium)
                        if (lines.isEmpty()) Text("No exercises yet", style = MaterialTheme.typography.bodyMedium)
                    }
                    val duration = remember(workouts, t.id, t.name) { typicalDuration(workouts, t.id, t.name) }
                    VSpace(8.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, null, Modifier.size(16.dp))
                        Text(
                            " " + (t.lastUsedAt?.relativeDay() ?: "Never done") + (duration?.let { " · about ${formatDurationShort(it)}" } ?: ""),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                    VSpace(12.dp)
                    Button(
                        onClick = { onStart(t, spot) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = ButtonDefaults.MediumContainerHeight),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(if (t.isPool) Icons.Filled.Shuffle else Icons.Filled.PlayArrow, null)
                        HSpace(8.dp)
                        Text(if (t.isPool) "Draw and start" else "Start workout", style = MaterialTheme.typography.titleMediumEmphasized)
                    }
                }
            }
            val week = remember(weeks, byId, next.week) { weeks.dayRefs { it in byId }.filter { it.week == next.week } }
            if (week.size > 1) {
                VSpace(12.dp)
                week.forEach { day ->
                    val dayTemplate = byId.getValue(day.templateId)
                    val isNext = day.key == next.key
                    val done = day.day < next.day
                    Row(
                        Modifier.fillMaxWidth().padding(end = 12.dp).clickable(onClickLabel = "Preview") { onPreview(dayTemplate, ProgramSpot(program.id, day.key)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when {
                            done -> Icon(Icons.Filled.CheckCircle, "Done", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            isNext -> Icon(Icons.Filled.PlayCircle, "Next up", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            else -> Icon(Icons.Outlined.RadioButtonUnchecked, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.outline)
                        }
                        HSpace(12.dp)
                        Text("Day ${day.day + 1}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
                        Text(
                            dayTemplate.name,
                            style = if (isNext) MaterialTheme.typography.bodyLargeEmphasized else MaterialTheme.typography.bodyLarge,
                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

// ---- Every week of a program, to start any day ----

@Composable
fun ProgramWeeksScreen(id: Long, nav: Nav) {
    val c = LocalContext.current.container
    val loaded by remember(id) { c.repo.program(id) }.collectAsStateWithLifecycle(Unit)
    val templates by c.repo.templates.collectAsStateWithLifecycle(emptyList())
    val exercises by c.repo.exerciseIndex.collectAsStateWithLifecycle(emptyMap())
    val start = rememberStartWorkout(nav)
    val sheets = rememberTemplateSheets(nav, exercises, start)
    val program = loaded as? ProgramEntity
    LaunchedEffect(loaded) { if (loaded == null) nav.back() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(program?.title.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { nav.program(id) }) { Icon(Icons.Filled.Edit, "Edit program") } },
            )
        },
    ) { padding ->
        if (program == null) return@Scaffold
        val byId = remember(templates) { templates.associateBy { it.id } }
        val weeks = remember(program.weeksJson) { program.weeks() }
        val days = remember(weeks, byId) { weeks.dayRefs { it in byId } }
        val next = remember(weeks, program.nextDayKey, byId) { weeks.upNext(program.nextDayKey) { it in byId } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp)) {
            if (days.isEmpty()) {
                item {
                    EmptyState(Icons.Outlined.EventRepeat, "No workouts yet", "Add a day to a week of this program to see it here.") {
                        OutlinedButton(onClick = { nav.program(id) }) { Text("Add workouts") }
                    }
                }
            } else {
                item {
                    Text(
                        "Start any day. The program carries on from the one you finish.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
            }
            weeks.forEachIndexed { w, _ ->
                val inWeek = days.filter { it.week == w }
                if (inWeek.isEmpty()) return@forEachIndexed
                item(key = "week$w") {
                    val current = next?.week == w
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    ) {
                        Column(Modifier.padding(vertical = 12.dp)) {
                            Text(
                                "Week ${w + 1}" + if (current) " · This week" else "",
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                            )
                            inWeek.forEach { day ->
                                val t = byId.getValue(day.templateId)
                                val spot = ProgramSpot(program.id, day.key)
                                val isNext = day.key == next?.key
                                Row(
                                    Modifier.fillMaxWidth().clickable(onClickLabel = "Preview") { sheets.preview(t, spot) }.padding(start = 20.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            "Day ${day.day + 1}" + if (isNext) " · Next up" else "",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isNext) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(t.name, style = MaterialTheme.typography.bodyLargeEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            templateSummary(t, exercises), style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    HSpace(8.dp)
                                    val go = {
                                        if (t.isPool) sheets.preview(t, spot)
                                        else start(c.repo.sessionFromTemplate(t).copy(programId = spot.programId, programDayKey = spot.dayKey))
                                    }
                                    val label = "Start week ${w + 1}, day ${day.day + 1}"
                                    if (isNext) FilledIconButton(onClick = go) { Icon(Icons.Filled.PlayArrow, label) }
                                    else FilledTonalIconButton(onClick = go) { Icon(Icons.Filled.PlayArrow, label) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---- Templates, on a screen of their own once a program has their place on the Workout tab ----

@Composable
fun TemplatesScreen(nav: Nav) {
    val c = LocalContext.current.container
    val templates by c.repo.templates.collectAsStateWithLifecycle(emptyList())
    val workouts by c.repo.workouts.collectAsStateWithLifecycle(emptyList())
    val exercises by c.repo.exerciseIndex.collectAsStateWithLifecycle(emptyMap())
    val start = rememberStartWorkout(nav)
    val sheets = rememberTemplateSheets(nav, exercises, start)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Templates") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { FilledTonalIconButton(onClick = { nav.template() }, modifier = Modifier.padding(end = 8.dp)) { Icon(Icons.Filled.Add, "New template") } },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp)) {
            if (templates.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Outlined.ViewAgenda, "No templates yet",
                        "Save the workouts you repeat, like Push, Pull or Legs, and use them as the days of a program.",
                    ) { OutlinedButton(onClick = { nav.template() }) { Text("Create a template") } }
                }
            }
            templateCards(templates, upNext = null, exercises, workouts, sheets, nav)
        }
    }
}

// ---- All programs ----

@Composable
fun ProgramsScreen(nav: Nav) {
    val c = LocalContext.current.container
    val programs by c.repo.programs.collectAsStateWithLifecycle(null)
    val templates by c.repo.templates.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var deleting by remember { mutableStateOf<ProgramEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    fun create() {
        // One program per tap, however fast the second one comes.
        if (creating) return
        creating = true
        scope.launch { nav.program(c.repo.createProgram()); creating = false }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Programs") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { FilledTonalIconButton(onClick = ::create, modifier = Modifier.padding(end = 8.dp)) { Icon(Icons.Filled.Add, "New program") } },
            )
        },
    ) { padding ->
        val list = programs ?: return@Scaffold
        val templateIds = remember(templates) { templates.map { it.id }.toSet() }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 24.dp)) {
            if (list.isEmpty()) {
                item {
                    EmptyState(
                        Icons.Outlined.EventRepeat, "No programs yet",
                        "A program is weeks of workouts in a set order, like Upper, Lower and Cardio on repeat. Stronger shows which one is next.",
                    ) { OutlinedButton(onClick = ::create) { Text("Create a program") } }
                }
            }
            items(list, key = { it.id }) { p ->
                val weeks = remember(p.weeksJson) { p.weeks() }
                val days = remember(weeks, templateIds) { weeks.dayRefs { it in templateIds } }
                val next = remember(weeks, p.nextDayKey, templateIds) { weeks.upNext(p.nextDayKey) { it in templateIds } }
                var menu by remember { mutableStateOf(false) }
                val muted = if (p.isCurrent) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                Card(
                    onClick = { nav.program(p.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (p.isCurrent) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.card,
                    ),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.animateItem().fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Column(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 16.dp)) {
                        if (p.isCurrent) {
                            Text("Current program", style = MaterialTheme.typography.labelLargeEmphasized, color = muted, modifier = Modifier.padding(top = 4.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(p.title, style = MaterialTheme.typography.titleMediumEmphasized, modifier = Modifier.weight(1f))
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Program options") }
                                DropdownMenu(containerColor = MaterialTheme.colorScheme.menu, expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; nav.program(p.id) })
                                    DropdownMenuItem(
                                        text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                        onClick = { menu = false; scope.launch { c.repo.duplicateProgram(p.id) } },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = { menu = false; deleting = p },
                                    )
                                }
                            }
                        }
                        if (p.notes.isNotBlank()) {
                            Text(p.notes, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 2, modifier = Modifier.padding(end = 12.dp))
                            VSpace(4.dp)
                        }
                        Text(
                            "${plural(weeks.size, "week")} · ${plural(days.size, "workout")}" +
                                (next?.takeIf { p.isCurrent }?.let { " · next is week ${it.week + 1}, day ${it.day + 1}" } ?: ""),
                            style = MaterialTheme.typography.bodyMedium, color = muted,
                        )
                        VSpace(8.dp)
                        if (p.isCurrent) FilledTonalButton(onClick = { scope.launch { c.repo.setCurrentProgram(null) } }, shapes = ButtonDefaults.shapes()) { Text("Stop following") }
                        else FilledTonalButton(onClick = { scope.launch { c.repo.setCurrentProgram(p.id) } }, shapes = ButtonDefaults.shapes()) { Text("Make current") }
                    }
                }
            }
        }
    }
    deleting?.let { p -> DeleteProgramDialog(p, onDismiss = { deleting = null }) { scope.launch { c.repo.deleteProgram(p.id) } } }
}

@Composable
private fun DeleteProgramDialog(p: ProgramEntity, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        containerColor = MaterialTheme.colorScheme.dialog,
        onDismissRequest = onDismiss,
        title = { Text("Delete \"${p.title}\"?") },
        text = { Text("Its templates and the workouts you've done from it stay.") },
        confirmButton = { TextButton(onClick = { onDismiss(); onDelete() }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- One program: its weeks and days ----

/** Every change is saved as it's made, so there is nothing to save or discard on the way out. */
@Composable
fun ProgramEditorScreen(id: Long, nav: Nav) {
    val c = LocalContext.current.container
    val loaded by remember(id) { c.repo.program(id) }.collectAsStateWithLifecycle(Unit)
    val templates by c.repo.templates.collectAsStateWithLifecycle(emptyList())
    val exercises by c.repo.exerciseIndex.collectAsStateWithLifecycle(emptyMap())
    val scope = rememberCoroutineScope()
    val start = rememberStartWorkout(nav)
    val sheets = rememberTemplateSheets(nav, exercises, start)
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    /** The week a day is being added to, or the day whose workout is being changed. */
    var picking by remember { mutableStateOf<Picking?>(null) }

    // Deleted, here or from the cloud: nothing left to show.
    LaunchedEffect(loaded) { if (loaded == null) nav.back() }
    val program = loaded as? ProgramEntity
    val byId = remember(templates) { templates.associateBy { it.id } }
    val weeks = remember(program?.weeksJson) { program?.weeks().orEmpty() }
    val next = remember(weeks, program?.nextDayKey, byId) { weeks.upNext(program?.nextDayKey) { it in byId } }
    fun edit(change: (List<app.stronger.data.ProgramWeek>) -> List<app.stronger.data.ProgramWeek>) { scope.launch { c.repo.editProgramWeeks(id, change) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Program") },
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (program != null) {
                        IconButton(onClick = { scope.launch { c.repo.setCurrentProgram(id.takeUnless { program.isCurrent }) } }) {
                            if (program.isCurrent) Icon(Icons.Filled.Star, "Current program. Stop following", tint = MaterialTheme.colorScheme.primary)
                            else Icon(Icons.Outlined.StarBorder, "Make current program")
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Program options") }
                            DropdownMenu(containerColor = MaterialTheme.colorScheme.menu, expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                    onClick = { menu = false; scope.launch { c.repo.duplicateProgram(id); nav.back() } },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { menu = false; deleting = true },
                                )
                            }
                        }
                    }
                },
            )
        },
        modifier = Modifier.imePadding(),
    ) { padding ->
        if (program == null) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 32.dp),
        ) {
            item(key = "name") { ProgramNameFields(program) { change -> scope.launch { c.repo.updateProgram(id, change) } } }
            weeks.forEachIndexed { w, week ->
                item(key = "week$w") {
                    var weekMenu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Week ${w + 1}", style = MaterialTheme.typography.titleLargeEmphasized, modifier = Modifier.weight(1f))
                        FilledTonalIconButton(onClick = { picking = Picking(week = w) }) { Icon(Icons.Filled.Add, "Add day to week ${w + 1}") }
                        Box {
                            IconButton(onClick = { weekMenu = true }) { Icon(Icons.Filled.MoreVert, "Week ${w + 1} options") }
                            DropdownMenu(containerColor = MaterialTheme.colorScheme.menu, expanded = weekMenu, onDismissRequest = { weekMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text("Duplicate week") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                    onClick = { weekMenu = false; edit { it.duplicateWeek(w) } },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete week", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                    onClick = { weekMenu = false; edit { it.removeWeek(w) } },
                                )
                            }
                        }
                    }
                }
                if (week.days.isEmpty()) item(key = "empty$w") {
                    Text(
                        "No days yet. Add the workouts of this week in the order you do them.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(week.days, key = { _, d -> "day${d.key}" }) { d, day ->
                    val t = byId[day.templateId]
                    var dayMenu by remember { mutableStateOf(false) }
                    Card(
                        onClick = { if (t != null) sheets.preview(t, ProgramSpot(id, day.key)) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.card),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.animateItem().fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Day ${d + 1}" + if (program.isCurrent && day.key == next?.key) " · Next up" else "",
                                    style = MaterialTheme.typography.labelLargeEmphasized, color = MaterialTheme.colorScheme.primary,
                                )
                                Text(t?.name ?: "Deleted template", style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    t?.let { templateSummary(it, exercises) } ?: "Pick another workout for this day, or remove it.",
                                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Box {
                                IconButton(onClick = { dayMenu = true }) { Icon(Icons.Filled.MoreVert, "Day ${d + 1} options") }
                                DropdownMenu(containerColor = MaterialTheme.colorScheme.menu, expanded = dayMenu, onDismissRequest = { dayMenu = false }) {
                                    if (t != null) {
                                        DropdownMenuItem(
                                            text = { Text("Edit workout") }, leadingIcon = { Icon(Icons.Filled.Edit, null) },
                                            onClick = { dayMenu = false; nav.template(t.id) },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Change workout") }, leadingIcon = { Icon(Icons.Filled.SwapHoriz, null) },
                                        onClick = { dayMenu = false; picking = Picking(dayKey = day.key) },
                                    )
                                    if (t != null) {
                                        DropdownMenuItem(
                                            text = { Text("Make its own copy") }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null) },
                                            onClick = {
                                                dayMenu = false
                                                scope.launch { c.repo.duplicateTemplate(t.id)?.let { copy -> c.repo.editProgramWeeks(id) { it.setDayTemplate(day.key, copy) } } }
                                            },
                                        )
                                        if (day.key != next?.key) {
                                            DropdownMenuItem(
                                                text = { Text("Make next up") }, leadingIcon = { Icon(Icons.Filled.PlayArrow, null) },
                                                onClick = { dayMenu = false; scope.launch { c.repo.setNextProgramDay(id, day.key) } },
                                            )
                                        }
                                    }
                                    if (d > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Move up") }, leadingIcon = { Icon(Icons.Filled.ArrowUpward, null) },
                                            onClick = { dayMenu = false; edit { it.moveDay(day.key, -1) } },
                                        )
                                    }
                                    if (d < week.days.lastIndex) {
                                        DropdownMenuItem(
                                            text = { Text("Move down") }, leadingIcon = { Icon(Icons.Filled.ArrowDownward, null) },
                                            onClick = { dayMenu = false; edit { it.moveDay(day.key, 1) } },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Remove day", color = MaterialTheme.colorScheme.error) },
                                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                                        onClick = { dayMenu = false; edit { it.removeDay(day.key) } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = "addWeek") {
                FilledTonalButton(
                    onClick = { edit { it.addWeek() } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp).heightIn(min = ButtonDefaults.MediumContainerHeight),
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(Icons.Filled.Add, null)
                    HSpace(8.dp)
                    Text("Add week")
                }
            }
        }
    }

    picking?.let { target ->
        fun use(templateId: Long) = edit { w -> target.dayKey?.let { w.setDayTemplate(it, templateId) } ?: w.addDay(target.week, templateId) }
        PickTemplateSheet(
            title = if (target.dayKey != null) "Change workout" else "Add day to week ${target.week + 1}",
            templates = templates, exercises = exercises,
            onDismiss = { picking = null },
            onPick = { picking = null; use(it.id) },
            onNew = {
                picking = null
                scope.launch {
                    val created = c.repo.createDayTemplate()
                    c.repo.editProgramWeeks(id) { w -> target.dayKey?.let { w.setDayTemplate(it, created) } ?: w.addDay(target.week, created) }
                    nav.template(created)
                }
            },
        )
    }
    if (deleting && program != null) DeleteProgramDialog(program, onDismiss = { deleting = false }) { scope.launch { c.repo.deleteProgram(id) } }
}

private data class Picking(val week: Int = 0, val dayKey: Long? = null)

/** The program's name and description, saved as they're typed. */
@Composable
private fun ProgramNameFields(program: ProgramEntity, update: ((ProgramEntity) -> ProgramEntity) -> Unit) {
    // Kept here once read: what comes back from the database mustn't move the cursor mid-word.
    var name by rememberSaveable(program.id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(program.name)) }
    var notes by rememberSaveable(program.id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(program.notes)) }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        BasicTextField(
            value = name,
            onValueChange = { v -> if (v.text != name.text) update { it.copy(name = v.text.trim()) }; name = v },
            textStyle = MaterialTheme.typography.headlineMediumEmphasized.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (name.text.isEmpty()) Text("Program name", style = MaterialTheme.typography.headlineMediumEmphasized, color = MaterialTheme.colorScheme.onSurfaceVariant)
                inner()
            },
        )
        VSpace(4.dp)
        BasicTextField(
            value = notes,
            onValueChange = { v -> if (v.text != notes.text) update { it.copy(notes = v.text) }; notes = v },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (notes.text.isEmpty()) Text("Description", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.outline)
                inner()
            },
        )
    }
}

/** Picks the template a day is: a new one, or one already made. */
@Composable
private fun PickTemplateSheet(
    title: String,
    templates: List<TemplateEntity>,
    exercises: Map<Long, ExerciseEntity>,
    onDismiss: () -> Unit,
    onPick: (TemplateEntity) -> Unit,
    onNew: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp).navigationBarsPadding()) {
            Text(title, style = MaterialTheme.typography.headlineSmallEmphasized)
            Text(
                "A day is one of your templates. Use the same one on several days and an edit changes them all.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VSpace(12.dp)
            Button(onClick = onNew, modifier = Modifier.fillMaxWidth(), shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Filled.Add, null)
                HSpace(8.dp)
                Text("New workout")
            }
            VSpace(8.dp)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                templates.forEach { t ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(t) }.padding(vertical = 10.dp)) {
                        Text(t.name, style = MaterialTheme.typography.titleMediumEmphasized, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            templateSummary(t, exercises), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
