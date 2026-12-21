package com.rakibjoy.problembuddy.feature.train

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakibjoy.problembuddy.core.ui.components.*
import com.rakibjoy.problembuddy.core.ui.theme.appExtras
import com.rakibjoy.problembuddy.domain.model.TrainingJob

@Composable
fun TrainScreen(onPractice: () -> Unit, viewModel: TrainViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            if (effect is TrainEffect.ShowToast) Toast.makeText(context, effect.message, Toast.LENGTH_SHORT).show()
        }
    }
    TrainScreen(state, viewModel::onIntent, onPractice)
}

@Composable
fun TrainScreen(state: TrainState, onIntent: (TrainIntent) -> Unit, onPractice: () -> Unit) {
    val job = state.activeJob
    val running = job?.status == TrainingJob.Status.RUNNING || job?.status == TrainingJob.Status.QUEUED
    val data = state.corpus
    val focus = LocalFocusManager.current
    var remove by remember { mutableStateOf<String?>(null) }
    Column {
        AppTopBar()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Mentors", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Learn from people you admire. Add a Codeforces handle to practice the problems they solved.",
                color = MaterialTheme.appExtras.textSecondary)
            OutlinedTextField(value = state.handleInput, onValueChange = { onIntent(TrainIntent.HandleChanged(it)) },
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), singleLine = true,
                label = { Text("Mentor handle") }, isError = state.handleValidation is HandleValidation.Invalid,
                leadingIcon = { Icon(Icons.Outlined.Person, null) },
                trailingIcon = {
                    if (state.handleValidation == HandleValidation.Validating) CircularProgressIndicator(Modifier.size(20.dp))
                    if (state.handleValidation == HandleValidation.Valid) Icon(Icons.Outlined.CheckCircle, "Valid handle")
                })
            (state.handleValidation as? HandleValidation.Invalid)?.let {
                Text(it.reason, color = MaterialTheme.colorScheme.error)
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("tourist", "jiangly", "Um_nik").forEach { handle ->
                    SuggestionChip(onClick = { onIntent(TrainIntent.HandleChanged(handle)) }, label = { Text(handle) })
                }
            }
            if (running) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Syncing ${job.handle}…", Modifier.weight(1f))
                    TextButton(onClick = { onIntent(TrainIntent.CancelClicked) }) { Text("Cancel") }
                }
            } else {
                Button(onClick = { focus.clearFocus(); onIntent(TrainIntent.StartClicked) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = state.startEnabled) {
                    Text(if (state.handleHistory.any { it.handle.equals(state.handleInput.trim(), true) })
                        "Sync mentor" else "Add mentor")
                }
                if (job?.status == TrainingJob.Status.FAILED) {
                    Text(job.error ?: "Import failed", color = MaterialTheme.colorScheme.error)
                }
            }
            if (data.totalProblems > 0) {
                Surface(color = MaterialTheme.appExtras.accentVioletDim, shape = RoundedCornerShape(18.dp)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Problem library", style = MaterialTheme.typography.headlineSmall)
                        Text("${data.totalProblems} problems  ·  ${data.distinctTags} topics  ·  ${data.handleCount} ${if (data.handleCount == 1) "mentor" else "mentors"}")
                        TextButton(onClick = onPractice) { Text("See my picks  →") }
                    }
                }
            }
            if (state.handleHistory.isNotEmpty()) Text("Your mentors", style = MaterialTheme.typography.headlineSmall)
            state.handleHistory.forEach { mentor ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(mentor.handle, style = MaterialTheme.typography.titleLarge)
                        Text(mentor.problemsAddedApprox?.let { "$it rated solves" } ?: "Sync for titles and attribution",
                            style = MaterialTheme.typography.bodySmall)
                        mentor.lastRunAtMillis?.let { time ->
                            Text(android.text.format.DateUtils.getRelativeTimeSpanString(time).toString(),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.appExtras.textSecondary)
                        }
                    }
                    IconButton(onClick = { onIntent(TrainIntent.ReRunHandle(mentor.handle)) }, enabled = !running) {
                        Icon(Icons.Outlined.Refresh, "Sync ${mentor.handle}")
                    }
                    IconButton(onClick = { remove = mentor.handle }, enabled = !running) {
                        Icon(Icons.Outlined.DeleteOutline, "Remove ${mentor.handle}")
                    }
                }
                HorizontalDivider()
            }
            if (data.totalProblems > 0) {
                Text("By difficulty", style = MaterialTheme.typography.headlineSmall)
                data.perTierCounts.filterValues { it > 0 }.forEach { (tier, count) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(tier.label, Modifier.weight(1.4f), style = MaterialTheme.typography.bodySmall)
                        LinearProgressIndicator(progress = { count.toFloat() / (data.perTierCounts.values.maxOrNull() ?: 1) },
                            modifier = Modifier.weight(1f))
                        Text(count.toString(), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
    remove?.let { handle ->
        AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove $handle?") },
            text = { Text("Shared problems, bookmarks and notes will stay.") },
            confirmButton = { TextButton(onClick = { onIntent(TrainIntent.RemoveHandle(handle)); remove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
    }
}
