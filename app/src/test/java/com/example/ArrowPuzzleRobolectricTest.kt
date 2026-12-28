package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.GameRepository
import com.example.data.HintSpendOutcome
import com.example.data.local.ArrowPuzzleDatabase
import com.example.data.local.PreferencesManager
import com.example.game.DifficultyTier
import com.example.game.HintTier
import com.example.game.PuzzleEngine
import com.example.viewmodel.ArrowPuzzleViewModel
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArrowPuzzleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: ArrowPuzzleDatabase
    private lateinit var prefs: PreferencesManager
    private lateinit var repo: GameRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ArrowPuzzleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = PreferencesManager(context)
        repo = GameRepository(db.gameDao(), prefs)
    }

    @After
    fun tearDown() {
        shadowOf(Looper.getMainLooper()).idle()
        db.close()
    }

    private fun awaitMainCondition(timeoutMs: Long = 10_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(15L)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun appNameIsArrowPuzzle() {
        assertEquals("Arrow Puzzle", context.getString(R.string.app_name))
    }

    @Test
    fun levelCompletionCoinsHintsAndNonNegativeGuardWorkEndToEnd() = runTest {
        repo.resetAllProgress()
        val initial = prefs.getSnapshot()
        assertEquals(150, initial.coins)
        assertEquals(2, initial.freeHints)
        assertEquals(1, initial.highestUnlockedLevel)

        // Complete Level 1 -> unlocks Level 2 and adds coins
        repo.recordLevelCompletion(levelNumber = 1, stars = 3, moves = 4, score = 310, coinsEarned = 35, elapsedSeconds = 18)
        val afterWin = prefs.getSnapshot()
        assertEquals(185, afterWin.coins)
        assertEquals(2, afterWin.highestUnlockedLevel)
        assertTrue(repo.isLevelAlreadyCompleted(1))

        // First two hints consume free hints without charging coins
        assertEquals(HintSpendOutcome.UsedFreeHint, repo.consumeHint())
        assertEquals(HintSpendOutcome.UsedFreeHint, repo.consumeHint())
        assertEquals(185, prefs.getSnapshot().coins)

        // Next hint costs 50 coins
        assertEquals(HintSpendOutcome.PaidWithCoins(50), repo.consumeHint())
        assertEquals(135, prefs.getSnapshot().coins)

        // Cannot unlock 400-coin Sunset theme with 135 coins -> balance stays 135 (never negative!)
        val unlockedExpensive = repo.unlockOrSelectTheme("sunset", 400)
        assertFalse(unlockedExpensive)
        assertEquals(135, prefs.getSnapshot().coins)

        // Daily login reward grants coins once per day
        val firstClaim = repo.claimDailyLoginReward()
        assertNotNull(firstClaim)
        assertEquals(135 + firstClaim!!, prefs.getSnapshot().coins)
        val secondClaimSameDay = repo.claimDailyLoginReward()
        assertNull(secondClaimSameDay)

        // Daily challenge completion persists locally
        val today = GameRepository.todayDateKey()
        val firstDaily = repo.recordDailyCompletion(today, stars = 3, moves = 19, score = 450, coinsEarned = 130)
        assertTrue(firstDaily)
        val dailyMap = repo.dailyCompletionsMap.first()
        assertTrue(dailyMap.containsKey(today))
        assertEquals(1, GameRepository.calculateDailyStreak(dailyMap))
    }

    @Test
    fun tieredHintsChargeCorrectlyAndBlockInsufficientCoins() = runTest {
        repo.resetAllProgress()
        // Initial: 150 coins, 2 free hints
        assertEquals(HintSpendOutcome.UsedFreeHint, repo.consumeTieredHint(HintTier.BASIC))
        assertEquals(150, prefs.getSnapshot().coins)

        // Advanced Hint costs 75 coins (even when 1 basic free hint remains)
        assertEquals(HintSpendOutcome.PaidWithCoins(75), repo.consumeTieredHint(HintTier.ADVANCED))
        assertEquals(75, prefs.getSnapshot().coins)

        // Solution Hint costs 150 coins -> should reject cleanly without going negative
        val rejected = repo.consumeTieredHint(HintTier.SOLUTION)
        assertTrue(rejected is HintSpendOutcome.InsufficientCoins)
        assertEquals(75, prefs.getSnapshot().coins)

        // Grant +100 bonus coins -> 175 coins -> Solution Hint succeeds leaving 25 coins
        repo.addBonusCoins(100)
        assertEquals(HintSpendOutcome.PaidWithCoins(150), repo.consumeTieredHint(HintTier.SOLUTION))
        assertEquals(25, prefs.getSnapshot().coins)
    }

    @Test
    fun unlimitedLevelProgressionBestTimeSaveAndRestartPersistenceWorkOffline() = runTest {
        repo.resetAllProgress()

        // Complete Level 1000 cleanly -> automatically unlocks Level 1001 (Advanced Extreme)
        repo.recordLevelCompletion(levelNumber = 1000, stars = 2, moves = 70, score = 950, coinsEarned = 130, elapsedSeconds = 58)
        assertEquals(1001, prefs.getSnapshot().highestUnlockedLevel)
        assertEquals(58, db.gameDao().getLevelProgress(1000)?.bestTimeSeconds)

        // Faster replay updates bestTimeSeconds from 58 -> 32
        repo.recordLevelCompletion(levelNumber = 1000, stars = 3, moves = 66, score = 1120, coinsEarned = 40, elapsedSeconds = 32)
        assertEquals(32, db.gameDao().getLevelProgress(1000)?.bestTimeSeconds)

        // Offline procedural generation works for Level 1001 & 10000 with no network
        val level1001 = repo.getLevel(1001)
        val level10000 = repo.getLevel(10000)
        assertEquals(DifficultyTier.ADVANCED_EXTREME, level1001.difficulty)
        assertEquals(DifficultyTier.ADVANCED_EXTREME, level10000.difficulty)
        assertTrue(PuzzleEngine.verifySolutionSequence(level1001.arrows, level1001.rows, level1001.cols, level1001.solutionSequence))
        assertTrue(PuzzleEngine.verifySolutionSequence(level10000.arrows, level10000.rows, level10000.cols, level10000.solutionSequence))

        // Simulate app restart with fresh PreferencesManager & GameRepository sharing persisted store
        val restartedPrefs = PreferencesManager(context)
        val restartedRepo = GameRepository(db.gameDao(), restartedPrefs)
        assertEquals(1001, restartedPrefs.getSnapshot().highestUnlockedLevel)
        assertTrue(restartedRepo.isLevelAlreadyCompleted(1000))
        assertEquals(32, restartedRepo.levelProgressMap.first()[1000]?.bestTimeSeconds)
    }

    @Test
    fun gameplayViewModelSupportsUndoRestartAndSolutionHints() {
        runTest {
            repo.resetAllProgress()
        }
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ArrowPuzzleViewModel(app)
        try {
            awaitMainCondition {
                viewModel.appState.value.preferences.coins == 150
            }

            viewModel.startLevel(12)
            awaitMainCondition {
                val s = viewModel.gameplayState.value
                !s.isGeneratingLevel && s.level.levelNumber == 12
            }
            val loaded = viewModel.gameplayState.value
            assertFalse(loaded.isGeneratingLevel)
            assertEquals(12, loaded.level.levelNumber)
            assertEquals(DifficultyTier.VERY_HARD, loaded.level.difficulty)
            val initialArrowCount = loaded.arrows.size
            assertTrue(initialArrowCount > 0)

            // Solution hint populates full valid sequence (150 starting coins pays for Solution Hint)
            viewModel.onHintClicked(HintTier.SOLUTION)
            awaitMainCondition {
                viewModel.gameplayState.value.solutionHintSteps.isNotEmpty()
            }
            val hintedState = viewModel.gameplayState.value
            assertEquals(initialArrowCount, hintedState.solutionHintSteps.size)
            val stepOneId = hintedState.solutionHintSteps.entries.first { it.value == 1 }.key

            // Tap Step #1 -> clears arrow cleanly and increments movesCount
            viewModel.onArrowTapped(stepOneId)
            val afterMove = viewModel.gameplayState.value
            assertEquals(initialArrowCount - 1, afterMove.arrows.size)
            assertEquals(1, afterMove.movesCount)
            assertTrue(afterMove.canUndo)

            // Undo restores arrow count and movesCount
            viewModel.onUndoClicked()
            val afterUndo = viewModel.gameplayState.value
            assertEquals(initialArrowCount, afterUndo.arrows.size)
            assertEquals(0, afterUndo.movesCount)

            // Tap again and Restart -> resets cleanly back to initial state
            viewModel.onArrowTapped(stepOneId)
            viewModel.onRestartClicked()
            val afterRestart = viewModel.gameplayState.value
            assertEquals(initialArrowCount, afterRestart.arrows.size)
            assertEquals(0, afterRestart.movesCount)
            assertTrue(afterRestart.solutionHintSteps.isEmpty())
        } finally {
            viewModel.viewModelScope.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun dailyChallengeRewardsStreaksMilestonesAndAntiCheatPersistAcrossRestarts() = runTest {
        repo.resetAllProgress()
        val startCoins = prefs.getSnapshot().coins // 150

        val d1 = "2026-11-10"
        val d2 = "2026-11-11"
        val d3 = "2026-11-12"
        val d4Skipped = "2026-11-13"
        val d5 = "2026-11-14"

        // Completing Day 1 unlocks 50-coin claim once
        val run1 = repo.recordDailyChallengeRun(d1, stars = 3, moves = 20, score = 500, elapsedSeconds = 45, todayKey = d1)
        assertTrue(run1.isFirstCompletion)
        assertTrue(run1.isRewardPendingClaim)
        assertEquals(1, run1.currentStreak)
        assertEquals(1, run1.bestStreak)
        assertEquals(startCoins, prefs.getSnapshot().coins) // not credited until Claim button tapped

        val claim1 = repo.claimDailyChallengeReward(d1, todayKey = d1)
        assertTrue(claim1.succeeded)
        assertEquals(50, claim1.claimedBaseCoins)
        assertEquals(startCoins + 50, prefs.getSnapshot().coins)

        // Duplicate claim on Day 1 is blocked
        val dupClaim1 = repo.claimDailyChallengeReward(d1, todayKey = d1)
        assertFalse(dupClaim1.succeeded)
        assertEquals(startCoins + 50, prefs.getSnapshot().coins)

        // Replay Day 1 keeps best time & does not unlock daily coins again
        val replay1 = repo.recordDailyChallengeRun(d1, stars = 3, moves = 18, score = 520, elapsedSeconds = 30, todayKey = d1)
        assertFalse(replay1.isFirstCompletion)
        assertFalse(replay1.isRewardPendingClaim)
        assertTrue(replay1.isRewardAlreadyClaimed)
        assertEquals(30, db.gameDao().getDailyCompletion(d1)?.bestTimeSeconds)

        // Archive puzzle from earlier date cannot be exploited for daily coin reward
        val archiveRun = repo.recordDailyChallengeRun("2026-11-01", stars = 3, moves = 15, score = 400, elapsedSeconds = 40, todayKey = d1)
        assertFalse(archiveRun.isRewardPendingClaim)
        assertFalse(repo.claimDailyChallengeReward("2026-11-01", todayKey = d1).succeeded)

        // Day 2 & Day 3 consecutive completions build streak to 3 and unlock +100 Milestone once
        val run2 = repo.recordDailyChallengeRun(d2, stars = 3, moves = 22, score = 510, elapsedSeconds = 50, todayKey = d2)
        assertEquals(2, run2.currentStreak)
        assertTrue(repo.claimDailyChallengeReward(d2, todayKey = d2).succeeded)

        val run3 = repo.recordDailyChallengeRun(d3, stars = 3, moves = 24, score = 550, elapsedSeconds = 60, todayKey = d3)
        assertEquals(3, run3.currentStreak)
        assertEquals(3, run3.bestStreak)
        assertEquals(listOf(3), run3.newlyUnlockedMilestones.map { it.days })

        val claim3 = repo.claimDailyChallengeReward(d3, todayKey = d3)
        assertTrue(claim3.succeeded)
        assertEquals(50, claim3.claimedBaseCoins)
        assertEquals(100, claim3.claimedMilestones.sumOf { it.coins })
        assertEquals(150, claim3.totalCoinsClaimed)

        // Claiming 3-day milestone again returns false
        val milestonesAfter = GameRepository.buildStreakMilestones(3, 3, prefs.getSnapshot().claimedStreakMilestones)
        assertTrue(milestonesAfter.first { it.days == 3 }.isClaimed)
        assertFalse(repo.claimStreakMilestone(milestonesAfter.first { it.days == 3 }))

        // Skipping Day 4 resets current streak to 0 on Day 5 before playing, while bestStreak remains 3
        val dailyMapBeforeD5 = repo.dailyCompletionsMap.first()
        assertEquals(0, GameRepository.calculateDailyStreak(dailyMapBeforeD5, todayKey = d5))
        assertEquals(3, GameRepository.calculateBestDailyStreak(dailyMapBeforeD5, prefs.getSnapshot().dailyChallengeBestStreak))

        // Playing Day 5 starts current streak back at 1 while preserving bestStreak == 3
        val run5 = repo.recordDailyChallengeRun(d5, stars = 2, moves = 26, score = 480, elapsedSeconds = 70, todayKey = d5)
        assertEquals(1, run5.currentStreak)
        assertEquals(3, run5.bestStreak)
        assertTrue(repo.claimDailyChallengeReward(d5, todayKey = d5).succeeded)

        // Clock rollback anti-cheat: rolling device clock back to d4Skipped after d5 was seen
        assertFalse(repo.syncLocalDateAndValidateClock(todayKey = d4Skipped))
        val tamperedClaim = repo.claimDailyChallengeReward(d4Skipped, todayKey = d4Skipped)
        assertFalse(tamperedClaim.succeeded)

        // Verify optional Daily Bonus Ad coins can be claimed once per date
        assertEquals(50, repo.claimDailyBonusAdCoins(d5))
        assertEquals(0, repo.claimDailyBonusAdCoins(d5))

        // Verify persistence across new PreferencesManager / GameRepository instances (simulating app restart)
        val restartedPrefs = PreferencesManager(context)
        val restartedRepo = GameRepository(db.gameDao(), restartedPrefs)
        val snapshot = restartedPrefs.getSnapshot()
        assertEquals(startCoins + 50 + 50 + 50 + 100 + 50 + 50, snapshot.coins)
        assertEquals(3, snapshot.dailyChallengeBestStreak)
        assertTrue(d1 in snapshot.claimedDailyChallengeDates)
        assertTrue(d3 in snapshot.claimedDailyChallengeDates)
        assertTrue("daily_streak_3" in snapshot.claimedStreakMilestones)
        assertEquals(4, restartedRepo.dailyCompletionsMap.first().keys.intersect(setOf(d1, d2, d3, d5)).size)
    }
}
