package com.rakibjoy.problembuddy.feature.home

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakibjoy.problembuddy.core.ui.components.*
import com.rakibjoy.problembuddy.core.ui.theme.appExtras
import com.rakibjoy.problembuddy.domain.model.*

@Composable
fun HomeScreen(
    onNavigateToRecommend: () -> Unit,
    onNavigateToTrain: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val open = openLink()
    val data = state.result
    val next = data?.nextPick
    val pending = state.job?.status == TrainingJob.Status.RUNNING
    Column {
        AppTopBar {
            IconButton(onClick = { viewModel.refresh() }) { Icon(Icons.Outlined.Refresh, "Refresh") }
            IconButton(onClick = onNavigateToSettings) { Icon(Icons.Outlined.Settings, "Settings") }
        }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp, 10.dp, 18.dp, 24.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)) {
            item {
                Row(Modifier.fillMaxWidth().clickable(onClick = onNavigateToProfile),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Today", fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                        Text(state.handle.orEmpty(), style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.appExtras.textSecondary)
                    }
                    HandleAvatar(state.handle, data?.info?.titlePhotoUrl ?: data?.info?.avatarUrl,
                        data?.let { Tier.forMaxRating(it.rating) }, 44.dp)
                }
            }
            if (state.error != null) item {
                Text("Couldn't sync your profile. ${state.error}")
                TextButton(onClick = { viewModel.refresh() }) { Text("Try again") }
            }
            if (data?.stale == true) item { StaleDataBanner(fetchedAtMillis = data.fetchedAt) }
            if (data != null && data.librarySize == 0) item {
                CoachCard("First steps", if (pending) "Syncing ${state.job?.handle}" else "Choose a mentor",
                    if (pending) "Your plan will update when the import finishes."
                    else "Pick a Codeforces user you admire. We'll find problems they solved that suit your level.",
                    if (pending) "View progress" else "Explore mentors", onNavigateToTrain)
            }
            if (data != null && next != null) item {
                val p = next.problem
                val source = p.mentors.take(2).joinToString(" and ")
                val detail = listOfNotNull(
                    data.reasons[p.key]?.takeUnless { state.hideTags },
                    source.takeIf { it.isNotBlank() }?.let { "Solved by $it" }
                ).joinToString("  ·  ").ifBlank { "Codeforces ${p.contestId}${p.problemIndex}" }
                CoachCard("${next.role}   /   ${p.rating ?: "Unrated"}   ·   ${p.contestId}${p.problemIndex}",
                    p.title, detail, "Open problem") { open(p.url) }
            } else if (data?.plan?.any { it.pending } == true) item {
                CoachCard("Daily plan", "Waiting for a verdict",
                    "Refresh after Codeforces finishes judging your submission.", "Refresh") { viewModel.refresh() }
            } else if (data != null && data.librarySize > 0) item {
                val finished = data.plan.isNotEmpty()
                CoachCard("Daily plan", if (finished) "Plan complete" else "No picks in range",
                    if (finished) "You've finished today’s set. Explore more problems or take a break."
                    else "Try another difficulty range in Practice or add a mentor.", "Browse practice", onNavigateToRecommend)
            }
            if (data == null && state.busy) item { SkeletonCard(Modifier.height(180.dp)) }
            if (data != null) {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat("Rating", data.info.rating?.toString() ?: "—", state.delta)
                        Stat("Solved", data.acceptedCount.toString())
                        Stat("Day streak", data.streak.toString())
                    }
                }
                if (data.streak > 0 && !data.todaySolved) item {
                    Text("Solve one before midnight to keep your ${data.streak}-day streak.", color = MaterialTheme.colorScheme.tertiary)
                }
                if (state.due.isNotEmpty()) item {
                    Text("Revision due", style = MaterialTheme.typography.headlineSmall)
                    state.due.forEach { entry ->
                        TextButton(onClick = { open(entry.problem.url) }) { Text(entry.problem.title) }
                    }
                }
                if (data.plan.isNotEmpty()) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Daily plan", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                            Text("${data.plan.count { it.complete }} / ${data.plan.size} done", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.appExtras.surfaceElevated,
                            contentColor = MaterialTheme.colorScheme.onSurface) {
                            Column {
                                data.plan.forEachIndexed { index, pick ->
                                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                                    PlanRow(pick) { open(pick.problem.url) }
                                }
                            }
                        }
                    }
                }
                item {
                    Button(onClick = onNavigateToRecommend, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text("Go to practice")
                    }
                }
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Last 7 days", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = onNavigateToSettings) { Text("${data.weekly} / ${state.weeklyGoal} solves") }
                    }
                    LinearProgressIndicator(progress = { (data.weekly.toFloat() / state.weeklyGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp))
                    Spacer(Modifier.height(12.dp))
                    TargetPicker(data.goal, { viewModel.goal(it) })
                    val target = data.goal ?: Tier.entries.firstOrNull { it.floor > data.rating }
                    if (target != null) {
                        val left = target.floor - data.rating
                        Text(if (left > 0) "$left points to ${target.label}" else "${target.label} reached",
                            style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val focus = data.topics.firstOrNull { it.available > 0 }
                if (focus != null && !state.hideTags) item {
                    OutlinedCard(onClick = onNavigateToProfile, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("Topic to revisit", color = MaterialTheme.colorScheme.primary)
                            Text(focus.tag, style = MaterialTheme.typography.headlineMedium)
                            Text("${focus.covered} of ${focus.available} near your level solved · ${focus.unfinished} unfinished")
                        }
                    }
                }
            }
            state.contest?.let { contest ->
                item { UpcomingContestCard(contest, { open("https://codeforces.com/contestRegistration/${contest.id}") }) }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, delta: Int? = null) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, style = MaterialTheme.typography.headlineLarge)
            if (delta != null) Text(if (delta >= 0) " +$delta" else " $delta",
                color = if (delta >= 0) MaterialTheme.appExtras.deltaPositive else MaterialTheme.appExtras.deltaNegative,
                style = MaterialTheme.typography.labelMedium)
        }
        Text(label, color = MaterialTheme.appExtras.textSecondary, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PlanRow(pick: Pick, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (pick.pending) Icon(Icons.Outlined.Schedule, "Judging", tint = MaterialTheme.colorScheme.primary)
        else Icon(if (pick.complete) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            if (pick.complete) "Completed" else "To do", tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            val label = if (pick.pending) "Judging" else pick.problem.rating?.toString() ?: "Unrated"
            Text("${pick.role}  ·  $label", color = MaterialTheme.appExtras.textSecondary,
                style = MaterialTheme.typography.labelMedium)
            Text(pick.problem.title, style = MaterialTheme.typography.titleLarge)
        }
        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Open", modifier = Modifier.size(18.dp))
    }
}
