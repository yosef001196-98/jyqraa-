package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import com.example.util.CrashLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ReaderSettings
import com.example.data.local.SavedWordEntity
import com.example.domain.ParsedSentence
import com.example.domain.SentenceParser
import com.example.player.PlayerPlaybackState
import com.example.ui.ReaderUiState
import com.example.ui.WordSelectionState
import com.example.ui.components.LineTranslationSheet
import com.example.ui.components.AudioPlayerBar
import com.example.ui.components.WordLookupSheet
import com.example.ui.theme.LocalJyColors
import com.example.ui.theme.LoraFontFamily
import com.example.ui.theme.PlusJakartaSansFontFamily
import com.example.ui.theme.ReaderThemeMode

@Composable
fun ReaderScreen(
    readerState: ReaderUiState,
    playerState: PlayerPlaybackState,
    settings: ReaderSettings,
    savedWords: List<SavedWordEntity>,
    onBackToLibrary: () -> Unit,
    onSelectSentence: (Int) -> Unit,
    onFollowReadingSentence: (Int) -> Unit,
    onWordTapped: (Int, String, Int, Int, String) -> Unit,
    onLongPressLine: (Int, String) -> Unit,
    onDismissLineTranslation: () -> Unit,
    onDismissWord: () -> Unit,
    onPronounceWord: (String) -> Unit,
    onToggleSaveSelectedWord: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBySeconds: (Int) -> Unit,
    onStepSentence: (Int) -> Unit,
    onToggleLoopSentence: () -> Unit,
    onSetAutoFollow: (Boolean) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectShadowingPause: (Long) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    onStartSync: () -> Unit,
    onMarkSyncSentence: () -> Unit,
    onUndoSync: () -> Unit,
    onFinishSync: (Boolean) -> Unit,
    onChangeFontSize: (Int) -> Unit,
    onSetThemeMode: (ReaderThemeMode) -> Unit,
    onSetUseSerif: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val jyColors = LocalJyColors.current
    val listState = rememberLazyListState()
    var showAppearanceMenu by remember { mutableStateOf(false) }

    val chapter = readerState.chapter
    val story = readerState.story

    // Detect a real user drag to pause auto-follow. isScrollInProgress is also true while our own
    // animateScrollToItem below runs, which used to switch auto-follow off on the first auto-scroll.
    val isDragged by listState.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(isDragged, playerState.isPlaying, readerState.syncMode) {
        if (isDragged && (playerState.isPlaying || readerState.syncMode != null)) {
            onSetAutoFollow(false)
        }
    }

    // Reading by scrolling is reading too: the highlighted sentence, and the Arabic under it, follow
    // the page without him tapping a line. While the audio plays the player owns the highlight.
    // True while our own scroll is moving the page. The page's movement must not be read back as
    // him reading somewhere else, or the two chase each other and the page never settles.
    val autoScrolling = remember { mutableStateOf(false) }
    LaunchedEffect(chapter?.id) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> if (!autoScrolling.value) onFollowReadingSentence(index) }
    }

    // Smooth auto-scroll to active sentence or sync target
    val scrollTargetIdx = readerState.syncMode?.targetSentenceIndex ?: readerState.currentSentenceIndex
    LaunchedEffect(scrollTargetIdx, readerState.autoFollowAudio, readerState.syncMode) {
        // Only his own finger keeps the page still: while he drags, our scroll would fight him. Once
        // he lets go, moving the current sentence (a tap, the audio, a jump) has to bring it into
        // view, or the highlight walks off the bottom of the page and nothing follows it.
        val movedByScroll = isDragged && !playerState.isPlaying && readerState.syncMode == null
        if (!movedByScroll && scrollTargetIdx in readerState.sentences.indices && (readerState.autoFollowAudio || readerState.syncMode != null)) {
            val visible = listState.layoutInfo.visibleItemsInfo
            val targetInfo = visible.firstOrNull { it.index == scrollTargetIdx }
            val viewportHeight = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
            val needsScroll = targetInfo == null ||
                targetInfo.offset < viewportHeight / 6 ||
                targetInfo.offset + targetInfo.size > viewportHeight * 5 / 6
            if (needsScroll) {
                // A sentence taller than the viewport must start at the top, otherwise its last
                // lines stay hidden behind the player bar.
                val quarter = (viewportHeight / 4).coerceAtLeast(0)
                val fitsBelowOffset = targetInfo != null && targetInfo.size <= viewportHeight - quarter
                try {
                    autoScrolling.value = true
                    listState.animateScrollToItem(
                        index = scrollTargetIdx,
                        scrollOffset = if (fitsBelowOffset) -quarter else 0,
                    )
                    // Let the list settle so the last few positions it reports are ours, not his.
                    delay(150)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A scroll must never take the reader down with it.
                    CrashLog.crumb("auto-scroll failed at $scrollTargetIdx: ${e.message}")
                } finally {
                    autoScrolling.value = false
                }
            }
        }
    }

    if (chapter == null || story == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryBooks,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(64.dp),
                )
                Text(
                    text = "No chapter open",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text(
                    text = "Open a story chapter from your Library to listen and read sentence by sentence.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = onBackToLibrary,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("go_to_library_button"),
                ) {
                    Text("Go to Library", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Top reader bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBackToLibrary,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("reader_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Library")
            }

            Column(modifier = Modifier.weight(1f)) {
                // One title only. When a chapter carries the story's own name (a single-chapter
                // story, or a chapter he named after the story) both lines printed the same text.
                if (!story.title.trim().equals(chapter.name.trim(), ignoreCase = true)) {
                    Text(
                        text = story.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = chapter.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { showAppearanceMenu = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reader_appearance_button"),
                ) {
                    Icon(Icons.Rounded.FormatSize, contentDescription = "Reading appearance and export")
                }

                DropdownMenu(
                    expanded = showAppearanceMenu,
                    onDismissRequest = { showAppearanceMenu = false },
                ) {
                    Column(
                        modifier = Modifier
                            .width(248.dp)
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Text Size (${settings.fontSizeSp}sp)", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { onChangeFontSize(-2) },
                                modifier = Modifier.weight(1f),
                            ) { Text("A−", fontWeight = FontWeight.Bold) }
                            OutlinedButton(
                                onClick = { onChangeFontSize(2) },
                                modifier = Modifier.weight(1f),
                            ) { Text("A+", fontWeight = FontWeight.Bold) }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Serif story font", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = settings.useSerifFont,
                                onCheckedChange = onSetUseSerif,
                            )
                        }

                        // Manual sync is the fallback for a chapter the automatic alignment could
                        // not work out. It used to sit in the top bar as a two-arrow button on
                        // every chapter with audio, where it looked like clutter.
                        if (playerState.hasMedia) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Sync text with audio", style = MaterialTheme.typography.bodyMedium)
                                TextButton(
                                    onClick = {
                                        showAppearanceMenu = false
                                        if (readerState.syncMode != null) onFinishSync(true) else onStartSync()
                                    },
                                ) {
                                    Text(if (readerState.syncMode != null) "Save" else "Start")
                                }
                            }
                        }

                        Text("Theme", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(
                                ReaderThemeMode.SYSTEM to "Auto",
                                ReaderThemeMode.LIGHT to "Light",
                                ReaderThemeMode.SEPIA to "Paper",
                                ReaderThemeMode.DARK to "Dark",
                            ).forEach { (mode, label) ->
                                FilterChip(
                                    selected = settings.themeMode == mode,
                                    onClick = { onSetThemeMode(mode) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                    }
                }
            }
        }

        // Sync banner when active
        AnimatedVisibility(visible = readerState.syncMode != null) {
            val sync = readerState.syncMode
            if (sync != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sync Mode · Sentence ${sync.targetSentenceIndex + 1} / ${readerState.sentences.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                text = "Tap “Mark Sentence” right as the speaker starts the outlined sentence.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        IconButton(onClick = { onFinishSync(false) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel sync")
                        }
                    }
                }
            }
        }

        // Scrollable reading area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val readingFontFamily = if (settings.useSerifFont) LoraFontFamily else PlusJakartaSansFontFamily
            val textStyle = TextStyle(
                fontFamily = readingFontFamily,
                fontSize = settings.fontSizeSp.sp,
                lineHeight = (settings.fontSizeSp * 1.75f).sp,
                color = MaterialTheme.colorScheme.onBackground,
            )

            if (readerState.sentences.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "This chapter has no text yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Open the chapter editor from the Library and paste the story text, then come back.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxSize(),
                    contentPadding = PaddingValues(
                        // Wider margins and more air between sentences: the reader is now the whole
                        // screen, so the page can breathe instead of packing lines to fit a tab bar.
                        start = 22.dp,
                        end = 20.dp,
                        top = 12.dp,
                        bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    itemsIndexed(
                        items = readerState.sentences,
                        key = { idx, _ -> idx },
                    ) { idx, sentence ->
                        val isCurrent = idx == readerState.currentSentenceIndex
                        val isSyncTarget = readerState.syncMode?.targetSentenceIndex == idx
                        val selectedInThisSentence = readerState.selectedWord?.takeIf { it.sentenceIndex == idx }

                        SentenceItemRow(
                            sentence = sentence,
                            textStyle = textStyle,
                            isCurrent = isCurrent,
                            isSyncTarget = isSyncTarget,
                            selectedWord = selectedInThisSentence,
                            translation = if (isCurrent) readerState.sentenceTranslations[idx] else null,
                            highlightColor = jyColors.sentenceHighlight,
                            accentBarColor = jyColors.accentBar,
                            selectedWordBg = jyColors.wordSelectedBg,
                            selectedWordText = jyColors.wordSelectedText,
                            onTapSentence = { onSelectSentence(idx) },
                            onTapWord = { rawToken, start, end ->
                                onWordTapped(idx, rawToken, start, end, sentence.text)
                            },
                            onLongPressLine = { onLongPressLine(idx, sentence.text) },
                        )
                    }
                }
            }
        }

        // Working out where the sentences are in the audio. Reading carries on while it runs.
        val aligningProgress = readerState.aligningProgress
        if (aligningProgress != null && readerState.syncMode == null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("aligning_indicator"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    progress = { aligningProgress / 100f },
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Text(
                    text = "Matching the text to the audio… $aligningProgress%",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Bottom control surface: either Sync Tap Bar or Audio Player Bar
        if (readerState.syncMode != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = onUndoSync,
                        enabled = readerState.syncMode.targetSentenceIndex > 0,
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("sync_undo_button"),
                    ) {
                        Icon(Icons.Rounded.Undo, contentDescription = "Undo last mark")
                    }

                    Button(
                        onClick = onMarkSyncSentence,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("sync_mark_button"),
                    ) {
                        Icon(Icons.Rounded.TouchApp, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Mark Sentence", fontWeight = FontWeight.ExtraBold)
                    }

                    OutlinedButton(
                        onClick = { onFinishSync(true) },
                        modifier = Modifier
                            .height(54.dp)
                            .testTag("sync_done_button"),
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            AudioPlayerBar(
                playerState = playerState,
                currentSentenceIndex = readerState.currentSentenceIndex,
                totalSentences = readerState.sentences.size,
                loopSentence = readerState.loopSentence,
                shadowingPauseMs = settings.shadowingPauseMs,
                sleepTimerRemainingSec = readerState.sleepTimerRemainingSec,
                isShadowingPausing = readerState.isShadowingPausing,
                showFollowAudio = !readerState.autoFollowAudio && playerState.hasMedia,
                onFollowAudio = { onSetAutoFollow(true) },
                onTogglePlayPause = onTogglePlayPause,
                onSeekTo = onSeekTo,
                onSeekBySeconds = onSeekBySeconds,
                onStepSentence = onStepSentence,
                onToggleLoopSentence = onToggleLoopSentence,
                onSelectSpeed = onSelectSpeed,
                onSelectShadowingPause = onSelectShadowingPause,
                onSelectSleepTimer = onSelectSleepTimer,
            )
        }
    }

    readerState.selectedWord?.let { sel ->
        val isSaved = savedWords.any { it.word.equals(sel.word, ignoreCase = true) }
        WordLookupSheet(
            selection = sel,
            isSaved = isSaved,
            onPronounce = { onPronounceWord(sel.word) },
            onToggleSave = onToggleSaveSelectedWord,
            onDismiss = onDismissWord,
        )
    }

    readerState.lineTranslation?.let { line ->
        LineTranslationSheet(state = line, onDismiss = onDismissLineTranslation)
    }

}

@Composable
private fun SentenceItemRow(
    sentence: ParsedSentence,
    textStyle: TextStyle,
    isCurrent: Boolean,
    isSyncTarget: Boolean,
    selectedWord: WordSelectionState?,
    translation: String?,
    highlightColor: androidx.compose.ui.graphics.Color,
    accentBarColor: androidx.compose.ui.graphics.Color,
    selectedWordBg: androidx.compose.ui.graphics.Color,
    selectedWordText: androidx.compose.ui.graphics.Color,
    onTapSentence: () -> Unit,
    onTapWord: (rawToken: String, start: Int, end: Int) -> Unit,
    onLongPressLine: () -> Unit,
) {
    var layoutResult by remember(sentence.text) { mutableStateOf<TextLayoutResult?>(null) }

    val annotated = remember(sentence.text, selectedWord) {
        buildAnnotatedString {
            append(sentence.text)
            if (selectedWord != null &&
                selectedWord.charStart >= 0 &&
                selectedWord.charEnd <= sentence.text.length &&
                selectedWord.charStart < selectedWord.charEnd
            ) {
                addStyle(
                    style = SpanStyle(
                        background = selectedWordBg,
                        color = selectedWordText,
                        fontWeight = FontWeight.Bold,
                    ),
                    start = selectedWord.charStart,
                    end = selectedWord.charEnd,
                )
            }
        }
    }

    val topMargin = if (sentence.isNewParagraph) 14.dp else 0.dp

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topMargin),
        shape = RoundedCornerShape(14.dp),
        color = if (isCurrent) highlightColor else androidx.compose.ui.graphics.Color.Transparent,
        border = if (isSyncTarget) BorderStroke(2.dp, MaterialTheme.colorScheme.secondary) else null,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(sentence.text) {
                    // A long press asks for the whole line; a tap still asks for one word.
                    detectTapGestures(
                        onLongPress = { onLongPressLine() },
                        onTap = { offset ->
                            val layout = layoutResult
                            if (layout == null) {
                                onTapSentence()
                                return@detectTapGestures
                            }
                            val charOffset = layout.getOffsetForPosition(offset)
                            val tokenRange = findWordTokenRange(sentence.text, charOffset)
                            if (tokenRange != null) {
                                val token = sentence.text.substring(tokenRange.first, tokenRange.last + 1)
                                if (SentenceParser.cleanTappedWord(token).isNotEmpty()) {
                                    onTapWord(token, tokenRange.first, tokenRange.last + 1)
                                    return@detectTapGestures
                                }
                            }
                            onTapSentence()
                        },
                    )
                },
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(vertical = 8.dp)
                        .width(5.dp)
                        .height(32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accentBarColor),
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = annotated,
                    style = textStyle,
                    onTextLayout = { layoutResult = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                )
                // The Arabic of the sentence he is on, there before he asks for it. It sits
                // under the line, quieter than the story, and only on the current sentence so
                // the page never fills up with translations he has already passed.
                if (!translation.isNullOrBlank()) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Text(
                            text = translation,
                            fontSize = (textStyle.fontSize.value * 0.8f).sp,
                            lineHeight = (textStyle.fontSize.value * 1.4f).sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 14.dp, bottom = 10.dp)
                                .testTag("sentence_translation"),
                        )
                    }
                }
            }
        }
    }
}

private fun findWordTokenRange(text: String, offset: Int): IntRange? {
    if (text.isEmpty() || offset !in text.indices) return null
    if (text[offset].isWhitespace()) return null
    var start = offset
    while (start > 0 && !text[start - 1].isWhitespace()) start--
    var end = offset
    while (end < text.lastIndex && !text[end + 1].isWhitespace()) end++
    return start..end
}
