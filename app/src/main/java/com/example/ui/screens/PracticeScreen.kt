package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.SavedWordEntity
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldSuccess

private enum class PracticeMode { FLASHCARDS, QUIZ }

@Composable
fun PracticeScreen(
    words: List<SavedWordEntity>,
    onPronounce: (String) -> Unit,
    onUpdateMastery: (String, Int) -> Unit,
    onGoToLibrary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var mode by remember { mutableStateOf(PracticeMode.FLASHCARDS) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Practice",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == PracticeMode.FLASHCARDS,
                    onClick = { mode = PracticeMode.FLASHCARDS },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("mode_flashcards_button"),
                ) {
                    Text("Flashcards")
                }
                SegmentedButton(
                    selected = mode == PracticeMode.QUIZ,
                    onClick = { mode = PracticeMode.QUIZ },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("mode_quiz_button"),
                ) {
                    Text("Listening Quiz")
                }
            }

            if (words.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.School,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(56.dp),
                        )
                        Text(
                            text = "Build your word deck first",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Tap words inside any story and save them to unlock spaced flashcards and listening quizzes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onGoToLibrary,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp),
                        ) {
                            Text("Open Library", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            } else {
                when (mode) {
                    PracticeMode.FLASHCARDS -> FlashcardPracticeView(
                        words = words,
                        onPronounce = onPronounce,
                        onUpdateMastery = onUpdateMastery,
                    )
                    PracticeMode.QUIZ -> QuizPracticeView(
                        words = words,
                        onPronounce = onPronounce,
                    )
                }
            }
        }
    }
}

@Composable
private fun FlashcardPracticeView(
    words: List<SavedWordEntity>,
    onPronounce: (String) -> Unit,
    onUpdateMastery: (String, Int) -> Unit,
) {
    val orderedDeck = remember(words) {
        words.sortedBy { it.masteryLevel }
    }
    var cardIndex by remember(orderedDeck.size) { mutableIntStateOf(0) }
    var isFlipped by remember { mutableStateOf(false) }

    val safeIdx = cardIndex.coerceIn(0, (orderedDeck.size - 1).coerceAtLeast(0))
    val current = orderedDeck[safeIdx]

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Card ${safeIdx + 1} of ${orderedDeck.size}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = when (current.masteryLevel) {
                    2 -> "Mastered"
                    1 -> "Familiar"
                    else -> "Learning"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (current.masteryLevel >= 2) EmeraldSuccess else MaterialTheme.colorScheme.primary,
            )
        }

        LinearProgressIndicator(
            progress = { (safeIdx + 1).toFloat() / orderedDeck.size.toFloat() },
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.outline,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(6.dp)),
        )

        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(2.dp, if (isFlipped) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 260.dp)
                .clickable { isFlipped = !isFlipped }
                .testTag("flashcard_surface"),
        ) {
            AnimatedContent(
                targetState = isFlipped,
                label = "flashcard_flip",
            ) { flipped ->
                if (!flipped) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = current.word,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                        )
                        if (!current.phonetic.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = current.phonetic,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        FilledTonalButton(
                            onClick = { onPronounce(current.word) },
                            modifier = Modifier.height(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Pronounce word")
                            Spacer(Modifier.width(8.dp))
                            Text("Listen")
                        }
                        if (!current.contextSentence.isNullOrBlank()) {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "“${current.contextSentence}”",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Flip,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Tap card to reveal meaning",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = current.word,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        if (!current.arabicMeaning.isNullOrBlank()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                                Text(
                                    text = current.arabicMeaning,
                                    fontSize = 30.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        if (!current.englishDefinition.isNullOrBlank()) {
                            Text(
                                text = current.englishDefinition,
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                        if (current.arabicMeaning.isNullOrBlank() && current.englishDefinition.isNullOrBlank()) {
                            Text(
                                text = current.contextSentence ?: "No saved definition yet.",
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedButton(
                onClick = {
                    onUpdateMastery(current.word, 0)
                    isFlipped = false
                    cardIndex = (safeIdx + 1) % orderedDeck.size
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("flashcard_needs_practice_button"),
            ) {
                Text("Still learning", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = {
                    onUpdateMastery(current.word, (current.masteryLevel + 1).coerceAtMost(2))
                    isFlipped = false
                    cardIndex = (safeIdx + 1) % orderedDeck.size
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("flashcard_got_it_button"),
            ) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Got it!", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun QuizPracticeView(
    words: List<SavedWordEntity>,
    onPronounce: (String) -> Unit,
) {
    val quizWords = remember(words) {
        words.filter { !it.arabicMeaning.isNullOrBlank() || !it.englishDefinition.isNullOrBlank() }
    }
    if (quizWords.size < 4) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Save at least 4 words with meanings to start a 4-choice listening quiz (currently ${quizWords.size} ready).",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp),
            )
        }
        return
    }

    var questionRound by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var answeredCount by remember { mutableIntStateOf(0) }
    var selectedAnswer by remember { mutableStateOf<String?>(null) }

    val question = remember(questionRound, quizWords) {
        val shuffled = quizWords.shuffled()
        val target = shuffled.first()
        val distractors = shuffled.drop(1).take(3)
        val options = (listOf(target) + distractors).shuffled()
        Triple(target, options, target.word)
    }

    val targetWord = question.first
    val options = question.second

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Score: $score / $answeredCount",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                )
                IconButton(onClick = {
                    score = 0
                    answeredCount = 0
                    selectedAnswer = null
                    questionRound++
                }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset quiz")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "What does this word mean?",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = targetWord.word,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Surface(
                    onClick = { onPronounce(targetWord.word) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Pronounce question word")
                    }
                }
            }

            options.forEach { option ->
                val label = option.arabicMeaning?.takeIf { it.isNotBlank() }
                    ?: option.englishDefinition.orEmpty()
                val isCorrect = option.word == targetWord.word
                val isSelected = selectedAnswer == option.word

                val bgColor = when {
                    selectedAnswer == null -> MaterialTheme.colorScheme.background
                    isCorrect -> EmeraldSuccess.copy(alpha = 0.22f)
                    isSelected -> DangerRed.copy(alpha = 0.22f)
                    else -> MaterialTheme.colorScheme.background
                }

                Surface(
                    onClick = {
                        if (selectedAnswer == null) {
                            selectedAnswer = option.word
                            answeredCount++
                            if (isCorrect) score++
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    color = bgColor,
                    border = if (selectedAnswer != null && isCorrect) {
                        BorderStroke(2.dp, EmeraldSuccess)
                    } else if (isSelected) {
                        BorderStroke(2.dp, DangerRed)
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }

            if (selectedAnswer != null) {
                Button(
                    onClick = {
                        selectedAnswer = null
                        questionRound++
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Next word", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}
