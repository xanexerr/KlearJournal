package com.klearjournal.feature.timeline

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.klearjournal.core.model.JournalMood
import com.klearjournal.core.ui.components.EmptyStateView
import com.klearjournal.core.ui.components.JournalEntryCard
import java.time.LocalDate

private val DailyPrompts = listOf(
    "What was one small moment that made today better?",
    "What are you grateful for right now?",
    "What did you learn or notice today?",
    "Describe a photo you took recently and the story behind it.",
    "What gave you energy today, and what drained it?",
    "What is one thing you want to remember about this week?",
    "Who made a positive impact on your day?",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    viewModel: TimelineViewModel,
    onCreateEntry: (epochDay: Long, prompt: String?) -> Unit,
    onOpenEntry: (entryId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val today = LocalDate.now()
    val todayPrompt = DailyPrompts[today.dayOfYear % DailyPrompts.size]
    val wroteToday = state.entries.any { it.entryDateEpochDay == today.toEpochDay() }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("KlearJournal") },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onCreateEntry(today.toEpochDay(), null) },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Write Today") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = { Text("Search memories, words, or #tag...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.onSearchQueryChanged("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear")
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(JournalMood.entries) { mood ->
                    FilterChip(
                        selected = state.selectedMood == mood,
                        onClick = { viewModel.toggleMoodFilter(mood) },
                        label = { Text("${mood.emoji} ${mood.label}") },
                    )
                }
                items(state.allTags, key = { it.tagId }) { tag ->
                    FilterChip(
                        selected = state.selectedTagId == tag.tagId,
                        onClick = { viewModel.toggleTagFilter(tag.tagId) },
                        label = { Text("#${tag.name} (${tag.entryCount})") },
                    )
                }
            }

            if (state.entries.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Filled.AutoStories,
                    title = "Your story starts here",
                    subtitle = "Today's prompt: \"$todayPrompt\"",
                    actionLabel = "Answer Today's Prompt",
                    onAction = { onCreateEntry(today.toEpochDay(), todayPrompt) },
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (!wroteToday && state.searchQuery.isBlank() && state.selectedMood == null && state.selectedTagId == null) {
                        item(key = "daily_prompt") {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                ),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "Daily Prompt",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = todayPrompt,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FilledTonalButton(
                                        onClick = { onCreateEntry(today.toEpochDay(), todayPrompt) },
                                    ) {
                                        Icon(Icons.Filled.Lightbulb, contentDescription = null)
                                        Text(" Answer Prompt")
                                    }
                                }
                            }
                        }
                    }
                    if (state.onThisDayEntries.isNotEmpty() && state.searchQuery.isBlank()) {
                        item(key = "on_this_day") {
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                ),
                                shape = RoundedCornerShape(18.dp),
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = "On This Day",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    state.onThisDayEntries.forEach { memory ->
                                        JournalEntryCard(
                                            entry = memory,
                                            onClick = { onOpenEntry(memory.entryId) },
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                    }
                                }
                            }
                        }
                    }

                    items(state.entries, key = { it.entryId }) { entry ->
                        JournalEntryCard(
                            entry = entry,
                            onClick = { onOpenEntry(entry.entryId) },
                        )
                    }
                }
            }
        }
    }
}
