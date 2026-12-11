package com.example.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LibraryBooks
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.LibraryBooks
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ChapterEntity
import com.example.util.CrashLog
import com.example.data.local.StoryEntity
import com.example.ui.components.ChapterEditorSheet
import com.example.ui.components.RenameStoryDialog
import com.example.ui.screens.LearnScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PracticeScreen
import com.example.ui.screens.ReaderScreen
import com.example.ui.screens.WordsScreen
import com.example.ui.theme.JyStoryTheme
import com.example.ui.theme.ReaderThemeMode
import java.io.File

@Composable
fun JyStoryApp(viewModel: JyStoryViewModel) {
    val context = LocalContext.current
    val stories by viewModel.stories.collectAsStateWithLifecycle()
    val savedWords by viewModel.savedWords.collectAsStateWithLifecycle()
    val savedLines by viewModel.savedLines.collectAsStateWithLifecycle()
    val reviewState by viewModel.reviewState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val readerState by viewModel.readerState.collectAsStateWithLifecycle()

    // Records when the first screen is actually on the glass, for the same reason as above.
    LaunchedEffect(Unit) {
        CrashLog.crumb("first frame: ${android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()}ms")
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var showAddChapterSheet by remember { mutableStateOf(false) }
    var editingChapter by remember { mutableStateOf<ChapterEntity?>(null) }
    var renamingStory by remember { mutableStateOf<StoryEntity?>(null) }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.currentSnackbarData?.dismiss()
            // Quiet on purpose: no action, short, and it never takes focus or blocks a tap on the
            // text underneath while he is reading.
            snackbarHostState.showSnackbar(
                message = msg,
                withDismissAction = false,
                duration = SnackbarDuration.Short,
            )
        }
    }

    LaunchedEffect(Unit) {
        viewModel.shareEvents.collect { payload ->
            runCatching {
                val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(exportDir, payload.fileName)
                file.writeText(payload.content, Charsets.UTF_8)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file,
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = payload.mimeType
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, payload.fileName)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Export ${payload.fileName}"))
            }
        }
    }

    BackHandler(
        enabled = reviewState.active ||
            readerState.syncMode != null ||
            readerState.selectedWord != null ||
            readerState.lineTranslation != null ||
            currentTab != AppTab.LIBRARY,
    ) {
        when {
            reviewState.active -> viewModel.closeDailyReview()
            readerState.syncMode != null -> viewModel.finishSyncMode(save = true)
            readerState.selectedWord != null -> viewModel.dismissWordSelection()
            readerState.lineTranslation != null -> viewModel.dismissLineTranslation()
            else -> viewModel.selectTab(AppTab.LIBRARY)
        }
    }

    val systemDark = isSystemInDarkTheme()

    JyStoryTheme(themeMode = settings.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 720.dp

            Scaffold(
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    // The reader is the one screen without tabs. He reads there for a long time and
                    // asked for the page rather than a strip of tabs under it, with the back arrow
                    // as the way out, so this is on purpose and not a bar that got pushed off.
                    if (!useNavRail && currentTab != AppTab.READER) {
                        JyBottomNavBar(
                            currentTab = currentTab,
                            onSelectTab = viewModel::selectTab,
                        )
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useNavRail && currentTab != AppTab.READER) {
                        JyNavRail(
                            currentTab = currentTab,
                            onSelectTab = viewModel::selectTab,
                        )
                    }

                    // Back to a plain swap: the cross-fade kept the outgoing screen composed too,
                    // which is extra work at exactly the moment the phone is already busy.
                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.LIBRARY -> LibraryScreen(
                            stories = stories,
                            activeChapterId = readerState.chapter?.id,
                            savedWordsCount = savedWords.size,
                            listeningMinutes = settings.totalListeningMinutes,
                            themeMode = settings.themeMode,
                            onToggleTheme = {
                                val currentlyDark = when (settings.themeMode) {
                                    ReaderThemeMode.DARK -> true
                                    ReaderThemeMode.LIGHT, ReaderThemeMode.SEPIA -> false
                                    ReaderThemeMode.SYSTEM -> systemDark
                                }
                                viewModel.setThemeMode(if (currentlyDark) ReaderThemeMode.LIGHT else ReaderThemeMode.DARK)
                            },
                            onToggleStoryExpanded = viewModel::toggleStoryExpanded,
                            onOpenChapter = viewModel::openChapter,
                            onAddChapterClick = { showAddChapterSheet = true },
                            onEditChapterClick = { editingChapter = it },
                            onDeleteChapter = viewModel::deleteChapter,
                            onRenameStoryClick = { renamingStory = it },
                            onDeleteStory = { viewModel.deleteStory(it.id) },
                            onExportBackup = viewModel::exportLibraryBackup,
                            onImportBackupUri = viewModel::importLibraryBackup,
                        )

                        AppTab.READER -> ReaderScreen(
                            readerState = readerState,
                            playerState = playerState,
                            settings = settings,
                            savedWords = savedWords,
                            onBackToLibrary = { viewModel.selectTab(AppTab.LIBRARY) },
                            onSelectSentence = viewModel::selectSentence,
                            onFollowReadingSentence = viewModel::followReadingSentence,
                            onWordTapped = viewModel::onWordTapped,
                            onLongPressLine = viewModel::onLineLongPressed,
                            onDismissLineTranslation = viewModel::dismissLineTranslation,
                            onDismissWord = viewModel::dismissWordSelection,
                            onPronounceWord = viewModel::pronounceText,
                            onToggleSaveSelectedWord = viewModel::toggleSaveSelectedWord,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSeekTo = viewModel::seekTo,
                            onSeekBySeconds = viewModel::seekBySeconds,
                            onStepSentence = viewModel::stepSentence,
                            onToggleLoopSentence = viewModel::toggleLoopSentence,
                            onSetAutoFollow = viewModel::setAutoFollow,
                            onSelectSpeed = viewModel::setPlaybackSpeed,
                            onSelectShadowingPause = viewModel::setShadowingPause,
                            onSelectSleepTimer = viewModel::setSleepTimerMinutes,
                            onStartSync = viewModel::startSyncMode,
                            onMarkSyncSentence = viewModel::markSyncSentence,
                            onUndoSync = viewModel::undoSyncSentence,
                            onFinishSync = viewModel::finishSyncMode,
                            onChangeFontSize = viewModel::changeFontSize,
                            onSetThemeMode = viewModel::setThemeMode,
                            onSetUseSerif = viewModel::setUseSerifFont,
                        )

                        AppTab.LEARN -> LearnScreen(
                            words = savedWords,
                            lines = savedLines,
                            reviewState = reviewState,
                            onStartReview = viewModel::startDailyReview,
                            onRevealCard = viewModel::revealReviewCard,
                            onAnswerCard = viewModel::answerReviewCard,
                            onCloseReview = viewModel::closeDailyReview,
                            onPronounce = viewModel::pronounceText,
                            onOpenDictionary = { viewModel.selectTab(AppTab.WORDS) },
                        )

                        AppTab.WORDS -> WordsScreen(
                            words = savedWords,
                            lines = savedLines,
                            onPronounce = viewModel::pronounceText,
                            onToggleMastered = { w ->
                                val next = if (w.masteryLevel >= 2) 0 else 2
                                viewModel.updateWordMastery(w.word, next)
                            },
                            onDeleteWord = viewModel::deleteSavedWord,
                            onDeleteLine = viewModel::deleteSavedLine,
                            onExportWords = viewModel::exportWordsTxt,
                        )

                        AppTab.PRACTICE -> PracticeScreen(
                            words = savedWords,
                            onPronounce = viewModel::pronounceText,
                            onUpdateMastery = viewModel::updateWordMastery,
                            onGoToLibrary = { viewModel.selectTab(AppTab.LIBRARY) },
                        )
                    }
                    }
                }
            }
        }

        if (showAddChapterSheet || editingChapter != null) {
            ChapterEditorSheet(
                existingStoryTitles = stories.map { it.story.title },
                editingChapter = editingChapter,
                defaultStoryTitle = readerState.story?.title.orEmpty(),
                onImportTextFile = viewModel::importTextFile,
                onSaveNew = { storyTitle, chapterName, text, isLineMode, syncedTimes, audioUri ->
                    viewModel.addChapter(
                        storyTitle = storyTitle,
                        chapterName = chapterName,
                        text = text,
                        isLineMode = isLineMode,
                        syncedTimesMs = syncedTimes,
                        audioUri = audioUri,
                        onDone = { showAddChapterSheet = false },
                    )
                },
                onSaveEdit = { id, newName, newText, newLineMode, newTimes, newAudio ->
                    viewModel.updateChapter(
                        chapterId = id,
                        newName = newName,
                        newText = newText,
                        newIsLineMode = newLineMode,
                        newSyncedTimesMs = newTimes,
                        newAudioUri = newAudio,
                        onDone = { editingChapter = null },
                    )
                },
                onDismiss = {
                    showAddChapterSheet = false
                    editingChapter = null
                },
            )
        }

        renamingStory?.let { story ->
            RenameStoryDialog(
                initialTitle = story.title,
                onConfirm = { newTitle ->
                    viewModel.renameStory(story.id, newTitle)
                    renamingStory = null
                },
                onDismiss = { renamingStory = null },
            )
        }
    }
}

@Composable
private fun JyBottomNavBar(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
    ) {
        val navItems = listOf(
            Triple(AppTab.LIBRARY, "Library", Icons.Rounded.LibraryBooks to Icons.Outlined.LibraryBooks),
            Triple(AppTab.READER, "Reader", Icons.Rounded.MenuBook to Icons.Outlined.MenuBook),
            Triple(AppTab.LEARN, "Learn", Icons.Rounded.School to Icons.Outlined.School),
            Triple(AppTab.WORDS, "Words", Icons.Rounded.Bookmark to Icons.Outlined.BookmarkBorder),
            Triple(AppTab.PRACTICE, "Practice", Icons.Rounded.School to Icons.Outlined.School),
        )
        navItems.forEach { (tab, label, icons) ->
            val selected = currentTab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = label,
                    )
                },
                label = {
                    Text(
                        text = label,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
            )
        }
    }
}

@Composable
private fun JyNavRail(
    currentTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        val navItems = listOf(
            Triple(AppTab.LIBRARY, "Library", Icons.Rounded.LibraryBooks to Icons.Outlined.LibraryBooks),
            Triple(AppTab.READER, "Reader", Icons.Rounded.MenuBook to Icons.Outlined.MenuBook),
            Triple(AppTab.LEARN, "Learn", Icons.Rounded.School to Icons.Outlined.School),
            Triple(AppTab.WORDS, "Words", Icons.Rounded.Bookmark to Icons.Outlined.BookmarkBorder),
            Triple(AppTab.PRACTICE, "Practice", Icons.Rounded.School to Icons.Outlined.School),
        )
        navItems.forEach { (tab, label, icons) ->
            val selected = currentTab == tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) icons.first else icons.second,
                        contentDescription = label,
                    )
                },
                label = {
                    Text(
                        text = label,
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primary,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
            )
        }
    }
}
