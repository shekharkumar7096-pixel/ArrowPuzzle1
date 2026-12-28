package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwipeRightAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.GameRepository
import com.example.game.LevelCompletionSummary
import com.example.ui.components.ConfettiOverlay
import com.example.ui.components.GlossyButton
import com.example.ui.components.PuzzleMiniPreview
import com.example.ui.components.StarRatingRow
import com.example.ui.components.SunburstBackground
import com.example.ui.theme.LocalGameTheme

@Composable
fun DailyChallengeResultScreen(
    summary: LevelCompletionSummary,
    showRewardPopup: Boolean,
    onClaimRewardFromPopup: () -> Unit,
    onDismissRewardPopup: () -> Unit,
    onReopenRewardPopup: () -> Unit,
    onBonusAdOffer: () -> Unit,
    onReplay: () -> Unit,
    onShareAchievement: (LevelCompletionSummary) -> Unit,
    onHome: () -> Unit
) {
    val theme = LocalGameTheme.current
    val cardScale = remember { Animatable(0.72f) }
    val badgeScale = remember { Animatable(0.4f) }

    LaunchedEffect(summary.dailyChallengeNumber, summary.elapsedSeconds) {
        cardScale.snapTo(0.72f)
        badgeScale.snapTo(0.4f)
        badgeScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMedium
            )
        )
        cardScale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    val dateLabel = summary.dailyDateKey?.let { GameRepository.formatDisplayDate(it) } ?: "Today"
    val timeFormatted = GameRepository.formatDuration(summary.elapsedSeconds)

    SunburstBackground {
        ConfettiOverlay()

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .testTag("daily_result_screen"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFFFEB3B),
                    shadowElevation = 10.dp,
                    border = BorderStroke(3.dp, Color.White),
                    modifier = Modifier
                        .size(64.dp)
                        .scale(badgeScale.value)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color(0xFFB45309),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Congratulations!",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFF59D)
                    ),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Daily Challenge Completed",
                    style = MaterialTheme.typography.displayMedium.copy(
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "Challenge #${summary.dailyChallengeNumber} • $dateLabel • ${summary.initialLevel.difficulty.dailyDisplayName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.92f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Main Showcase Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scale(cardScale.value),
                    shape = RoundedCornerShape(30.dp),
                    color = theme.cardSurface,
                    shadowElevation = 18.dp,
                    border = BorderStroke(3.dp, Color.White.copy(alpha = 0.85f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StarRatingRow(
                            earnedStars = summary.stars,
                            starSize = 42.dp,
                            modifier = Modifier.testTag("daily_result_stars_row")
                        )

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = theme.boardSurface,
                            border = BorderStroke(2.dp, theme.cardBorder),
                            modifier = Modifier.size(136.dp)
                        ) {
                            PuzzleMiniPreview(
                                level = summary.initialLevel,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                            )
                        }

                        // Completion Time & Total Moves Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ResultStatTile(
                                label = "Time",
                                value = timeFormatted,
                                icon = Icons.Rounded.Timer,
                                iconTint = Color(0xFF2563EB),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_result_time_tile")
                            )
                            ResultStatTile(
                                label = "Total Moves",
                                value = "${summary.moves}",
                                icon = Icons.Rounded.SwipeRightAlt,
                                iconTint = Color(0xFF0891B2),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_result_moves_tile")
                            )
                            ResultStatTile(
                                label = "Coins Earned",
                                value = "+${summary.coinsEarned}",
                                icon = Icons.Rounded.MonetizationOn,
                                iconTint = Color(0xFFF59E0B),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_result_coins_tile")
                            )
                        }

                        // Current Streak & Best Streak Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ResultStatTile(
                                label = "Current Streak",
                                value = "${summary.currentStreak}d",
                                icon = Icons.Rounded.LocalFireDepartment,
                                iconTint = Color(0xFFFF6D00),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_result_current_streak")
                            )
                            ResultStatTile(
                                label = "Best Streak",
                                value = "${summary.bestStreak}d",
                                icon = Icons.Rounded.EmojiEvents,
                                iconTint = Color(0xFFEA580C),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("daily_result_best_streak")
                            )
                        }

                        if (summary.dailyRewardPendingClaim && !summary.dailyRewardClaimed) {
                            GlossyButton(
                                text = "Claim +50 Daily Coins",
                                icon = Icons.Rounded.MonetizationOn,
                                onClick = onReopenRewardPopup,
                                topColor = Color(0xFFFFEB3B),
                                bottomColor = Color(0xFFF59E0B),
                                bevelColor = Color(0xFFB45309),
                                textColor = Color(0xFF451A03),
                                height = 52.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "daily_result_reopen_claim_button"
                            )
                        } else if (summary.dailyRewardBlockedReason != null) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFFFEF3C7),
                                border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = summary.dailyRewardBlockedReason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF92400E),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Optional Rewarded Ad button for extra +50 Bonus Coins (never forced!)
                        if (!summary.bonusClaimed) {
                            GlossyButton(
                                text = "Watch Ad (+50 Bonus Coins)",
                                icon = Icons.Rounded.AutoAwesome,
                                onClick = onBonusAdOffer,
                                topColor = Color(0xFFFFD54F),
                                bottomColor = Color(0xFFF59E0B),
                                bevelColor = Color(0xFFB45309),
                                textColor = Color(0xFF451A03),
                                height = 50.dp,
                                modifier = Modifier.fillMaxWidth(),
                                testTag = "daily_result_bonus_ad_button"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Share Achievement + Replay Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GlossyButton(
                        text = "Share",
                        icon = Icons.Rounded.Share,
                        onClick = { onShareAchievement(summary) },
                        topColor = Color(0xFF34D399),
                        bottomColor = Color(0xFF059669),
                        bevelColor = Color(0xFF047857),
                        height = 54.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "daily_result_share_button"
                    )
                    GlossyButton(
                        text = "Replay",
                        icon = Icons.Rounded.Refresh,
                        onClick = onReplay,
                        topColor = Color(0xFF60A5FA),
                        bottomColor = Color(0xFF2563EB),
                        bevelColor = Color(0xFF1D4ED8),
                        height = 54.dp,
                        modifier = Modifier.weight(1f),
                        testTag = "daily_result_replay_button"
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                GlossyButton(
                    text = "Back to Home",
                    icon = Icons.Rounded.Home,
                    onClick = onHome,
                    topColor = Color(0xFFA78BFA),
                    bottomColor = Color(0xFF7C3AED),
                    bevelColor = Color(0xFF5B21B6),
                    height = 58.dp,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "daily_result_home_button"
                )
            }
        }
    }

    if (showRewardPopup && summary.dailyRewardPendingClaim && !summary.dailyRewardClaimed) {
        DailyRewardClaimPopup(
            summary = summary,
            onClaimReward = onClaimRewardFromPopup,
            onDismiss = onDismissRewardPopup
        )
    }
}

@Composable
private fun DailyRewardClaimPopup(
    summary: LevelCompletionSummary,
    onClaimReward: () -> Unit,
    onDismiss: () -> Unit
) {
    val theme = LocalGameTheme.current
    val milestoneBonus = summary.unlockedMilestones.sumOf { it.coins }
    val totalReward = GameRepository.DAILY_COMPLETION_REWARD_COINS + milestoneBonus

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 390.dp)
                    .testTag("daily_reward_popup"),
                shape = RoundedCornerShape(30.dp),
                color = theme.cardSurface,
                shadowElevation = 20.dp,
                border = BorderStroke(3.dp, Color(0xFFFFD54F))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .background(
                                Brush.radialGradient(listOf(Color(0xFFFFEB3B), Color(0xFFF59E0B))),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MonetizationOn,
                            contentDescription = stringResource(R.string.cd_coins),
                            tint = Color.White,
                            modifier = Modifier.size(46.dp)
                        )
                    }

                    Text(
                        text = "Daily Reward Unlocked!",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = theme.onCardText,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "You cleared Daily Challenge #${summary.dailyChallengeNumber}!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = theme.mutedCardText,
                        textAlign = TextAlign.Center
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFFF8E1),
                        border = BorderStroke(1.5.dp, Color(0xFFFFC107)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "+$totalReward Coins",
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color(0xFFB45309)
                            )
                            Text(
                                text = "+50 Daily Completion Reward",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFF92400E)
                            )
                            summary.unlockedMilestones.forEach { milestone ->
                                Text(
                                    text = "+${milestone.coins} (${milestone.days}-Day Streak Milestone!)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF15803D)
                                )
                            }
                        }
                    }

                    GlossyButton(
                        text = "Claim Reward",
                        icon = Icons.Rounded.MonetizationOn,
                        onClick = onClaimReward,
                        topColor = Color(0xFF4ADE80),
                        bottomColor = Color(0xFF16A34A),
                        bevelColor = Color(0xFF15803D),
                        height = 56.dp,
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "daily_claim_reward_button"
                    )

                    TextButton(onClick = onDismiss) {
                        Text("Later")
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    val theme = LocalGameTheme.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = theme.boardSurface,
        border = BorderStroke(1.5.dp, theme.cardBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.onCardText,
                    maxLines = 1
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = theme.mutedCardText,
                maxLines = 1
            )
        }
    }
}
