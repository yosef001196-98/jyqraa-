package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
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
import com.example.data.local.SavedLineEntity
import com.example.data.local.SavedWordEntity
import com.example.domain.DailyReview
import com.example.ui.ReviewUiState
import com.example.ui.theme.EmeraldSuccess

/**
 * Learning mode. One place he opens to do the short review of the day, see what his dictionary
 * has collected, and understand how the three pieces fit together. Everything here reads from
 * the phone, so it works with no connection.
 */
@Composable
fun LearnScreen(
    words: List<SavedWordEntity>,
    lines: List<SavedLineEntity>,
    reviewState: ReviewUiState,
    onStartReview: () -> Unit,
    onRevealCard: () -> Unit,
    onAnswerCard: (Boolean) -> Unit,
    onCloseReview: () -> Unit,
    onPronounce: (String) -> Unit,
    onOpenDictionary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dueToday = remember(words) { DailyReview.dueWords(words, System.currentTimeMillis()) }
    val mastered = remember(words) { words.count { it.masteryLevel >= DailyReview.MASTERED_LEVEL } }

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
                text = "Learn",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.ExtraBold,
            )

            if (reviewState.active) {
                DailyReviewSession(
                    state = reviewState,
                    wordsLeftAfterSession = dueToday.size,
                    onReveal = onRevealCard,
                    onAnswer = onAnswerCard,
                    onPronounce = onPronounce,
                    onClose = onCloseReview,
                )
            } else {
                TodayReviewCard(
                    dueCount = dueToday.size,
                    totalWords = words.size,
                    mastered = mastered,
                    onStartReview = onStartReview,
                )

                DictionaryCard(
                    wordCount = words.size,
                    lineCount = lines.size,
                    onOpenDictionary = onOpenDictionary,
                )

                HowItWorksCard()
            }
        }
    }
}

@Composable
private fun TodayReviewCard(
    dueCount: Int,
    totalWords: Int,
    mastered: Int,
    onStartReview: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_review_card"),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.School, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Today's review",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = if (dueCount > 0) {
                            "$dueCount of your words are waiting"
                        } else if (totalWords == 0) {
                            "Your dictionary is still empty"
                        } else {
                            "Nothing due. You finished today's words."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (dueCount > 0) {
                Text(
                    text = "${minOf(dueCount, DailyReview.SESSION_SIZE)} at a time, with the Arabic and the sentence it came from.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = onStartReview,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("start_review_button"),
                ) {
                    Icon(Icons.Rounded.MenuBook, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Start review", fontWeight = FontWeight.ExtraBold)
                }
            }

            if (mastered > 0) {
                Text(
                    text = if (mastered == 1) "1 word mastered so far." else "$mastered words mastered so far.",
                    style = MaterialTheme.typography.labelMedium,
                    color = EmeraldSuccess,
                )
            }
        }
    }
}

@Composable
private fun DictionaryCard(
    wordCount: Int,
    lineCount: Int,
    onOpenDictionary: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Your dictionary",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "$wordCount ${if (wordCount == 1) "word" else "words"} · " +
                    "$lineCount ${if (lineCount == 1) "line" else "lines"}, saved on the phone.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onOpenDictionary,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_dictionary_button"),
            ) {
                Text("Open dictionary", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HowItWorksCard() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "How the learning works",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
            )
            HowItWorksRow(
                icon = Icons.Rounded.TouchApp,
                title = "Tap a word",
                body = "It is saved with its Arabic meaning and the sentence it came from.",
            )
            HowItWorksRow(
                icon = Icons.Rounded.MenuBook,
                title = "Long press a line",
                body = "The Arabic of the whole line is kept in your dictionary too.",
            )
            HowItWorksRow(
                icon = Icons.Rounded.School,
                title = "Every day",
                body = "A short review of five words, with the Arabic and the sentence it came from.",
            )
        }
    }
}

@Composable
private fun HowItWorksRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(text = title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One card at a time. The word first, so he tries to remember it, then the Arabic and the sentence
 * that gave it its meaning.
 */
@Composable
private fun DailyReviewSession(
    state: ReviewUiState,
    wordsLeftAfterSession: Int,
    onReveal: () -> Unit,
    onAnswer: (Boolean) -> Unit,
    onPronounce: (String) -> Unit,
    onClose: () -> Unit,
) {
    if (state.finished) {
        ReviewSummary(
            total = state.cards.size,
            remembered = state.remembered,
            remainingToday = wordsLeftAfterSession,
            onClose = onClose,
        )
        return
    }

    val card = state.cards.getOrNull(state.index) ?: return
    val total = state.cards.size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Today's review",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${state.index + 1} / $total",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("close_review_button"),
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Close review")
            }
        }

        LinearProgressIndicator(
            progress = { (state.index + if (state.revealed) 0.5f else 0f) / total.toFloat() },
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
            border = BorderStroke(2.dp, if (state.revealed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 300.dp)
                .testTag("review_card"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = card.word,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                )
                if (!card.phonetic.isNullOrBlank()) {
                    Text(
                        text = card.phonetic.orEmpty(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                FilledTonalButton(
                    onClick = { onPronounce(card.word) },
                    modifier = Modifier.height(46.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = "Pronounce word")
                    Spacer(Modifier.width(8.dp))
                    Text("Listen")
                }

                if (state.revealed) {
                    val arabic = card.arabicMeaning
                    if (!arabic.isNullOrBlank()) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                            Text(
                                text = arabic,
                                fontSize = 30.sp,
                                lineHeight = 42.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("review_arabic"),
                            )
                        }
                    }
                    if (!card.englishDefinition.isNullOrBlank()) {
                        Text(
                            text = card.englishDefinition.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    if (!card.contextSentence.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "The sentence it came from",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "“${card.contextSentence}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!card.chapterName.isNullOrBlank()) {
                                    Text(
                                        text = card.chapterName.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = onReveal,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("reveal_review_button"),
                    ) {
                        Text("Show meaning", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }

        if (state.revealed) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = { onAnswer(false) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("review_again_button"),
                ) {
                    Text("Still learning", fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { onAnswer(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("review_knew_button"),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("I knew it", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun ReviewSummary(
    total: Int,
    remembered: Int,
    remainingToday: Int,
    onClose: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("review_summary"),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = EmeraldSuccess,
                modifier = Modifier.size(56.dp),
            )
            Text(
                text = "Review done",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = "$remembered of $total remembered",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = if (remainingToday > 0) {
                    "$remainingToday more words are still waiting today."
                } else {
                    "That is everything for today. The next words come back tomorrow."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("finish_review_button"),
            ) {
                Text("Done", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
