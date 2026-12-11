package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChapterEntity
import com.example.data.local.StoryEntity
import com.example.data.local.StoryWithChapters
import com.example.ui.theme.DangerRed
import com.example.ui.theme.LocalJyColors
import com.example.ui.theme.ReaderThemeMode
import com.example.ui.theme.StoryCoverPairs

@Composable
fun LibraryScreen(
    stories: List<StoryWithChapters>,
    activeChapterId: String?,
    savedWordsCount: Int,
    listeningMinutes: Int,
    themeMode: ReaderThemeMode,
    onToggleTheme: () -> Unit,
    onToggleStoryExpanded: (String, Boolean) -> Unit,
    onOpenChapter: (StoryEntity, ChapterEntity) -> Unit,
    onAddChapterClick: () -> Unit,
    onEditChapterClick: (ChapterEntity) -> Unit,
    onDeleteChapter: (ChapterEntity) -> Unit,
    onRenameStoryClick: (StoryEntity) -> Unit,
    onDeleteStory: (StoryEntity) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackupUri: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val jyColors = LocalJyColors.current
    var searchQuery by remember { mutableStateOf("") }
    var showBackupMenu by remember { mutableStateOf(false) }
    var pendingDeleteStory by remember { mutableStateOf<StoryEntity?>(null) }
    var pendingDeleteChapter by remember { mutableStateOf<ChapterEntity?>(null) }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportBackupUri(uri)
    }

    val filteredStories = remember(stories, searchQuery) {
        if (searchQuery.isBlank()) {
            stories
        } else {
            val q = searchQuery.trim().lowercase()
            stories.mapNotNull { item ->
                val storyMatch = item.story.title.lowercase().contains(q)
                val matchingChapters = item.chapters.filter { it.name.lowercase().contains(q) }
                when {
                    storyMatch -> item
                    matchingChapters.isNotEmpty() -> item.copy(chapters = matchingChapters)
                    else -> null
                }
            }
        }
    }

    val totalChapters = stories.sumOf { it.chapters.size }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddChapterClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                icon = { Icon(Icons.Rounded.Add, contentDescription = "Add chapter") },
                text = { Text("Add chapter", fontWeight = FontWeight.ExtraBold) },
                modifier = Modifier.testTag("add_chapter_fab"),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Read outside drawBehind: a draw scope is not a composable, so the theme
                    // cannot be asked for a colour inside it.
                    val underlineColor = MaterialTheme.colorScheme.primary
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.displaySmall,
                        modifier = Modifier
                            .weight(1f)
                            .drawBehind {
                                val underlineHeight = 8.dp.toPx()
                                drawRect(
                                    color = underlineColor,
                                    topLeft = Offset(0f, size.height - underlineHeight + 2.dp.toPx()),
                                    size = Size(112.dp.toPx(), underlineHeight),
                                )
                            },
                    )

                    Box {
                        IconButton(
                            onClick = { showBackupMenu = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("library_backup_menu_button"),
                        ) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "Backup and restore options")
                        }
                        DropdownMenu(
                            expanded = showBackupMenu,
                            onDismissRequest = { showBackupMenu = false },
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Backup, contentDescription = null) },
                                text = { Text("Export library backup (.json)") },
                                onClick = {
                                    showBackupMenu = false
                                    onExportBackup()
                                },
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Rounded.Restore, contentDescription = null) },
                                text = { Text("Restore backup (.json)") },
                                onClick = {
                                    showBackupMenu = false
                                    restoreLauncher.launch(arrayOf("application/json", "*/*"))
                                },
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("toggle_theme_button"),
                    ) {
                        Icon(
                            imageVector = if (jyColors.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Switch theme",
                        )
                    }
                }

                // Quick study summary strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatBadge(label = "Stories", value = "${stories.size}", modifier = Modifier.weight(1f))
                    StatBadge(label = "Chapters", value = "$totalChapters", modifier = Modifier.weight(1f))
                    StatBadge(label = "Words", value = "$savedWordsCount", modifier = Modifier.weight(1f))
                    StatBadge(label = "Minutes", value = "$listeningMinutes", modifier = Modifier.weight(1f))
                }

                if (stories.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search stories or chapters…") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .testTag("library_search_input"),
                    )
                }

                if (filteredStories.isEmpty()) {
                    EmptyLibraryCard(
                        isSearching = searchQuery.isNotBlank(),
                        onAddChapterClick = onAddChapterClick,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        itemsIndexed(
                            items = filteredStories,
                            key = { _, item -> item.story.id },
                        ) { index, storyWithChapters ->
                            StoryCard(
                                item = storyWithChapters,
                                coverIndex = index,
                                activeChapterId = activeChapterId,
                                onToggleExpand = {
                                    onToggleStoryExpanded(
                                        storyWithChapters.story.id,
                                        !storyWithChapters.story.isExpanded,
                                    )
                                },
                                onOpenChapter = { chapter -> onOpenChapter(storyWithChapters.story, chapter) },
                                onEditChapter = onEditChapterClick,
                                onDeleteChapter = { pendingDeleteChapter = it },
                                onRenameStory = { onRenameStoryClick(storyWithChapters.story) },
                                onDeleteStory = { pendingDeleteStory = storyWithChapters.story },
                            )
                        }
                    }
                }
            }
        }
    }

    pendingDeleteStory?.let { story ->
        AlertDialog(
            onDismissRequest = { pendingDeleteStory = null },
            title = { Text("Delete story?", fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${story.title}\" and all its chapters and local audio?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStory(story)
                        pendingDeleteStory = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteStory = null }) { Text("Cancel") }
            },
        )
    }

    pendingDeleteChapter?.let { ch ->
        AlertDialog(
            onDismissRequest = { pendingDeleteChapter = null },
            title = { Text("Delete chapter?", fontWeight = FontWeight.Bold) },
            text = { Text("Delete \"${ch.name}\" and its audio from this device?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteChapter(ch)
                        pendingDeleteChapter = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteChapter = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StatBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StoryCard(
    item: StoryWithChapters,
    coverIndex: Int,
    activeChapterId: String?,
    onToggleExpand: () -> Unit,
    onOpenChapter: (ChapterEntity) -> Unit,
    onEditChapter: (ChapterEntity) -> Unit,
    onDeleteChapter: (ChapterEntity) -> Unit,
    onRenameStory: () -> Unit,
    onDeleteStory: () -> Unit,
) {
    val story = item.story
    val chapters = remember(item.chapters) { item.chapters.sortedBy { it.orderIndex } }
    val (bgColor, fgColor) = StoryCoverPairs[coverIndex % StoryCoverPairs.size]
    var showStoryMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(bgColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = (story.title.firstOrNull() ?: '?').uppercase(),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = fgColor,
                    )
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = story.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (chapters.size == 1) "1 chapter" else "${chapters.size} chapters",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Box {
                    IconButton(onClick = { showStoryMenu = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Story options")
                    }
                    DropdownMenu(expanded = showStoryMenu, onDismissRequest = { showStoryMenu = false }) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                            text = { Text("Rename story") },
                            onClick = {
                                showStoryMenu = false
                                onRenameStory()
                            },
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed) },
                            text = { Text("Delete story", color = DangerRed) },
                            onClick = {
                                showStoryMenu = false
                                onDeleteStory()
                            },
                        )
                    }
                }

                Icon(
                    imageVector = if (story.isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.KeyboardArrowRight,
                    contentDescription = if (story.isExpanded) "Collapse chapters" else "Expand chapters",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(visible = story.isExpanded) {
                Column(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    chapters.forEachIndexed { idx, ch ->
                        val isActive = ch.id == activeChapterId
                        var showChapterMenu by remember { mutableStateOf(false) }
                        val progress = if (ch.durationMs > 0L) {
                            (ch.lastPositionMs.toFloat() / ch.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }

                        Surface(
                            onClick = { onOpenChapter(ch) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                            contentColor = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chapter_item_${ch.id}"),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.outline),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }

                                    Spacer(Modifier.width(10.dp))

                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )

                                    // One status icon instead of two: synced timings imply audio, so a
                                    // chapter only needs the headphones when it has audio and no sync.
                                    // Two icons cost the chapter name the room it needs.
                                    if (!ch.syncedTimesJson.isNullOrBlank()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = "Synced with its audio",
                                            modifier = Modifier
                                                .padding(start = 4.dp)
                                                .size(16.dp),
                                        )
                                    } else if (!ch.audioPath.isNullOrBlank()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Headphones,
                                            contentDescription = "Has audio",
                                            modifier = Modifier
                                                .padding(start = 4.dp)
                                                .size(16.dp),
                                        )
                                    }

                                    Box {
                                        IconButton(
                                            onClick = { showChapterMenu = true },
                                            modifier = Modifier.size(32.dp),
                                        ) {
                                            Icon(Icons.Rounded.MoreVert, contentDescription = "Chapter options", modifier = Modifier.size(18.dp))
                                        }
                                        DropdownMenu(
                                            expanded = showChapterMenu,
                                            onDismissRequest = { showChapterMenu = false },
                                        ) {
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                                text = { Text("Edit chapter") },
                                                onClick = {
                                                    showChapterMenu = false
                                                    onEditChapter(ch)
                                                },
                                            )
                                            DropdownMenuItem(
                                                leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = DangerRed) },
                                                text = { Text("Delete chapter", color = DangerRed) },
                                                onClick = {
                                                    showChapterMenu = false
                                                    onDeleteChapter(ch)
                                                },
                                            )
                                        }
                                    }
                                }

                                if (progress > 0.01f) {
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(4.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLibraryCard(
    isSearching: Boolean,
    onAddChapterClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (!isSearching) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_story_1796819295004),
                contentDescription = "Open storybook with musical notes",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(width = 240.dp, height = 180.dp)
                    .clip(RoundedCornerShape(24.dp)),
            )
            Spacer(Modifier.height(16.dp))
        }
        Text(
            text = if (isSearching) "No matching chapters" else "Ready to read?",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (isSearching) {
                "Try a different story or chapter title."
            } else {
                "Add a chapter with its audio and text (TXT, PDF, or SRT/VTT/LRC subtitles) to read with synced audio and tap-to-translate."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (!isSearching) {
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = onAddChapterClick,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("empty_add_chapter_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add your first chapter", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
