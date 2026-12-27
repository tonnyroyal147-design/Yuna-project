package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.ActiveGameState
import com.example.game.TriviaState
import com.example.game.TwentyQuestionsState
import com.example.game.WordChainState
import com.example.game.YunaGameType
import com.example.game.YunaMiniGames
import com.example.model.GameStats
import com.example.ui.theme.LocalYunaColors

/**
 * Tappable launcher cards shown in chat when the user says "open games".
 * Reuses existing MaterialTheme & LocalYunaColors palette without altering colours.
 */
@Composable
fun YunaGameLauncherCards(
    gameStats: GameStats = GameStats(),
    onLaunchGame: (YunaGameType) -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("games_launcher_cards")
    ) {
        GameLauncherCard(
            title = stringResource(R.string.game_trivia_title),
            subtitle = stringResource(R.string.game_trivia_sub),
            statBadge = if (gameStats.triviaBestScore > 0) {
                stringResource(R.string.game_best_badge, gameStats.triviaBestScore)
            } else null,
            icon = Icons.Rounded.Quiz,
            tint = extras.lavenderPill,
            tag = "game_card_trivia",
            onClick = { onLaunchGame(YunaGameType.TRIVIA) },
            modifier = Modifier.weight(1f)
        )
        GameLauncherCard(
            title = stringResource(R.string.game_word_chain_title),
            subtitle = stringResource(R.string.game_word_chain_sub),
            statBadge = if (gameStats.wordChainBest > 0) {
                stringResource(R.string.game_best_badge, gameStats.wordChainBest)
            } else null,
            icon = Icons.Rounded.Link,
            tint = extras.mintPill,
            tag = "game_card_word_chain",
            onClick = { onLaunchGame(YunaGameType.WORD_CHAIN) },
            modifier = Modifier.weight(1f)
        )
        GameLauncherCard(
            title = stringResource(R.string.game_20q_title),
            subtitle = stringResource(R.string.game_20q_sub),
            statBadge = when {
                gameStats.twentyQStreak > 1 -> stringResource(R.string.game_streak_badge, gameStats.twentyQStreak)
                gameStats.twentyQWins > 0 -> stringResource(R.string.game_wins_badge, gameStats.twentyQWins)
                else -> null
            },
            icon = Icons.AutoMirrored.Rounded.HelpOutline,
            tint = extras.pinkPill,
            tag = "game_card_twenty_questions",
            onClick = { onLaunchGame(YunaGameType.TWENTY_QUESTIONS) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GameLauncherCard(
    title: String,
    subtitle: String,
    statBadge: String?,
    icon: ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = tint.copy(alpha = 0.44f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.80f),
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = subtitle,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(6.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (statBadge != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                ) {
                    Text(
                        text = statBadge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.game_play),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
fun YunaActiveGamePanel(
    game: ActiveGameState,
    gameStats: GameStats = GameStats(),
    onAnswerTrivia: (Int) -> Unit,
    onNextTrivia: () -> Unit,
    onRestartGame: (YunaGameType) -> Unit,
    onSubmitWordChain: (String) -> Unit,
    onHintWordChain: () -> Unit,
    onAskTwentyQuestions: (String) -> Unit,
    onCloseGame: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (game) {
        is ActiveGameState.Trivia -> TriviaGameCard(
            state = game.state,
            bestScore = gameStats.triviaBestScore,
            winStreak = gameStats.triviaWinStreak,
            onAnswer = onAnswerTrivia,
            onNext = onNextTrivia,
            onRestart = { onRestartGame(YunaGameType.TRIVIA) },
            onClose = onCloseGame,
            modifier = modifier
        )
        is ActiveGameState.WordChain -> WordChainGameCard(
            state = game.state,
            bestChain = gameStats.wordChainBest,
            onSubmitWord = onSubmitWordChain,
            onHint = onHintWordChain,
            onRestart = { onRestartGame(YunaGameType.WORD_CHAIN) },
            onClose = onCloseGame,
            modifier = modifier
        )
        is ActiveGameState.TwentyQuestions -> TwentyQuestionsGameCard(
            state = game.state,
            wins = gameStats.twentyQWins,
            streak = gameStats.twentyQStreak,
            onAsk = onAskTwentyQuestions,
            onRestart = { onRestartGame(YunaGameType.TWENTY_QUESTIONS) },
            onClose = onCloseGame,
            modifier = modifier
        )
    }
}

@Composable
private fun TriviaGameCard(
    state: TriviaState,
    bestScore: Int,
    winStreak: Int,
    onAnswer: (Int) -> Unit,
    onNext: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYunaColors.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_game_trivia")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            GameHeader(
                title = stringResource(R.string.game_trivia_title),
                badge = if (state.finished) {
                    "${state.score}/${state.questions.size}"
                } else {
                    "Q${state.currentIndex + 1}/${state.questions.size} • Best $bestScore"
                },
                onClose = onClose
            )

            if (state.finished) {
                Text(
                    text = "All done! Score ${state.score}/${state.questions.size} • Best $bestScore • Streak $winStreak",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FilledTonalButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trivia_play_again_button")
                ) {
                    Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.game_play_again))
                }
            } else {
                val q = state.current
                if (q != null) {
                    Text(
                        text = q.prompt,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        q.options.forEachIndexed { idx, opt ->
                            val answered = state.selectedOption != null
                            val isChosen = state.selectedOption == idx
                            val isRight = idx == q.correctIndex
                            val bg = when {
                                answered && isRight -> extras.mintPill
                                answered && isChosen && !isRight -> MaterialTheme.colorScheme.errorContainer
                                else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = bg,
                                border = BorderStroke(
                                    width = if (answered && (isRight || isChosen)) 1.5.dp else 1.dp,
                                    color = if (answered && isRight) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !answered) { onAnswer(idx) }
                                    .testTag("trivia_option_$idx")
                            ) {
                                Text(
                                    text = opt,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                    if (state.selectedOption != null) {
                        Text(
                            text = q.funFact,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onNext,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("trivia_next_button")
                        ) {
                            Text(
                                if (state.currentIndex + 1 >= state.questions.size) "See score" else "Next question"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WordChainGameCard(
    state: WordChainState,
    bestChain: Int,
    onSubmitWord: (String) -> Unit,
    onHint: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by rememberSaveable { mutableStateOf("") }
    val extras = LocalYunaColors.current

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_game_word_chain")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            GameHeader(
                title = stringResource(R.string.game_word_chain_title),
                badge = "Chain ${state.chainCount} • Best $bestChain",
                onClose = onClose
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = extras.mintPill.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Current: ${state.currentWord.uppercase()}  →  start with '${state.requiredLetter.uppercaseChar()}'",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Text(
                text = state.feedback,
                style = MaterialTheme.typography.bodySmall,
                color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!state.gameOver) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Word with '${state.requiredLetter.uppercaseChar()}'…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (draft.isNotBlank()) {
                                onSubmitWord(draft)
                                draft = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("word_chain_input")
                    )
                    Button(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSubmitWord(draft)
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                        modifier = Modifier.testTag("word_chain_submit_button")
                    ) {
                        Text("Go")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onHint,
                        modifier = Modifier.testTag("word_chain_hint_button")
                    ) {
                        Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hint")
                    }
                    TextButton(onClick = onRestart) {
                        Icon(Icons.Rounded.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("word_chain_play_again_button")
                ) {
                    Text(stringResource(R.string.game_play_again))
                }
            }
        }
    }
}

@Composable
private fun TwentyQuestionsGameCard(
    state: TwentyQuestionsState,
    wins: Int,
    streak: Int,
    onAsk: (String) -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by rememberSaveable { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_game_twenty_questions")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            GameHeader(
                title = stringResource(R.string.game_20q_title),
                badge = if (wins > 0 || streak > 0) "${state.questionsLeft} left • W:$wins S:$streak" else "${state.questionsLeft} left",
                onClose = onClose
            )
            Text(
                text = state.statusText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (state.history.isNotEmpty()) {
                val last = state.history.takeLast(2)
                last.forEach { qa ->
                    Text(
                        text = "• ${qa.question} → ${qa.answer}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!state.finished) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    YunaMiniGames.quickTwentyQuestions.forEachIndexed { i, q ->
                        OutlinedButton(
                            onClick = { onAsk(q) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.testTag("twenty_q_chip_$i")
                        ) {
                            Text(q, maxLines = 1)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Ask yes/no or guess…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (draft.isNotBlank()) {
                                onAsk(draft)
                                draft = ""
                            }
                        }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("twenty_q_input")
                    )
                    Button(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onAsk(draft)
                                draft = ""
                            }
                        },
                        enabled = draft.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.testTag("twenty_q_ask_button")
                    ) {
                        Text("Ask")
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("twenty_q_play_again_button")
                ) {
                    Text(stringResource(R.string.game_play_again))
                }
            }
        }
    }
}

@Composable
private fun GameHeader(
    title: String,
    badge: String,
    onClose: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Spacer(Modifier.width(4.dp))
        IconButton(
            onClick = onClose,
            modifier = Modifier.testTag("close_active_game_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(R.string.cd_close),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
