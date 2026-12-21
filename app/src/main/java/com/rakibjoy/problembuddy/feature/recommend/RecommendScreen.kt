package com.rakibjoy.problembuddy.feature.recommend

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakibjoy.problembuddy.core.ui.components.*
import com.rakibjoy.problembuddy.core.ui.theme.appExtras
import com.rakibjoy.problembuddy.domain.model.*
import kotlinx.coroutines.launch
import java.time.*

@Composable
fun RecommendScreen(onNavigateToTrain: (() -> Unit)? = null, viewModel: RecommendViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val open = openLink()
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is RecommendEffect.OpenUrl -> open(effect.url)
                is RecommendEffect.Toast -> launch { snackbar.showSnackbar(effect.message) }
                is RecommendEffect.Undo -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    if (snackbar.showSnackbar(effect.message, "Undo", duration = SnackbarDuration.Short) ==
                        SnackbarResult.ActionPerformed) viewModel.onIntent(RecommendIntent.Save(effect.entry))
                }
            }
        }
    }
    RecommendScreen(state, viewModel::onIntent, onNavigateToTrain, snackbar)
}

private enum class Shelf { Picks, Upsolve, Saved, Skipped }

@Composable
fun RecommendScreen(
    state: RecommendState,
    onIntent: (RecommendIntent) -> Unit,
    onNavigateToTrain: (() -> Unit)? = null,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.Picks) }
    var list by rememberSaveable { mutableStateOf("") }
    var editor by remember { mutableStateOf<PracticeEntry?>(null) }
    val entries = state.entries.values
    val collections = entries.map { it.collection }.filter { it.isNotBlank() }.distinct().sorted()
    val saved = entries.filter { (it.saved || it.solved) && (list !in collections || it.collection == list) }
        .sortedBy { it.reviewAt ?: Long.MAX_VALUE }
    val rows = when (shelf) {
        Shelf.Picks -> state.problems
        Shelf.Upsolve -> state.upsolve
        Shelf.Saved -> saved.map { it.problem }
        Shelf.Skipped -> entries.filter { it.skipped }.map { it.problem }
    }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, topBar = {
        Column {
            AppTopBar {
                IconButton(onClick = { onIntent(RecommendIntent.ToggleSpoilers) }) {
                    Icon(if (state.hideTags) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        if (state.hideTags) "Show topics" else "Hide topics")
                }
                IconButton(onClick = { onIntent(RecommendIntent.Refresh) }) { Icon(Icons.Outlined.Refresh, "Refresh") }
                IconButton(onClick = { shelf = Shelf.Picks; onIntent(RecommendIntent.OpenFilters) }) {
                    Icon(Icons.Outlined.Tune, "Filters")
                }
            }
            Text("Practice", Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Shelf.entries.forEach { section ->
                    FilterChip(shelf == section, { shelf = section }, { Text(section.name) })
                }
            }
        }
    }) { padding ->
        key(shelf, state.filters, list) {
            LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp, 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.stale) item { StaleDataBanner(fetchedAtMillis = state.fetchedAtMillis) }
                if (state.hideTags) item { Text("Spoiler-free mode · topics hidden", color = MaterialTheme.colorScheme.primary) }
                if (shelf == Shelf.Saved && collections.isNotEmpty()) item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf("") + collections).forEach { name ->
                            FilterChip(list == name, { list = name }, { Text(name.ifEmpty { "All saved" }) })
                        }
                    }
                }
                if (shelf == Shelf.Picks && state.totalMatching != null && state.hasCorpus) item {
                    val focus = if (state.filters.weakOnly) " · Focus topics" else ""
                    Text("${rows.size} of ${state.totalMatching} matches$focus",
                        color = MaterialTheme.appExtras.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                if (shelf == Shelf.Upsolve) item {
                    Text("Unfinished attempts and missed problems from recent contests.", style = MaterialTheme.typography.bodyMedium)
                }
                when {
                    state.loading && rows.isEmpty() && shelf in setOf(Shelf.Picks, Shelf.Upsolve) -> items(3) { SkeletonCard() }
                    state.error != null && shelf in setOf(Shelf.Picks, Shelf.Upsolve) -> item {
                        Text(state.error)
                        Button(onClick = { onIntent(RecommendIntent.Refresh) }) { Text("Retry") }
                    }
                    rows.isEmpty() -> item {
                        when (shelf) {
                            Shelf.Saved -> Text("Bookmarks, notes and locally marked solves appear here.")
                            Shelf.Skipped -> Text("You haven’t skipped any problems.")
                            Shelf.Upsolve -> Text("All caught up. New attempts appear after your next sync.")
                            Shelf.Picks -> if (!state.hasCorpus) EmptyCorpusCard({ onNavigateToTrain?.invoke() })
                            else CoachCard("Practice", "No matching problems",
                                "Try a wider range, switch off focus topics or change your tags.", "Edit filters") {
                                onIntent(RecommendIntent.OpenFilters)
                            }
                        }
                    }
                    else -> items(rows, key = { it.key }) { p ->
                        val entry = state.entries[p.key]?.copy(problem = p) ?: PracticeEntry(p)
                        ProblemRow(entry, state, onIntent, { editor = entry })
                    }
                }
            }
        }
    }
    if (state.filterSheetOpen) FilterSheet(state.filters, state.tags,
        { onIntent(RecommendIntent.CloseFilters) }, { onIntent(RecommendIntent.ApplyFilters(it)) })
    editor?.let { item ->
        EditProblem(item, collections, { editor = null }) { changed ->
            onIntent(RecommendIntent.Save(changed))
            editor = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProblemRow(entry: PracticeEntry, state: RecommendState, send: (RecommendIntent) -> Unit, edit: () -> Unit) {
    val p = entry.problem
    val solved = p.key in state.solvedKeys
    val open = { send(RecommendIntent.OpenUrl(p)) }
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = {
        when (it) {
            SwipeToDismissBoxValue.StartToEnd -> open()
            SwipeToDismissBoxValue.EndToStart -> if (!entry.skipped) send(RecommendIntent.Skip(p))
            else -> Unit
        }
        false
    })
    SwipeToDismissBox(state = swipe, backgroundContent = {
        Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) { Text("Open"); Text("Skip") }
    }, enableDismissFromEndToStart = !entry.skipped) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.appExtras.surfaceElevated,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, MaterialTheme.appExtras.borderSubtle)) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(onClick = open)) {
                        Text("${p.rating ?: "—"}  ·  CF ${p.contestId}${p.problemIndex}${if (solved) "  ✓ Solved" else ""}",
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(p.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { send(RecommendIntent.Save(entry.copy(bookmarked = !entry.bookmarked))) }) {
                        Icon(if (entry.bookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            if (entry.bookmarked) "Remove bookmark" else "Bookmark", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (!state.hideTags) {
                    val reason = state.reasons[p.key]
                    if (reason != null) Text(reason, style = MaterialTheme.typography.bodySmall)
                    if (p.tags.isNotEmpty()) Text(p.tags.joinToString("  ·  "), maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = MaterialTheme.appExtras.textSecondary,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (p.mentors.isNotEmpty()) Text("Solved by ${p.mentors.joinToString()}",
                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                if (entry.collection.isNotBlank()) Text("List · ${entry.collection}", color = MaterialTheme.colorScheme.primary)
                if (entry.note.isNotBlank()) Text(entry.note, maxLines = 2, overflow = TextOverflow.Ellipsis)
                entry.reviewAt?.let { Text(reminderText(it), color = MaterialTheme.colorScheme.tertiary) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = open) { Text("Open ↗") }
                    Spacer(Modifier.weight(1f))
                    if (!solved) IconButton(onClick = { send(RecommendIntent.MarkSolved(p)) }) {
                        Icon(Icons.Outlined.CheckCircleOutline, "Mark solved")
                    }
                    if (entry.skipped) TextButton(onClick = { send(RecommendIntent.Save(entry.copy(skipped = false))) }) { Text("Restore") }
                    else IconButton(onClick = { send(RecommendIntent.Skip(p)) }) { Icon(Icons.Outlined.Close, "Skip") }
                    IconButton(onClick = edit) { Icon(Icons.Outlined.MoreHoriz, "Notes, list and reminder") }
                }
            }
        }
    }
}

private fun reminderText(at: Long) = if (at <= System.currentTimeMillis()) "Revision due"
    else "Review on ${Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDate()}"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProblem(entry: PracticeEntry, lists: List<String>, dismiss: () -> Unit, save: (PracticeEntry) -> Unit) {
    var note by rememberSaveable { mutableStateOf(entry.note) }
    var collection by rememberSaveable { mutableStateOf(entry.collection) }
    var due by rememberSaveable { mutableStateOf(entry.reviewAt) }
    var solved by rememberSaveable { mutableStateOf(entry.solved) }
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) Toast.makeText(context, "Your reminder will appear in the app.", Toast.LENGTH_LONG).show()
    }
    ModalBottomSheet(dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 18.dp).padding(bottom = 12.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(entry.problem.title, style = MaterialTheme.typography.headlineMedium)
                OutlinedTextField(collection, { collection = it.take(60) }, Modifier.fillMaxWidth(),
                    label = { Text("List name") }, singleLine = true)
                if (lists.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    lists.forEach { name -> TextButton(onClick = { collection = name }) { Text(name) } }
                }
                OutlinedTextField(note, { note = it.take(4000) }, Modifier.fillMaxWidth(),
                    label = { Text("Personal notes") }, minLines = 3, maxLines = 6)
                Text(due?.let { reminderText(it) } ?: "Revision reminder", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 3, 7, 14).forEach { days ->
                        SuggestionChip(onClick = { due = ZonedDateTime.now().plusDays(days.toLong()).toInstant().toEpochMilli() },
                            label = { Text(if (days == 1) "Tomorrow" else "$days days") })
                    }
                }
                if (due != null) TextButton(onClick = { due = null }) { Text("Clear reminder") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = solved, onCheckedChange = { solved = it })
                    Text("Mark solved locally")
                }
            }
            Button(onClick = {
                if (due != null && due != entry.reviewAt && Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                save(entry.copy(note = note.trim(), collection = collection.trim(), reviewAt = due, solved = solved))
            }, modifier = Modifier.fillMaxWidth()) { Text("Save changes") }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(current: Filters, tags: List<String>, close: () -> Unit, apply: (Filters) -> Unit) {
    var f by remember { mutableStateOf(current) }
    var min by remember { mutableStateOf(f.minRating?.toString().orEmpty()) }
    var max by remember { mutableStateOf(f.maxRating?.toString().orEmpty()) }
    var search by remember { mutableStateOf("") }
    val valid = (min.toIntOrNull() ?: 0) <= (max.toIntOrNull() ?: 9999)
    ModalBottomSheet(close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().padding(horizontal = 18.dp)) {
            Text("Filters", style = MaterialTheme.typography.headlineLarge)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${f.count} problems per load")
                Slider(f.count.toFloat(), { f = f.copy(count = it.toInt().coerceAtLeast(1)) }, valueRange = 1f..30f, steps = 28)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(min, { min = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f),
                        label = { Text("Min rating") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(max, { max = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f),
                        label = { Text("Max rating") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                if (!valid) Text("Minimum exceeds maximum", color = MaterialTheme.colorScheme.error)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Focus topics only", Modifier.weight(1f))
                    Switch(f.weakOnly, { f = f.copy(weakOnly = it) })
                }
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search topics") }, singleLine = true)
                Text("Tap once to include, twice to exclude, again to clear.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (tags + f.includeTags + f.excludeTags).distinct().filter { it.contains(search, true) }.forEach { tag ->
                        val include = tag in f.includeTags
                        val exclude = tag in f.excludeTags
                        FilterChip(include || exclude, {
                            f = when {
                                include -> f.copy(includeTags = f.includeTags - tag, excludeTags = f.excludeTags + tag)
                                exclude -> f.copy(excludeTags = f.excludeTags - tag)
                                else -> f.copy(includeTags = f.includeTags + tag)
                            }
                        }, { Text((if (include) "+ " else if (exclude) "− " else "") + tag) })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { f = Filters(count = current.count); min = ""; max = ""; search = "" }) { Text("Reset") }
                Button(enabled = valid, onClick = { apply(f.copy(minRating = min.toIntOrNull(), maxRating = max.toIntOrNull())) }) {
                    Text("Apply")
                }
            }
        }
    }
}
