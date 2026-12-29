package com.klearjournal.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.klearjournal.core.model.JournalAttachment
import com.klearjournal.core.ui.components.PhotoCollageGrid
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ReaderDateFmt = DateTimeFormatter.ofPattern("EEEE, dd MMMM yyyy", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReaderScreen(
    entryId: Long,
    viewModel: EditorViewModel,
    onEdit: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var lightboxInitialIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(entryId) {
        viewModel.loadOrStart(entryId = entryId, initialEpochDay = LocalDate.now().toEpochDay())
    }

    val attachments = remember(state.attachments, entryId) {
        state.attachments.mapIndexed { idx, photo ->
            JournalAttachment(
                attachmentId = idx.toLong(),
                entryId = entryId,
                filePath = photo.filePath,
                sha256 = photo.sha256,
                width = photo.width,
                height = photo.height,
                sortOrder = idx,
            )
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    val dateText = LocalDate.ofEpochDay(state.entryDateEpochDay).format(ReaderDateFmt)
                    Text(dateText, style = MaterialTheme.typography.titleSmall)
                },
                actions = {
                    if (state.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 12.dp).size(18.dp),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Edit entry")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            state.mood?.let { mood ->
                Surface(
                    color = Color(mood.colorHex).copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text(
                        text = "${mood.emoji} ${mood.label}",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (state.title.isNotBlank()) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (attachments.isNotEmpty()) {
                PhotoCollageGrid(
                    attachments = attachments,
                    onPhotoClick = { index -> lightboxInitialIndex = index },
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Rendered Markdown body with interactive checkboxes
            val lines = remember(state.body) { state.body.lines() }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lines.forEachIndexed { lineIndex, rawLine ->
                    val trimmed = rawLine.trimStart()
                    when {
                        trimmed.startsWith("- [ ] ") || trimmed.startsWith("- [x] ", ignoreCase = true) -> {
                            val checked = trimmed.startsWith("- [x] ", ignoreCase = true)
                            val text = trimmed.drop(6)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.toggleChecklistLineAndPersist(lineIndex) },
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { viewModel.toggleChecklistLineAndPersist(lineIndex) },
                                )
                                Text(
                                    text = parseInlineBold(text),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        textDecoration = if (checked) TextDecoration.LineThrough else TextDecoration.None,
                                    ),
                                    color = if (checked) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                        trimmed.startsWith("## ") -> {
                            Text(
                                text = trimmed.drop(3),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                        }
                        trimmed.startsWith("# ") -> {
                            Text(
                                text = trimmed.drop(2),
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        trimmed.startsWith("> ") -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)),
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = parseInlineBold(trimmed.drop(2)),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontStyle = FontStyle.Italic,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        trimmed.startsWith("- ") -> {
                            Row(modifier = Modifier.padding(start = 6.dp)) {
                                Text("• ", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    text = parseInlineBold(trimmed.drop(2)),
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                        rawLine.isBlank() -> {
                            Spacer(modifier = Modifier.height(6.dp))
                        }
                        else -> {
                            Text(
                                text = parseInlineBold(rawLine),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            }

            if (state.tags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    state.tags.forEach { tag ->
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Text(
                                text = "#$tag",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(80.dp))
        }
    }

    lightboxInitialIndex?.let { startIdx ->
        PhotoLightboxDialog(
            attachments = attachments,
            initialIndex = startIdx,
            onDismiss = { lightboxInitialIndex = null },
        )
    }
}

@Composable
private fun PhotoLightboxDialog(
    attachments: List<JournalAttachment>,
    initialIndex: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (attachments.size - 1).coerceAtLeast(0)),
        pageCount = { attachments.size },
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(File(attachments[page].filePath))
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Text(
                    text = "${pagerState.currentPage + 1} / ${attachments.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                )
                Spacer(modifier = Modifier.width(48.dp))
            }
        }
    }
}

private fun parseInlineBold(input: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    while (cursor < input.length) {
        val start = input.indexOf("**", cursor)
        if (start < 0) {
            append(input.substring(cursor))
            break
        }
        val end = input.indexOf("**", start + 2)
        if (end < 0) {
            append(input.substring(cursor))
            break
        }
        if (start > cursor) append(input.substring(cursor, start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(input.substring(start + 2, end))
        }
        cursor = end + 2
    }
}
