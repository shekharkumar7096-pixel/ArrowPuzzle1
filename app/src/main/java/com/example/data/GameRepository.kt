package com.example.data

import com.example.data.ads.AdManager
import com.example.data.local.DailyCompletionEntity
import com.example.data.local.GameDao
import com.example.data.local.LevelProgressEntity
import com.example.data.local.PlayerPreferences
import com.example.data.local.PreferencesManager
import com.example.game.LevelGenerator
import com.example.game.LevelSpec
import com.example.game.StreakMilestoneReward
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

data class MilestoneDefinition(
    val id: String,
    val title: String,
    val subtitle: String,
    val rewardCoins: Int,
    val targetValue: Int,
    val currentValue: Int,
    val isClaimed: Boolean
) {
    val isReadyToClaim: Boolean get() = !isClaimed && currentValue >= targetValue
}

data class StreakMilestoneDefinition(
    val days: Int,
    val rewardCoins: Int,
    val id: String = "daily_streak_$days",
    val currentStreak: Int,
    val bestStreak: Int,
    val isClaimed: Boolean
) {
    val isUnlocked: Boolean get() = bestStreak >= days || currentStreak >= days
    val isReadyToClaim: Boolean get() = !isClaimed && isUnlocked
}

data class DailyChallengeOutcome(
    val isFirstCompletion: Boolean,
    val isRewardPendingClaim: Boolean,
    val isRewardAlreadyClaimed: Boolean,
    val isBonusAdClaimed: Boolean,
    val rewardBlockedReason: String?,
    val currentStreak: Int,
    val bestStreak: Int,
    val newlyUnlockedMilestones: List<StreakMilestoneReward>
)

data class DailyRewardClaimResult(
    val claimedBaseCoins: Int,
    val claimedMilestones: List<StreakMilestoneReward>,
    val rejectedReason: String? = null
) {
    val totalCoinsClaimed: Int get() = claimedBaseCoins + claimedMilestones.sumOf { it.coins }
    val succeeded: Boolean get() = totalCoinsClaimed > 0 && rejectedReason == null
}

class GameRepository(
    private val gameDao: GameDao,
    private val preferencesManager: PreferencesManager,
    val adManager: AdManager = AdManager()
) {
    val preferences: Flow<PlayerPreferences> = preferencesManager.preferencesFlow

    val levelProgressMap: Flow<Map<Int, LevelProgressEntity>> =
        gameDao.observeAllLevelProgress().map { list -> list.associateBy { it.levelNumber } }

    val dailyCompletionsMap: Flow<Map<String, DailyCompletionEntity>> =
        gameDao.observeAllDailyCompletions().map { list -> list.associateBy { it.dateKey } }

    fun getLevel(levelNumber: Int): LevelSpec = LevelGenerator.generateLevel(levelNumber)

    fun getDailyLevel(dateKey: String): LevelSpec = LevelGenerator.generateDailyLevel(dateKey)

    suspend fun syncLocalDateAndValidateClock(todayKey: String = todayDateKey()): Boolean {
        return preferencesManager.syncDailyDateAndCheckClock(todayKey)
    }

    suspend fun syncStreakMetrics(
        completions: Map<String, DailyCompletionEntity>,
        todayKey: String = todayDateKey()
    ) {
        val current = calculateDailyStreak(completions, todayKey)
        val prefs = preferencesManager.getSnapshot()
        val best = maxOf(
            prefs.dailyChallengeBestStreak,
            calculateBestDailyStreak(completions),
            current
        )
        if (prefs.dailyChallengeStreak != current || prefs.dailyChallengeBestStreak != best) {
            preferencesManager.saveDailyStreaks(currentStreak = current, bestStreak = best)
        }
    }

    suspend fun recordLevelCompletion(
        levelNumber: Int,
        stars: Int,
        moves: Int,
        score: Int,
        coinsEarned: Int,
        elapsedSeconds: Int = 0
    ) {
        val existing = gameDao.getLevelProgress(levelNumber)
        val safeTime = elapsedSeconds.coerceAtLeast(0)
        val bestTime = when {
            safeTime <= 0 -> existing?.bestTimeSeconds ?: 0
            existing == null || existing.bestTimeSeconds <= 0 -> safeTime
            else -> minOf(existing.bestTimeSeconds, safeTime)
        }
        val merged = LevelProgressEntity(
            levelNumber = levelNumber,
            isCompleted = true,
            stars = maxOf(existing?.stars ?: 0, stars),
            bestMoves = if (existing == null || existing.bestMoves == 0) moves else minOf(existing.bestMoves, moves),
            bestScore = maxOf(existing?.bestScore ?: 0, score),
            completedAtMillis = System.currentTimeMillis(),
            bestTimeSeconds = bestTime
        )
        gameDao.upsertLevelProgress(merged)
        preferencesManager.addCoins(coinsEarned)
        preferencesManager.unlockUpToLevel(levelNumber + 1)
    }

    suspend fun recordDailyCompletion(
        dateKey: String,
        stars: Int,
        moves: Int,
        score: Int,
        coinsEarned: Int
    ): Boolean {
        val existing = gameDao.getDailyCompletion(dateKey)
        val firstTime = existing == null
        val merged = DailyCompletionEntity(
            dateKey = dateKey,
            stars = maxOf(existing?.stars ?: 0, stars),
            moves = if (existing == null || existing.moves == 0) moves else minOf(existing.moves, moves),
            score = maxOf(existing?.score ?: 0, score),
            completedAtMillis = System.currentTimeMillis(),
            bestTimeSeconds = existing?.bestTimeSeconds ?: 0,
            rewardClaimed = existing?.rewardClaimed ?: false,
            bonusAdClaimed = existing?.bonusAdClaimed ?: false
        )
        gameDao.upsertDailyCompletion(merged)
        preferencesManager.addCoins(if (firstTime) coinsEarned else 20)
        return firstTime
    }

    /**
     * Records a completed Daily Challenge puzzle run with time, moves, stars, and score.
     * Does NOT grant coins directly: first-time completion for today unlocks an explicit
     * Claim Reward action (50 coins) subject to anti-cheat date validation.
     */
    suspend fun recordDailyChallengeRun(
        dateKey: String,
        stars: Int,
        moves: Int,
        score: Int,
        elapsedSeconds: Int,
        todayKey: String = todayDateKey()
    ): DailyChallengeOutcome {
        val clockValid = preferencesManager.syncDailyDateAndCheckClock(todayKey)
        val prefs = preferencesManager.getSnapshot()
        val existing = gameDao.getDailyCompletion(dateKey)
        val firstTime = existing == null
        val safeElapsed = elapsedSeconds.coerceAtLeast(1)
        val bestTime = if (existing == null || existing.bestTimeSeconds <= 0) {
            safeElapsed
        } else {
            minOf(existing.bestTimeSeconds, safeElapsed)
        }
        val alreadyClaimed = (existing?.rewardClaimed == true) || (dateKey in prefs.claimedDailyChallengeDates)
        val alreadyBonusAd = existing?.bonusAdClaimed == true

        val merged = DailyCompletionEntity(
            dateKey = dateKey,
            stars = maxOf(existing?.stars ?: 0, stars),
            moves = if (existing == null || existing.moves == 0) moves else minOf(existing.moves, moves),
            score = maxOf(existing?.score ?: 0, score),
            completedAtMillis = System.currentTimeMillis(),
            bestTimeSeconds = bestTime,
            rewardClaimed = alreadyClaimed,
            bonusAdClaimed = alreadyBonusAd
        )
        gameDao.upsertDailyCompletion(merged)

        val consecutiveStreak = computeStreakIncludingDate(dateKey, todayKey)
        val bestStreak = maxOf(prefs.dailyChallengeBestStreak, consecutiveStreak)
        preferencesManager.saveDailyStreaks(currentStreak = consecutiveStreak, bestStreak = bestStreak)

        val isToday = dateKey == todayKey
        val blockedReason = when {
            !clockValid -> "Device date rollback detected. Enable automatic date & time to claim daily rewards."
            !isToday -> "Archive puzzle completed! Only today's Daily Challenge grants the 50 Coin daily reward."
            else -> null
        }

        val canClaim = isToday && clockValid && !alreadyClaimed
        val unlockedMilestones = if (isToday && clockValid) {
            STREAK_MILESTONES.filter { milestone ->
                consecutiveStreak >= milestone.days && milestone.id !in prefs.claimedStreakMilestones
            }
        } else {
            emptyList()
        }

        return DailyChallengeOutcome(
            isFirstCompletion = firstTime,
            isRewardPendingClaim = canClaim,
            isRewardAlreadyClaimed = alreadyClaimed,
            isBonusAdClaimed = alreadyBonusAd,
            rewardBlockedReason = blockedReason,
            currentStreak = consecutiveStreak,
            bestStreak = bestStreak,
            newlyUnlockedMilestones = unlockedMilestones
        )
    }

    private suspend fun computeStreakIncludingDate(dateKey: String, todayKey: String): Int {
        val todayDone = gameDao.getDailyCompletion(todayKey) != null
        val yesterdayKey = offsetDateKeyFrom(todayKey, -1)
        val yesterdayDone = gameDao.getDailyCompletion(yesterdayKey) != null
        var cursor = when {
            todayDone -> todayKey
            yesterdayDone -> yesterdayKey
            dateKey == todayKey -> todayKey
            else -> return 0
        }
        var streak = 0
        while (gameDao.getDailyCompletion(cursor) != null) {
            streak++
            cursor = offsetDateKeyFrom(cursor, -1)
            if (streak > 3650) break
        }
        return streak
    }

    /**
     * Claims the 50-coin Daily Challenge reward once per date, plus any newly unlocked
     * streak milestones (3/7/14/30 days) not yet claimed.
     */
    suspend fun claimDailyChallengeReward(
        dateKey: String,
        todayKey: String = todayDateKey()
    ): DailyRewardClaimResult {
        if (dateKey != todayKey) {
            return DailyRewardClaimResult(0, emptyList(), "Only today's Daily Challenge reward can be claimed.")
        }
        val clockValid = preferencesManager.syncDailyDateAndCheckClock(todayKey)
        if (!clockValid) {
            return DailyRewardClaimResult(0, emptyList(), "Device date rollback detected. Restore automatic date & time.")
        }
        val completion = gameDao.getDailyCompletion(dateKey)
            ?: return DailyRewardClaimResult(0, emptyList(), "Complete today's Daily Challenge first.")

        val prefsBefore = preferencesManager.getSnapshot()
        if (completion.rewardClaimed || dateKey in prefsBefore.claimedDailyChallengeDates) {
            return DailyRewardClaimResult(0, emptyList(), "Today's Daily Challenge reward was already claimed.")
        }

        val baseClaimed = preferencesManager.claimDailyChallengeReward(
            dateKey = dateKey,
            todayKey = todayKey,
            rewardCoins = DAILY_COMPLETION_REWARD_COINS
        )
        if (!baseClaimed) {
            return DailyRewardClaimResult(0, emptyList(), "Unable to claim reward for this date.")
        }
        gameDao.markDailyRewardClaimed(dateKey)

        val currentStreak = computeStreakIncludingDate(dateKey, todayKey)
        val prefsAfterBase = preferencesManager.getSnapshot()
        val claimedMilestones = mutableListOf<StreakMilestoneReward>()
        for (milestone in STREAK_MILESTONES) {
            if (currentStreak >= milestone.days && milestone.id !in prefsAfterBase.claimedStreakMilestones) {
                if (preferencesManager.claimStreakMilestone(milestone.id, milestone.coins)) {
                    claimedMilestones.add(milestone)
                }
            }
        }

        return DailyRewardClaimResult(
            claimedBaseCoins = DAILY_COMPLETION_REWARD_COINS,
            claimedMilestones = claimedMilestones
        )
    }

    suspend fun claimStreakMilestone(milestone: StreakMilestoneDefinition): Boolean {
        if (!milestone.isUnlocked || milestone.isClaimed) return false
        return preferencesManager.claimStreakMilestone(milestone.id, milestone.rewardCoins)
    }

    suspend fun claimDailyBonusAdCoins(dateKey: String?): Int {
        if (dateKey != null) {
            val existing = gameDao.getDailyCompletion(dateKey)
            if (existing?.bonusAdClaimed == true) return 0
            gameDao.markDailyBonusAdClaimed(dateKey)
        }
        preferencesManager.addCoins(DAILY_BONUS_AD_COINS)
        return DAILY_BONUS_AD_COINS
    }

    suspend fun isLevelAlreadyCompleted(levelNumber: Int): Boolean {
        return gameDao.getLevelProgress(levelNumber)?.isCompleted == true
    }

    suspend fun consumeHint(hintCoinCost: Int = HINT_COST_COINS): HintSpendOutcome {
        if (preferencesManager.consumeFreeHint()) {
            return HintSpendOutcome.UsedFreeHint
        }
        return if (preferencesManager.spendCoins(hintCoinCost)) {
            HintSpendOutcome.PaidWithCoins(hintCoinCost)
        } else {
            HintSpendOutcome.InsufficientCoins
        }
    }

    suspend fun consumeTieredHint(tier: com.example.game.HintTier): HintSpendOutcome {
        if (tier == com.example.game.HintTier.BASIC) {
            return consumeHint(tier.coinCost)
        }
        return if (preferencesManager.spendCoins(tier.coinCost)) {
            HintSpendOutcome.PaidWithCoins(tier.coinCost)
        } else {
            HintSpendOutcome.InsufficientCoins
        }
    }

    suspend fun addBonusCoins(amount: Int) = preferencesManager.addCoins(amount)

    suspend fun spendCoinsForRefill(cost: Int): Boolean = preferencesManager.spendCoins(cost)

    suspend fun addFreeHint(count: Int = 1) = preferencesManager.addFreeHints(count)

    suspend fun unlockOrSelectTheme(themeId: String, cost: Int): Boolean =
        preferencesManager.unlockAndSelectTheme(themeId, cost)

    suspend fun selectTheme(themeId: String) = preferencesManager.selectTheme(themeId)

    suspend fun setSoundEnabled(enabled: Boolean) = preferencesManager.setSoundEnabled(enabled)
    suspend fun setMusicEnabled(enabled: Boolean) = preferencesManager.setMusicEnabled(enabled)
    suspend fun setVibrationEnabled(enabled: Boolean) = preferencesManager.setVibrationEnabled(enabled)
    suspend fun setLanguageCode(code: String) = preferencesManager.setLanguageCode(code)

    suspend fun claimDailyLoginReward(): Int? {
        val today = todayDateKey()
        val yesterday = offsetDateKey(-1)
        return preferencesManager.claimDailyLoginReward(today, yesterday) { streak ->
            dailyRewardCoinsForDay(streak)
        }
    }

    suspend fun claimMilestone(milestoneId: String, rewardCoins: Int): Boolean {
        return preferencesManager.claimMilestone(milestoneId, rewardCoins)
    }

    suspend fun resetAllProgress() {
        gameDao.clearLevelProgress()
        gameDao.clearDailyCompletions()
        preferencesManager.resetAllProgress()
    }

    companion object {
        const val HINT_COST_COINS = 50
        const val DAILY_COMPLETION_REWARD_COINS = 50
        const val DAILY_BONUS_AD_COINS = 50
        val DAILY_REWARD_LADDER = listOf(50, 75, 100, 125, 150, 200, 300)

        val STREAK_MILESTONES: List<StreakMilestoneReward> = listOf(
            StreakMilestoneReward(days = 3, coins = 100),
            StreakMilestoneReward(days = 7, coins = 250),
            StreakMilestoneReward(days = 14, coins = 500),
            StreakMilestoneReward(days = 30, coins = 1000)
        )

        fun dailyRewardCoinsForDay(streakDay: Int): Int {
            val idx = ((streakDay - 1).coerceAtLeast(0)) % DAILY_REWARD_LADDER.size
            return DAILY_REWARD_LADDER[idx]
        }

        fun todayDateKey(): String = formatCalendar(Calendar.getInstance())

        fun offsetDateKey(daysOffset: Int): String {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, daysOffset)
            return formatCalendar(cal)
        }

        fun offsetDateKeyFrom(baseDateKey: String, daysOffset: Int): String {
            val utc = TimeZone.getTimeZone("UTC")
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = utc
                isLenient = false
            }
            val parsed = runCatching { sdf.parse(baseDateKey) }.getOrNull() ?: return offsetDateKey(daysOffset)
            val cal = Calendar.getInstance(utc, Locale.US).apply {
                time = parsed
                add(Calendar.DAY_OF_YEAR, daysOffset)
            }
            return sdf.format(cal.time)
        }

        fun formatDisplayDate(dateKey: String): String {
            val utc = TimeZone.getTimeZone("UTC")
            val input = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                timeZone = utc
                isLenient = false
            }
            val output = SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).apply {
                timeZone = utc
            }
            val date = runCatching { input.parse(dateKey) }.getOrNull() ?: return dateKey
            return output.format(date)
        }

        fun formatDuration(seconds: Long): String {
            val clamped = seconds.coerceAtLeast(0L)
            val mins = clamped / 60L
            val secs = clamped % 60L
            return String.format(Locale.US, "%02d:%02d", mins, secs)
        }

        fun formatDateKey(year: Int, monthZeroBased: Int, dayOfMonth: Int): String {
            val cal = Calendar.getInstance()
            cal.set(year, monthZeroBased, dayOfMonth, 0, 0, 0)
            return formatCalendar(cal)
        }

        private fun formatCalendar(cal: Calendar): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return sdf.format(cal.time)
        }

        fun calculateDailyStreak(
            completions: Map<String, DailyCompletionEntity>,
            todayKey: String = todayDateKey()
        ): Int {
            if (completions.isEmpty()) return 0
            val yesterday = offsetDateKeyFrom(todayKey, -1)
            var cursor = when {
                completions.containsKey(todayKey) -> todayKey
                completions.containsKey(yesterday) -> yesterday
                else -> return 0
            }
            var streak = 0
            while (completions.containsKey(cursor)) {
                streak++
                cursor = offsetDateKeyFrom(cursor, -1)
                if (streak > 3650) break
            }
            return streak
        }

        fun calculateBestDailyStreak(
            completions: Map<String, DailyCompletionEntity>,
            storedBest: Int = 0
        ): Int {
            if (completions.isEmpty()) return storedBest.coerceAtLeast(0)
            val sortedDates = completions.keys.sorted()
            var best = storedBest.coerceAtLeast(1)
            var run = 1
            for (i in 1 until sortedDates.size) {
                val expectedNext = offsetDateKeyFrom(sortedDates[i - 1], 1)
                if (sortedDates[i] == expectedNext) {
                    run++
                    if (run > best) best = run
                } else {
                    run = 1
                }
            }
            return best
        }

        fun buildStreakMilestones(
            currentStreak: Int,
            bestStreak: Int,
            claimedStreakIds: Set<String>
        ): List<StreakMilestoneDefinition> = STREAK_MILESTONES.map { reward ->
            StreakMilestoneDefinition(
                days = reward.days,
                rewardCoins = reward.coins,
                id = reward.id,
                currentStreak = currentStreak,
                bestStreak = bestStreak,
                isClaimed = reward.id in claimedStreakIds
            )
        }

        fun buildMilestones(
            completedLevelsCount: Int,
            totalStars: Int,
            dailyCompletedCount: Int,
            claimedIds: Set<String>
        ): List<MilestoneDefinition> = listOf(
            MilestoneDefinition(
                id = "lvl_5",
                title = "Warm-Up Champion",
                subtitle = "Complete 5 levels",
                rewardCoins = 75,
                targetValue = 5,
                currentValue = completedLevelsCount,
                isClaimed = "lvl_5" in claimedIds
            ),
            MilestoneDefinition(
                id = "stars_30",
                title = "Star Collector",
                subtitle = "Earn 30 total stars",
                rewardCoins = 120,
                targetValue = 30,
                currentValue = totalStars,
                isClaimed = "stars_30" in claimedIds
            ),
            MilestoneDefinition(
                id = "lvl_25",
                title = "Arrow Tactician",
                subtitle = "Complete 25 levels",
                rewardCoins = 200,
                targetValue = 25,
                currentValue = completedLevelsCount,
                isClaimed = "lvl_25" in claimedIds
            ),
            MilestoneDefinition(
                id = "daily_3",
                title = "Daily Regular",
                subtitle = "Finish 3 Daily Challenges",
                rewardCoins = 150,
                targetValue = 3,
                currentValue = dailyCompletedCount,
                isClaimed = "daily_3" in claimedIds
            ),
            MilestoneDefinition(
                id = "lvl_100",
                title = "Century Solver",
                subtitle = "Complete 100 levels",
                rewardCoins = 500,
                targetValue = 100,
                currentValue = completedLevelsCount,
                isClaimed = "lvl_100" in claimedIds
            )
        )
    }
}

sealed interface HintSpendOutcome {
    data object UsedFreeHint : HintSpendOutcome
    data class PaidWithCoins(val cost: Int) : HintSpendOutcome
    data object InsufficientCoins : HintSpendOutcome
}
