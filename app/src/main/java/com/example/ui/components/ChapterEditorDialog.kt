package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ChapterEntity
import com.example.domain.ImportedTextResult
import com.example.domain.SubtitleAndPdfImporter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterEditorSheet(
    existingStoryTitles: List<String>,
    editingChapter: ChapterEntity? = null,
    defaultStoryTitle: String = "",
    onImportTextFile: suspend (Uri) -> Result<ImportedTextResult>,
    onSaveNew: (
        storyTitle: String,
        chapterName: String,
        text: String,
        isLineMode: Boolean,
        syncedTimesMs: Map<Int, Long>?,
        audioUri: Uri?,
    ) -> Unit,
    onSaveEdit: (
        chapterId: String,
        newName: String,
        newText: String,
        newIsLineMode: Boolean?,
        newSyncedTimesMs: Map<Int, Long>?,
        newAudioUri: Uri?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var storyTitle by remember { mutableStateOf(defaultStoryTitle) }
    var chapterName by remember { mutableStateOf(editingChapter?.name.orEmpty()) }
    var storyText by remember { mutableStateOf(editingChapter?.text.orEmpty()) }
    var selectedAudioUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAudioName by remember {
        mutableStateOf(
            if (editingChapter?.audioPath != null) "Current audio attached" else null,
        )
    }
    var importedTextLabel by remember { mutableStateOf<String?>(null) }
    var importedIsLineMode by remember { mutableStateOf<Boolean?>(null) }
    var importedTimes by remember { mutableStateOf<Map<Int, Long>?>(null) }
    var importError by remember { mutableStateOf<String?>(null) }
    var isImportingText by remember { mutableStateOf(false) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            selectedAudioUri = uri
            selectedAudioName = SubtitleAndPdfImporter.getDisplayName(context, uri) ?: "Audio file"
        }
    }

    val textPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            isImportingText = true
            importError = null
            scope.launch {
                onImportTextFile(uri).onSuccess { res ->
                    storyText = res.text
                    importedIsLineMode = res.isLineMode
                    importedTimes = res.syncedTimesMs
                    importedTextLabel = if (res.syncedTimesMs != null) {
                        "${res.fileName} (exact timing)"
                    } else {
                        res.fileName
                    }
                }.onFailure { err ->
                    importError = err.message ?: "Could not read selected file"
                }
                isImportingText = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (editingChapter == null) "Add chapter" else "Edit chapter",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )

            if (editingChapter == null) {
                OutlinedTextField(
                    value = storyTitle,
                    onValueChange = { storyTitle = it },
                    label = { Text("Story title") },
                    placeholder = { Text("e.g. Sherlock Holmes") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_title_input"),
                )
                if (existingStoryTitles.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        existingStoryTitles.forEach { title ->
                            FilterChip(
                                selected = storyTitle.equals(title, ignoreCase = true),
                                onClick = { storyTitle = title },
                                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = chapterName,
                onValueChange = { chapterName = it },
                label = { Text("Chapter name (optional)") },
                placeholder = { Text("Chapter 1") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("chapter_name_input"),
            )

            // Signature two-tile media picker row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ImportTileCard(
                    title = selectedAudioName ?: "Audio file",
                    subtitle = if (selectedAudioUri != null) "Ready" else "MP3 · M4A · WAV",
                    isSelected = selectedAudioUri != null || editingChapter?.audioPath != null,
                    icon = {
                        Icon(
                            imageVector = if (selectedAudioUri != null) Icons.Rounded.CheckCircle else Icons.Rounded.Headphones,
                            contentDescription = "Pick audio file",
                            modifier = Modifier.size(28.dp),
                        )
                    },
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_audio_tile"),
                )

                ImportTileCard(
                    title = when {
                        isImportingText -> "Reading…"
                        importedTextLabel != null -> importedTextLabel!!
                        else -> "Text · PDF · SRT"
                    },
                    subtitle = if (importedTimes != null) "Exact subtitles" else "TXT · PDF · VTT · LRC",
                    isSelected = importedTextLabel != null,
                    icon = {
                        Icon(
                            imageVector = if (importedTextLabel != null) Icons.Rounded.CheckCircle else Icons.Rounded.Description,
                            contentDescription = "Pick text, PDF, or subtitle file",
                            modifier = Modifier.size(28.dp),
                        )
                    },
                    onClick = {
                        textPicker.launch(
                            arrayOf(
                                "text/plain",
                                "application/pdf",
                                "application/x-subrip",
                                "text/vtt",
                                "*/*",
                            ),
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_text_tile"),
                )
            }

            if (importError != null) {
                Text(
                    text = importError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Text(
                text = "A subtitle file (.srt / .vtt / .lrc) sets exact sentence timing automatically. Otherwise tap Sync inside the reader.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = storyText,
                onValueChange = {
                    storyText = it
                    importedTimes = null
                    importedIsLineMode = null
                },
                label = { Text("Story text") },
                placeholder = { Text("Paste English story text here…") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 240.dp)
                    .testTag("chapter_text_input"),
            )

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cancel_chapter_button"),
                ) {
                    Text("Cancel")
                }

                Button(
                    onClick = {
                        if (editingChapter == null) {
                            onSaveNew(
                                storyTitle,
                                chapterName,
                                storyText,
                                importedIsLineMode ?: false,
                                importedTimes,
                                selectedAudioUri,
                            )
                        } else {
                            onSaveEdit(
                                editingChapter.id,
                                chapterName,
                                storyText,
                                importedIsLineMode,
                                importedTimes,
                                selectedAudioUri,
                            )
                        }
                    },
                    enabled = storyText.isNotBlank() && !isImportingText,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("save_chapter_button"),
                ) {
                    Text("Save chapter", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ImportTileCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
        contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(
            width = 2.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            icon()
            Spacer(Modifier.height(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun RenameStoryDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename story", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                label = { Text("Story title") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_story_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.testTag("confirm_rename_story_button"),
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
