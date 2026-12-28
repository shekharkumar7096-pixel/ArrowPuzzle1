package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GameRepository
import com.example.game.DifficultyTier
import com.example.ui.components.CoinBadge
import com.example.ui.components.GlossyButton
import com.example.ui.components.HomeBannerAd
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGameTheme
import com.example.viewmodel.AppUiState

@Composable
fun HomeScreen(
    appState: AppUiState,
    bannerAdUnitId: String = "",
    onPlayNextLevel: () -> Unit,
    onOpenLevels: () -> Unit,
    onOpenDailyChallenge: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRewards: () -> Unit,
    onToggleSound: () -> Unit
) {
    val theme = LocalGameTheme.current
    val strings = LocalAppStrings.current
    val nextLevel = appState.preferences.highestUnlockedLevel
    val milestoneSpan = 50
    val nextMilestoneTarget = ((appState.completedLevelsCount / milestoneSpan) + 1) * milestoneSpan
    val progressRatio = ((appState.completedLevelsCount % milestoneSpan).toFloat() / milestoneSpan).coerceIn(0f, 1f)
    val hasUnclaimedReward = appState.isDailyRewardAvailableToday ||
        appState.milestones.any { it.isReadyToClaim } ||
        appState.streakMilestones.any { it.isReadyToClaim }

    val infiniteTransition = rememberInfiniteTransition(label = "home_float")
    val floatOffset by infiniteTransition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logo_float"
    )

    val homeBg = if (theme.isDark) theme.bgBottom else Color(0xFFFDFEFF)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(homeBg)
            .safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Bar: Coins, Sound Toggle, Settings
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CoinBadge(
                        coins = appState.preferences.coins,
                        onClick = onOpenRewards,
                        testTag = "home_coin_badge"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        HomeIconPill(
                            icon = if (appState.preferences.soundEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            onClick = onToggleSound,
                            testTag = "home_sound_toggle"
                        )
                        HomeIconPill(
                            icon = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            onClick = onOpenSettings,
                            testTag = "home_settings_button"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Official Game Logo (preserving original colors, proportions & design with no text)
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .offset(y = floatOffset.dp)
                        .shadow(10.dp, RoundedCornerShape(28.dp))
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.White)
                        .testTag("home_app_logo"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.arrow_puzzle_logo),
                        contentDescription = stringResource(R.string.cd_arrow_logo),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                val nextDifficulty = DifficultyTier.forLevel(nextLevel)
                Text(
                    text = "${strings.levelLabel} $nextLevel • ${nextDifficulty.displayName}",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp
                    ),
                    color = theme.primaryAccent,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                // Primary Royal-Blue Play Pill CTA Button
                GlossyButton(
                    text = strings.play,
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onPlayNextLevel,
                    topColor = Color(0xFF667FFF),
                    bottomColor = Color(0xFF4F6BF6),
                    bevelColor = Color(0xFF344EDB),
                    height = 64.dp,
                    modifier = Modifier.fillMaxWidth(0.88f),
                    testTag = "home_play_button"
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Player Progress Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = theme.cardSurface,
                    shadowElevation = 5.dp,
                    border = BorderStroke(1.5.dp, theme.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cleared: ${appState.completedLevelsCount} • Highest: Lv.$nextLevel",
                                style = MaterialTheme.typography.titleMedium,
                                color = theme.onCardText
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = stringResource(R.string.cd_star_earned),
                                    tint = Color(0xFFFFB300),
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${appState.totalStars}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = theme.onCardText
                                )
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progressRatio.coerceAtLeast(0.02f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(50)),
                            color = theme.primaryAccent,
                            trackColor = theme.cardBorder
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Theme: ${theme.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = theme.mutedCardText
                            )
                            Text(
                                text = "🔥 ${appState.dailyStreak}d ${strings.streak}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFEA580C)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Featured Daily Challenge Card with Badge, Challenge #, Difficulty, Streak, Reward Preview & Progress
                DailyChallengeHomeCard(
                    appState = appState,
                    dailyLabel = strings.dailyChallenge,
                    onClick = onOpenDailyChallenge,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Secondary 3-Tile Feature Row (Levels, Themes, Rewards)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HomeMenuTile(
                        title = strings.levels,
                        subtitle = "∞ Endless",
                        icon = Icons.Rounded.GridView,
                        topColor = Color(0xFF38BDF8),
                        bottomColor = Color(0xFF0284C7),
                        onClick = onOpenLevels,
                        modifier = Modifier.weight(1f),
                        testTag = "home_levels_button"
                    )
                    HomeMenuTile(
                        title = strings.themes,
                        subtitle = "${appState.preferences.unlockedThemeIds.size}/7",
                        icon = Icons.Rounded.Palette,
                        topColor = Color(0xFFC084FC),
                        bottomColor = Color(0xFF7E22CE),
                        onClick = onOpenThemes,
                        modifier = Modifier.weight(1f),
                        testTag = "home_themes_button"
                    )
                    HomeMenuTile(
                        title = strings.rewards,
                        subtitle = if (hasUnclaimedReward) "Claim!" else "Bonus",
                        icon = Icons.Rounded.CardGiftcard,
                        topColor = Color(0xFFFF708D),
                        bottomColor = Color(0xFFE11D48),
                        showBadge = hasUnclaimedReward,
                        onClick = onOpenRewards,
                        modifier = Modifier.weight(1f),
                        testTag = "home_rewards_button"
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }

            if (bannerAdUnitId.isNotBlank()) {
                HomeBannerAd(
                    adUnitId = bannerAdUnitId,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DailyChallengeHomeCard(
    appState: AppUiState,
    dailyLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDone = appState.isTodayDailyChallengeDone
    val isRewardClaimed = appState.isTodayDailyRewardClaimed
    val difficultyColor = when (appState.todayDailyDifficulty) {
        DifficultyTier.EASY -> Color(0xFF16A34A)
        DifficultyTier.MEDIUM -> Color(0xFF0284C7)
        DifficultyTier.HARD,
        DifficultyTier.VERY_HARD -> Color(0xFFDC2626)
        DifficultyTier.EXPERT,
        DifficultyTier.MASTER,
        DifficultyTier.EXTREME,
        DifficultyTier.INSANE,
        DifficultyTier.ADVANCED_EXTREME -> Color(0xFF7C3AED)
    }
    val nextMilestone = GameRepository.STREAK_MILESTONES.firstOrNull { appState.dailyStreak < it.days }
    val streakProgress = if (nextMilestone != null) {
        (appState.dailyStreak.toFloat() / nextMilestone.days).coerceIn(0f, 1f)
    } else {
        1f
    }
    val topGradient = if (isDone) Color(0xFF34D399) else Color(0xFFFFB74D)
    val bottomGradient = if (isDone) Color(0xFF059669) else Color(0xFFEA580C)

    Box(modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 8.dp,
            border = BorderStroke(2.dp, Color.White.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("home_daily_button")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(topGradient, bottomGradient)))
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color.White.copy(alpha = 0.22f),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = stringResource(R.string.cd_daily_calendar),
                                        tint = Color.White,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = dailyLabel,
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 19.sp
                                        ),
                                        color = Color.White,
                                        maxLines = 1
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isDone) Color(0xFFDCFCE7) else Color(0xFFFFF8E1),
                                        modifier = Modifier.testTag("home_daily_badge")
                                    ) {
                                        Text(
                                            text = when {
                                                !isDone -> "TODAY"
                                                !isRewardClaimed -> "CLAIM +50"
                                                else -> "DONE ✓"
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                            color = if (isDone) Color(0xFF15803D) else Color(0xFFB45309),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Challenge #${appState.todayChallengeNumber} • ${GameRepository.formatDisplayDate(appState.currentDateKey)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1
                                )
                            }
                        }

                        // Difficulty Badge
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = difficultyColor,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag("home_daily_difficulty_badge")
                        ) {
                            Text(
                                text = appState.todayDailyDifficulty.dailyDisplayName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    // Streak + Reward Preview Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.16f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LocalFireDepartment,
                                    contentDescription = stringResource(R.string.cd_streak_fire),
                                    tint = Color(0xFFFFEB3B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${appState.dailyStreak}d Streak (Best ${appState.bestDailyStreak}d)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.16f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Icon(
                                    imageVector = if (isRewardClaimed) Icons.Rounded.CheckCircle else Icons.Rounded.MonetizationOn,
                                    contentDescription = null,
                                    tint = Color(0xFFFFEB3B),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isRewardClaimed) "50 Coins Claimed" else "+50 Coins",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Daily & Streak Progress Indicator
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(
                            progress = { if (isDone) 1f else streakProgress.coerceAtLeast(0.08f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = Color(0xFFFFF59D),
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isDone) "Today: 1/1 Cleared" else "Today: 0/1 • Tap to Play",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.92f)
                            )
                            if (nextMilestone != null) {
                                Text(
                                    text = "Next Milestone: ${appState.dailyStreak}/${nextMilestone.days}d (+${nextMilestone.coins})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.92f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    val theme = LocalGameTheme.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = theme.cardSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.5.dp, theme.cardBorder),
        modifier = Modifier
            .testTag(testTag)
            .size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = theme.primaryAccent,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

@Composable
private fun HomeMenuTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    topColor: Color,
    bottomColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showBadge: Boolean = false,
    testTag: String
) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = shape,
            shadowElevation = 6.dp,
            border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp)
                .testTag(testTag)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                    .padding(14.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Column {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (showBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFFEA00))
                    .border(2.dp, Color.White, CircleShape)
            )
        }
    }
}
