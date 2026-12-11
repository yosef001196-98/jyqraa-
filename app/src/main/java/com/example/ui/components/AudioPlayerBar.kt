package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.player.PlayerPlaybackState
import com.example.ui.theme.LocalJyColors
import java.util.Locale

private val SPEED_OPTIONS = listOf(0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1.0f, 1.1f, 1.25f, 1.5f, 1.75f, 2.0f)

@Composable
fun AudioPlayerBar(
    playerState: PlayerPlaybackState,
    currentSentenceIndex: Int,
    totalSentences: Int,
    loopSentence: Boolean,
    shadowingPauseMs: Long,
    sleepTimerRemainingSec: Int?,
    isShadowingPausing: Boolean,
    showFollowAudio: Boolean = false,
    onFollowAudio: () -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBySeconds: (Int) -> Unit,
    onStepSentence: (Int) -> Unit,
    onToggleLoopSentence: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectShadowingPause: (Long) -> Unit,
    onSelectSleepTimer: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val jyColors = LocalJyColors.current
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableStateOf(0L) }

    val duration = playerState.durationMs.coerceAtLeast(0L)
    val displayPos = if (isDragging) sliderDragMs else playerState.currentPositionMs.coerceIn(0L, duration.coerceAtLeast(1L))

    val pulseTransition = rememberInfiniteTransition(label = "play_pulse")
    // Kept as a State and read inside graphicsLayer below, so the pulse animates on the draw
    // thread instead of recomposing the whole player bar sixty times a second.
    val pulseScale = pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse_scale",
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = jyColors.playerSurface,
        tonalElevation = 6.dp,
        shadowElevation = 10.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Signature 3dp Sky Blue top accent line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.secondary),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                // Seekbar + timestamps
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatMs(displayPos),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(42.dp),
                    )

                    Slider(
                        value = if (duration > 0L) displayPos.toFloat() / duration.toFloat() else 0f,
                        onValueChange = { frac ->
                            if (duration > 0L) {
                                isDragging = true
                                sliderDragMs = (frac * duration).toLong()
                            }
                        },
                        onValueChangeFinished = {
                            if (isDragging) {
                                onSeekTo(sliderDragMs)
                                isDragging = false
                            }
                        },
                        enabled = playerState.hasMedia && duration > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.secondary,
                            inactiveTrackColor = jyColors.borderSubtle,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp)
                            .testTag("audio_seek_slider"),
                    )

                    Text(
                        text = if (playerState.hasMedia) formatMs(duration) else "no audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Meta strip: Sentence X/Y + Shadowing/Timer badges
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when {
                            isShadowingPausing -> "Your turn to repeat aloud…"
                            currentSentenceIndex >= 0 && totalSentences > 0 ->
                                "Sentence ${currentSentenceIndex + 1} / $totalSentences"
                            totalSentences > 0 -> "$totalSentences sentences"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isShadowingPausing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isShadowingPausing) FontWeight.Bold else FontWeight.Medium,
                    )

                    if (sleepTimerRemainingSec != null || shadowingPauseMs > 0L) {
                        val badges = buildList {
                            if (shadowingPauseMs > 0L) add("Shadow ${shadowingPauseMs / 1000.0}s")
                            if (sleepTimerRemainingSec != null) add("Sleep ${formatSec(sleepTimerRemainingSec)}")
                        }.joinToString(" · ")
                        Text(
                            text = badges,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    // Jump back to the sentence being read. Lives in the player bar so it never
                    // covers the text of the sentence it is about, and stays the height of a chip
                    // so it cannot inflate the bar.
                    if (showFollowAudio) {
                        Surface(
                            onClick = onFollowAudio,
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .height(32.dp)
                                .testTag("follow_audio_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDownward,
                                    contentDescription = "Follow audio",
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Follow",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                // Main transport buttons row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    // Loop sentence button
                    IconButton(
                        onClick = onToggleLoopSentence,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (loopSentence) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface.copy(alpha = 0f))
                            .testTag("loop_sentence_button"),
                    ) {
                        Icon(
                            imageVector = if (loopSentence) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat current sentence",
                            tint = if (loopSentence) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    // Prev sentence
                    IconButton(
                        onClick = { onStepSentence(-1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("prev_sentence_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous sentence",
                        )
                    }

                    // -5s
                    IconButton(
                        onClick = { onSeekBySeconds(-5) },
                        enabled = playerState.hasMedia,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("rewind_5s_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay5,
                            contentDescription = "Back 5 seconds",
                        )
                    }

                    // Play / Pause signature button
                    Box(contentAlignment = Alignment.Center) {
                        if (playerState.isPlaying && playerState.hasMedia) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .graphicsLayer {
                                        val s = pulseScale.value
                                        scaleX = s
                                        scaleY = s
                                    }
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            )
                        }
                        Surface(
                            onClick = onTogglePlayPause,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(56.dp)
                                .testTag("play_pause_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                    }

                    // +5s
                    IconButton(
                        onClick = { onSeekBySeconds(5) },
                        enabled = playerState.hasMedia,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("forward_5s_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward5,
                            contentDescription = "Forward 5 seconds",
                        )
                    }

                    // Next sentence
                    IconButton(
                        onClick = { onStepSentence(1) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("next_sentence_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next sentence",
                        )
                    }

                    // Speed + Tools cluster
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            Surface(
                                onClick = { showSpeedMenu = true },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier.testTag("speed_selector_button"),
                            ) {
                                Text(
                                    text = formatSpeed(playerState.playbackSpeed),
                                    style = MaterialTheme.typography.labelLarge,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = { showSpeedMenu = false },
                            ) {
                                SPEED_OPTIONS.forEach { spd ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = formatSpeed(spd),
                                                fontWeight = if (spd == playerState.playbackSpeed) FontWeight.ExtraBold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            onSelectSpeed(spd)
                                            showSpeedMenu = false
                                        },
                                    )
                                }
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showToolsMenu = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_tools_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Shadowing and sleep timer options",
                                )
                            }
                            DropdownMenu(
                                expanded = showToolsMenu,
                                onDismissRequest = { showToolsMenu = false },
                            ) {
                                Text(
                                    text = "Shadowing Pause (after sentence)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                                listOf(0L to "Off", 1500L to "1.5 seconds", 3000L to "3 seconds").forEach { (ms, label) ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (shadowingPauseMs == ms) "✓ $label" else label,
                                                fontWeight = if (shadowingPauseMs == ms) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            onSelectShadowingPause(ms)
                                            showToolsMenu = false
                                        },
                                    )
                                }
                                HorizontalDivider()
                                Text(
                                    text = "Sleep Timer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                                listOf(null to "Off", 10 to "10 minutes", 15 to "15 minutes", 30 to "30 minutes").forEach { (mins, label) ->
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(Icons.Rounded.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                                        },
                                        text = { Text(label) },
                                        onClick = {
                                            onSelectSleepTimer(mins)
                                            showToolsMenu = false
                                        },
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

private fun formatSpeed(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}x" else "${speed}x"
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatSec(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return String.format(Locale.US, "%d:%02d", m, s)
}
