package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SavedWordEntity
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InkBlack
import com.example.ui.theme.SkyBlue
import com.example.ui.theme.SunYellow

private enum class WordFilter { ALL, LEARNING, MASTERED }

@Composable
fun WordsScreen(
    words: List<SavedWordEntity>,
    onPronounce: (String) -> Unit,
    onToggleMastered: (SavedWordEntity) -> Unit,
    onDeleteWord: (String) -> Unit,
    onExportWords: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(WordFilter.ALL) }

    val filtered = remember(words, search, filter) {
        words.filter { w ->
            val matchesSearch = search.isBlank() ||
                w.word.contains(search, ignoreCase = true) ||
                (w.arabicMeaning?.contains(search, ignoreCase = true) == true) ||
                (w.englishDefinition?.contains(search, ignoreCase = true) == true)
            val matchesFilter = when (filter) {
                WordFilter.ALL -> true
                WordFilter.LEARNING -> w.masteryLevel < 2
                WordFilter.MASTERED -> w.masteryLevel >= 2
            }
            matchesSearch && matchesFilter
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Words",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(SunYellow)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = "${words.size}",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkBlack,
                    )
                }
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = onExportWords,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .height(42.dp)
                        .testTag("export_words_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "Export words", modifier = Modifier.size(18.dp))
                        Text("Export .txt", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            if (words.isNotEmpty()) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search saved words or meanings…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("words_search_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filter == WordFilter.ALL,
                        onClick = { filter = WordFilter.ALL },
                        label = { Text("All (${words.size})") },
                    )
                    FilterChip(
                        selected = filter == WordFilter.LEARNING,
                        onClick = { filter = WordFilter.LEARNING },
                        label = { Text("Learning (${words.count { it.masteryLevel < 2 }})") },
                    )
                    FilterChip(
                        selected = filter == WordFilter.MASTERED,
                        onClick = { filter = WordFilter.MASTERED },
                        label = { Text("Mastered (${words.count { it.masteryLevel >= 2 }})") },
                    )
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkBorder,
                        contentDescription = null,
                        tint = SkyBlue,
                        modifier = Modifier.size(64.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = if (words.isEmpty()) "No saved words yet" else "No matching words",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tap any word while reading a story to hear its pronunciation, see Arabic & English meanings, and save it here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.word }) { item ->
                        SavedWordCard(
                            wordEntity = item,
                            onPronounce = { onPronounce(item.word) },
                            onToggleMastered = { onToggleMastered(item) },
                            onDelete = { onDeleteWord(item.word) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedWordCard(
    wordEntity: SavedWordEntity,
    onPronounce: () -> Unit,
    onToggleMastered: () -> Unit,
    onDelete: () -> Unit,
) {
    val isMastered = wordEntity.masteryLevel >= 2
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = wordEntity.word,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        if (!wordEntity.phonetic.isNullOrBlank()) {
                            Text(
                                text = wordEntity.phonetic,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        // The meaning sits next to the word it translates. It used to sit on its
                        // own full-width line, which pushed it into the middle of the card.
                        if (!wordEntity.arabicMeaning.isNullOrBlank()) {
                            Text(
                                text = wordEntity.arabicMeaning,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onPronounce,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Pronounce ${wordEntity.word}")
                }

                IconButton(
                    onClick = onToggleMastered,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = if (isMastered) "Mark as learning" else "Mark as mastered",
                        tint = if (isMastered) EmeraldSuccess else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${wordEntity.word}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (!wordEntity.englishDefinition.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(
                        wordEntity.partOfSpeech?.let { "($it)" },
                        wordEntity.englishDefinition,
                    ).joinToString(" "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!wordEntity.contextSentence.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "“${wordEntity.contextSentence}”",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
