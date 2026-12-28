package com.example.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.GameRepository
import com.example.data.StreakMilestoneDefinition
import com.example.game.DifficultyTier
import com.example.game.LevelGenerator
import com.example.ui.components.CoinBadge
import com.example.ui.components.GlossyButton
import com.example.ui.components.SunburstBackground
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.LocalGameTheme
import com.example.viewmodel.AppUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun DailyChallengeScreen(
    appState: AppUiState,
    onBack: () -> Unit,
    onPlayDaily: (String) -> Unit,
    onClaimDailyReward: (String) -> Unit,
    onClaimStreakMilestone: (StreakMilestoneDefinition) -> Unit
) {
    val theme = LocalGameTheme.current
    val strings = LocalAppStrings.current
    val todayKey = appState.currentDateKey

    val todayCal = remember(todayKey) {
        val parts = todayKey.split("-")
        Calendar.getInstance().apply {
            if (parts.size == 3) {
                set(
                    parts[0].toIntOrNull() ?: get(Calendar.YEAR),
                    (parts[1].toIntOrNull()?.minus(1)) ?: get(Calendar.MONTH),
                    parts[2].toIntOrNull() ?: get(Calendar.DAY_OF_MONTH)
                )
            }
        }
    }
    var displayYear by remember(todayKey) { mutableIntStateOf(todayCal.get(Calendar.YEAR)) }
    var displayMonth by remember(todayKey) { mutableIntStateOf(todayCal.get(Calendar.MONTH)) }
    var selectedDateKey by remember(todayKey) { mutableStateOf(todayKey) }

    val monthCalendar = remember(displayYear, displayMonth) {
        Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthTitle = remember(displayYear, displayMonth) {
        SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(monthCalendar.time)
    }
    val daysInMonth = monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeekOffset = monthCalendar.get(Calendar.DAY_OF_WEEK) - 1 // Sunday = 0

    val selectedCompletion = appState.dailyCompletions[selectedDateKey]
    val selectedChallengeNumber = remember(selectedDateKey) {
        LevelGenerator.dailyChallengeNumber(selectedDateKey)
    }
    val selectedDifficulty = remember(selectedDateKey) {
        LevelGenerator.dailyDifficultyForDate(selectedDateKey)
    }
    val selectedPreviewSpec = remember(selectedDateKey) {
        LevelGenerator.generateDailyLevel(selectedDateKey)
    }
    val completedThisMonth = remember(displayYear, displayMonth, appState.dailyCompletions) {
        (1..daysInMonth).count { day ->
            appState.dailyCompletions.containsKey(GameRepository.formatDateKey(displayYear, displayMonth, day))
        }
    }

    SunburstBackground(animateRays = false) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .testTag("daily_challenge_screen"),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .animateContentSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        onClick = onBack,
                        shape = CircleShape,
                        color = theme.cardSurface,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("daily_back_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back),
                                tint = theme.primaryAccent
                            )
                        }
                    }

                    Text(
                        text = strings.dailyChallenge,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.onBackgroundText
                    )

                    CoinBadge(
                        coins = appState.preferences.coins,
                        testTag = "daily_coin_badge"
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Anti-cheat clock rollback alert if detected
                if (appState.isClockTampered) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("daily_clock_tamper_banner"),
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.5.dp, Color(0xFFEF4444))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = Color(0xFFDC2626),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "Date rollback detected. Enable automatic date & time to claim today's Daily Challenge reward.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF991B1B)
                            )
                        }
                    }
                }

                // Today's Daily Challenge Hero Card
                TodayChallengeHeroCard(
                    todayKey = todayKey,
                    challengeNumber = appState.todayChallengeNumber,
                    difficulty = appState.todayDailyDifficulty,
                    isTodayDone = appState.isTodayDailyChallengeDone,
                    isRewardClaimed = appState.isTodayDailyRewardClaimed,
                    isClockTampered = appState.isClockTampered,
                    onPlayToday = { onPlayDaily(todayKey) },
                    onClaimTodayReward = { onClaimDailyReward(todayKey) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Current Streak & Best Streak Summary Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("daily_current_streak_card"),
                        shape = RoundedCornerShape(22.dp),
                        color = theme.cardSurface,
                        shadowElevation = 6.dp,
                        border = BorderStroke(2.dp, theme.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = stringResource(R.string.cd_streak_fire),
                                tint = Color(0xFFFF6D00),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${appState.dailyStreak} Days",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = theme.onCardText
                                )
                                Text(
                                    text = "Current ${strings.streak}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.mutedCardText
                                )
                            }
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("daily_best_streak_card"),
                        shape = RoundedCornerShape(22.dp),
                        color = theme.cardSurface,
                        shadowElevation = 6.dp,
                        border = BorderStroke(2.dp, theme.cardBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "${appState.bestDailyStreak} Days",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = theme.onCardText
                                )
                                Text(
                                    text = "Best ${strings.streak}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.mutedCardText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Weekly Progressive Difficulty Schedule Strip
                WeeklyDifficultyStrip(activeDateKey = todayKey)

                Spacer(modifier = Modifier.height(12.dp))

                // Streak Milestone Rewards Card (3d=100, 7d=250, 14d=500, 30d=1000)
                StreakMilestonesCard(
                    milestones = appState.streakMilestones,
                    currentStreak = appState.dailyStreak,
                    bestStreak = appState.bestDailyStreak,
                    onClaimMilestone = onClaimStreakMilestone
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Interactive Monthly Calendar Archive Card
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(26.dp),
                    color = theme.cardSurface,
                    shadowElevation = 10.dp,
                    border = BorderStroke(2.dp, theme.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        // Month Navigation Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    if (displayMonth == 0) {
                                        displayMonth = 11
                                        displayYear--
                                    } else {
                                        displayMonth--
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronLeft,
                                    contentDescription = "Previous month",
                                    tint = theme.primaryAccent
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = monthTitle,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = theme.onCardText
                                )
                                Text(
                                    text = "$completedThisMonth / $daysInMonth Cleared",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.mutedCardText
                                )
                            }

                            val isCurrentMonthOrFuture =
                                displayYear > todayCal.get(Calendar.YEAR) ||
                                    (displayYear == todayCal.get(Calendar.YEAR) && displayMonth >= todayCal.get(Calendar.MONTH))

                            IconButton(
                                enabled = !isCurrentMonthOrFuture,
                                onClick = {
                                    if (displayMonth == 11) {
                                        displayMonth = 0
                                        displayYear++
                                    } else {
                                        displayMonth++
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = "Next month",
                                    tint = if (isCurrentMonthOrFuture) theme.mutedCardText.copy(alpha = 0.3f) else theme.primaryAccent
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val weekDays = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                        Row(modifier = Modifier.fillMaxWidth()) {
                            weekDays.forEach { day ->
                                Text(
                                    text = day,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.mutedCardText,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        val totalCells = firstDayOfWeekOffset + daysInMonth
                        val rowCount = (totalCells + 6) / 7
                        for (r in 0 until rowCount) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (c in 0 until 7) {
                                    val cellIdx = r * 7 + c
                                    val dayNum = cellIdx - firstDayOfWeekOffset + 1
                                    if (dayNum !in 1..daysInMonth) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    } else {
                                        val key = GameRepository.formatDateKey(displayYear, displayMonth, dayNum)
                                        val isFuture = key > todayKey
                                        val isToday = key == todayKey
                                        val isSelected = key == selectedDateKey
                                        val isDone = appState.dailyCompletions.containsKey(key)

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .aspectRatio(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        isSelected -> theme.primaryAccent
                                                        isDone -> Color(0xFFDCFCE7)
                                                        isToday -> Color(0xFFE0F2FE)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .border(
                                                    width = if (isToday && !isSelected) 2.dp else 0.dp,
                                                    color = if (isToday && !isSelected) theme.primaryAccent else Color.Transparent,
                                                    shape = RoundedCornerShape(12.dp)
                                                )
                                                .clickable(enabled = !isFuture) {
                                                    selectedDateKey = key
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text(
                                                    text = "$dayNum",
                                                    style = MaterialTheme.typography.bodyMedium.copy(
                                                        fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium,
                                                        fontSize = 13.sp
                                                    ),
                                                    color = when {
                                                        isSelected -> Color.White
                                                        isFuture -> theme.mutedCardText.copy(alpha = 0.35f)
                                                        isDone -> Color(0xFF15803D)
                                                        else -> theme.onCardText
                                                    }
                                                )
                                                if (isDone) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Star,
                                                        contentDescription = null,
                                                        tint = if (isSelected) Color(0xFFFFEA00) else Color(0xFFF59E0B),
                                                        modifier = Modifier.size(12.dp)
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

                Spacer(modifier = Modifier.height(14.dp))

                // Selected Day Puzzle Detail + Play/Replay CTA
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    color = theme.cardSurface,
                    shadowElevation = 6.dp,
                    border = BorderStroke(2.dp, theme.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedDateKey == todayKey) {
                                        "Today • Challenge #$selectedChallengeNumber"
                                    } else {
                                        "Archive • Challenge #$selectedChallengeNumber"
                                    },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = theme.onCardText
                                )
                                Text(
                                    text = "${GameRepository.formatDisplayDate(selectedDateKey)} • ${selectedPreviewSpec.rows}×${selectedPreviewSpec.cols} Grid • ${selectedPreviewSpec.arrows.size} Arrows",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = theme.mutedCardText
                                )
                            }

                            DifficultyPill(difficulty = selectedDifficulty)
                        }

                        if (selectedCompletion != null) {
                            val timeText = if (selectedCompletion.bestTimeSeconds > 0) {
                                " • Best ${GameRepository.formatDuration(selectedCompletion.bestTimeSeconds.toLong())}"
                            } else {
                                ""
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Completed",
                                    tint = Color(0xFF16A34A),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Cleared • ${selectedCompletion.stars}★ • ${selectedCompletion.moves} moves$timeText",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF15803D)
                                )
                            }
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = theme.primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (selectedDateKey == todayKey) {
                                        "Clear every arrow in order to earn +50 Coins & grow your streak!"
                                    } else {
                                        "Practice this past puzzle anytime (Daily coins apply to today's puzzle)."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = theme.mutedCardText
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                GlossyButton(
                    text = when {
                        selectedCompletion != null -> "Replay Challenge #$selectedChallengeNumber"
                        selectedDateKey == todayKey -> "Start Today's Challenge"
                        else -> "Play Archive #$selectedChallengeNumber"
                    },
                    icon = Icons.Rounded.PlayArrow,
                    onClick = { onPlayDaily(selectedDateKey) },
                    topColor = Color(0xFFFFB74D),
                    bottomColor = Color(0xFFF57C00),
                    bevelColor = Color(0xFFC25E00),
                    height = 64.dp,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "daily_play_button"
                )

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TodayChallengeHeroCard(
    todayKey: String,
    challengeNumber: Int,
    difficulty: DifficultyTier,
    isTodayDone: Boolean,
    isRewardClaimed: Boolean,
    isClockTampered: Boolean,
    onPlayToday: () -> Unit,
    onClaimTodayReward: () -> Unit
) {
    val topColor = if (isTodayDone) Color(0xFF10B981) else Color(0xFFFF9800)
    val bottomColor = if (isTodayDone) Color(0xFF047857) else Color(0xFFEA580C)

    Surface(
        shape = RoundedCornerShape(26.dp),
        shadowElevation = 10.dp,
        border = BorderStroke(2.dp, Color.White.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(topColor, bottomColor)))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White.copy(alpha = 0.22f),
                        modifier = Modifier.size(48.dp)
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
                        Text(
                            text = "Challenge #$challengeNumber",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp
                            ),
                            color = Color.White
                        )
                        Text(
                            text = GameRepository.formatDisplayDate(todayKey),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.92f)
                        )
                    }
                }
                DifficultyPill(difficulty = difficulty)
            }

            // Reward & Status Chips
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
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (isRewardClaimed) Icons.Rounded.CheckCircle else Icons.Rounded.MonetizationOn,
                            contentDescription = null,
                            tint = Color(0xFFFFEB3B),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when {
                                isRewardClaimed -> "+50 Coins Claimed ✓"
                                isTodayDone -> "+50 Coins Ready to Claim!"
                                else -> "First Clear Reward: +50 Coins"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }

                Text(
                    text = if (isTodayDone) "1/1 Solved" else "0/1 Solved",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFFFF59D)
                )
            }

            LinearProgressIndicator(
                progress = { if (isTodayDone) 1f else 0.08f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(50)),
                color = Color(0xFFFFF59D),
                trackColor = Color.White.copy(alpha = 0.25f)
            )

            if (isTodayDone && !isRewardClaimed && !isClockTampered) {
                GlossyButton(
                    text = "Claim +50 Coins",
                    icon = Icons.Rounded.MonetizationOn,
                    onClick = onClaimTodayReward,
                    topColor = Color(0xFFFFEB3B),
                    bottomColor = Color(0xFFF59E0B),
                    bevelColor = Color(0xFFB45309),
                    textColor = Color(0xFF451A03),
                    height = 50.dp,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "daily_screen_claim_button"
                )
            } else if (!isTodayDone) {
                GlossyButton(
                    text = "Play Challenge #$challengeNumber",
                    icon = Icons.Rounded.PlayArrow,
                    onClick = onPlayToday,
                    topColor = Color(0xFF4ADE80),
                    bottomColor = Color(0xFF16A34A),
                    bevelColor = Color(0xFF15803D),
                    height = 50.dp,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "daily_hero_play_button"
                )
            }
        }
    }
}

@Composable
private fun WeeklyDifficultyStrip(activeDateKey: String) {
    val theme = LocalGameTheme.current
    val activeDayName = remember(activeDateKey) { LevelGenerator.dailyDayOfWeekName(activeDateKey) }
    val schedule = listOf(
        Triple("Mon", "Easy", Color(0xFF16A34A)),
        Triple("Tue", "Easy", Color(0xFF16A34A)),
        Triple("Wed", "Med", Color(0xFF0284C7)),
        Triple("Thu", "Med", Color(0xFF0284C7)),
        Triple("Fri", "Hard", Color(0xFFDC2626)),
        Triple("Sat", "Hard", Color(0xFFDC2626)),
        Triple("Sun", "Exp", Color(0xFF7C3AED))
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = theme.cardSurface,
        shadowElevation = 4.dp,
        border = BorderStroke(1.5.dp, theme.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Weekly Difficulty Schedule",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = theme.onCardText
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                schedule.forEach { (shortDay, tierLabel, tierColor) ->
                    val isToday = activeDayName.startsWith(shortDay, ignoreCase = true)
                    Surface(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        color = if (isToday) tierColor else theme.boardSurface,
                        border = BorderStroke(
                            width = if (isToday) 2.dp else 1.dp,
                            color = if (isToday) Color.White else theme.cardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = shortDay,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isToday) Color.White else theme.onCardText,
                                maxLines = 1
                            )
                            Text(
                                text = tierLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = if (isToday) Color.White.copy(alpha = 0.92f) else tierColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreakMilestonesCard(
    milestones: List<StreakMilestoneDefinition>,
    currentStreak: Int,
    bestStreak: Int,
    onClaimMilestone: (StreakMilestoneDefinition) -> Unit
) {
    val theme = LocalGameTheme.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_streak_milestones_card"),
        shape = RoundedCornerShape(22.dp),
        color = theme.cardSurface,
        shadowElevation = 6.dp,
        border = BorderStroke(2.dp, theme.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Streak Milestone Rewards",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = theme.onCardText
                )
                Text(
                    text = "Best: ${bestStreak}d",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color(0xFFEA580C)
                )
            }

            milestones.forEach { milestone ->
                val effectiveProgress = maxOf(currentStreak, bestStreak)
                val ratio = (effectiveProgress.toFloat() / milestone.days).coerceIn(0f, 1f)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = theme.boardSurface,
                    border = BorderStroke(1.dp, theme.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${milestone.days}-Day Streak",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = theme.onCardText
                                )
                                Text(
                                    text = "+${milestone.rewardCoins} Coins",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFFD97706)
                                )
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            LinearProgressIndicator(
                                progress = { ratio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = if (milestone.isClaimed || milestone.isUnlocked) Color(0xFF16A34A) else Color(0xFFFF9800),
                                trackColor = theme.cardBorder
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        when {
                            milestone.isClaimed -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Claimed",
                                        tint = Color(0xFF16A34A),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Claimed",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF15803D)
                                    )
                                }
                            }

                            milestone.isReadyToClaim -> {
                                GlossyButton(
                                    text = "Claim",
                                    onClick = { onClaimMilestone(milestone) },
                                    topColor = Color(0xFF4ADE80),
                                    bottomColor = Color(0xFF16A34A),
                                    bevelColor = Color(0xFF15803D),
                                    height = 48.dp,
                                    modifier = Modifier.width(96.dp),
                                    testTag = "claim_streak_milestone_${milestone.days}"
                                )
                            }

                            else -> {
                                Text(
                                    text = "${effectiveProgress.coerceAtMost(milestone.days)}/${milestone.days}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = theme.mutedCardText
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
private fun DifficultyPill(difficulty: DifficultyTier) {
    val pillColor = when (difficulty) {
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
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pillColor,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f))
    ) {
        Text(
            text = difficulty.dailyDisplayName,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}
