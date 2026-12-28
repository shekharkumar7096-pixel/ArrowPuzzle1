package com.example

import com.example.game.ArrowColor
import com.example.game.ArrowTile
import com.example.game.DifficultyTier
import com.example.game.Direction
import com.example.game.GridPoint
import com.example.game.LevelGenerator
import com.example.game.MoveResult
import com.example.game.PuzzleEngine
import com.example.game.PuzzlePattern
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.system.measureTimeMillis

class ArrowPuzzleEngineTest {

    @Test
    fun allFirst100HardLevelsAreDeterministicDisjointAndVerifiedSolvable() {
        var previousLayout: List<ArrowTile>? = null
        for (levelNum in 1..100) {
            val spec = LevelGenerator.generateLevel(levelNum)
            assertEquals("Level number mismatch", levelNum, spec.levelNumber)
            assertTrue("Level $levelNum must have arrows", spec.arrows.isNotEmpty())
            assertTrue("Level $levelNum grid must be 7..18", spec.rows in 7..18 && spec.cols in 7..18)

            // Every arrow must have >= 2 cells and all occupied cells must be strictly disjoint
            val occupied = HashSet<GridPoint>()
            for (arrow in spec.arrows) {
                assertTrue("Arrow ${arrow.id} in level $levelNum must have >= 2 points", arrow.points.size >= 2)
                for (pt in arrow.points) {
                    assertTrue(
                        "Cell $pt out of bounds in level $levelNum",
                        pt.row in 0 until spec.rows && pt.col in 0 until spec.cols
                    )
                    assertTrue(
                        "Overlapping cell $pt in level $levelNum",
                        occupied.add(pt)
                    )
                }
            }

            // Mathematical solvability + step-by-step verified solution sequence
            assertTrue(
                "Level $levelNum (${spec.rows}x${spec.cols}, ${spec.arrows.size} arrows) MUST be solvable!",
                PuzzleEngine.isSolvable(spec.arrows, spec.rows, spec.cols)
            )
            assertTrue(
                "Level $levelNum must include a non-empty solution sequence",
                spec.solutionSequence.size == spec.arrows.size
            )
            assertTrue(
                "Level $levelNum solution sequence failed strict move-by-move verification",
                PuzzleEngine.verifySolutionSequence(spec.arrows, spec.rows, spec.cols, spec.solutionSequence)
            )

            // Hard from the beginning: every level must have layered dependencies
            assertTrue(
                "Level $levelNum should have >= 2 dependency peeling waves",
                PuzzleEngine.countPeelingWaves(spec.arrows, spec.rows, spec.cols) >= 2
            )

            // Anti-repeat check against immediately preceding level
            if (previousLayout != null) {
                assertNotEquals("Adjacent levels $levelNum and ${levelNum - 1} must differ", previousLayout, spec.arrows)
            }
            previousLayout = spec.arrows

            // Determinism check on sampled levels
            if (levelNum % 20 == 0 || levelNum <= 5) {
                val repeat = LevelGenerator.generateLevel(levelNum)
                assertEquals("Level $levelNum should be deterministic", spec.arrows, repeat.arrows)
            }
        }
    }

    @Test
    fun unlimitedHardDifficultyProgressionAndEndlessLevelsScaleForever() {
        // Verify exact 7-tier Hard+ difficulty progression boundaries
        assertEquals(DifficultyTier.HARD, DifficultyTier.forLevel(1))
        assertEquals(DifficultyTier.HARD, DifficultyTier.forLevel(10))
        assertEquals(DifficultyTier.VERY_HARD, DifficultyTier.forLevel(11))
        assertEquals(DifficultyTier.VERY_HARD, DifficultyTier.forLevel(50))
        assertEquals(DifficultyTier.EXPERT, DifficultyTier.forLevel(51))
        assertEquals(DifficultyTier.EXPERT, DifficultyTier.forLevel(100))
        assertEquals(DifficultyTier.MASTER, DifficultyTier.forLevel(101))
        assertEquals(DifficultyTier.MASTER, DifficultyTier.forLevel(250))
        assertEquals(DifficultyTier.EXTREME, DifficultyTier.forLevel(251))
        assertEquals(DifficultyTier.EXTREME, DifficultyTier.forLevel(500))
        assertEquals(DifficultyTier.INSANE, DifficultyTier.forLevel(501))
        assertEquals(DifficultyTier.INSANE, DifficultyTier.forLevel(1000))
        assertEquals(DifficultyTier.ADVANCED_EXTREME, DifficultyTier.forLevel(1001))
        assertEquals(DifficultyTier.ADVANCED_EXTREME, DifficultyTier.forLevel(10000))
        assertEquals(DifficultyTier.ADVANCED_EXTREME, DifficultyTier.forLevel(1000000))

        val lvl1 = LevelGenerator.generateLevel(1)
        assertEquals(DifficultyTier.HARD, lvl1.difficulty)
        assertTrue(lvl1.arrows.size >= 10)
        assertTrue(PuzzleEngine.isSolvable(lvl1.arrows, lvl1.rows, lvl1.cols))

        val sampledLevels = listOf(
            1 to DifficultyTier.HARD,
            10 to DifficultyTier.HARD,
            25 to DifficultyTier.VERY_HARD,
            75 to DifficultyTier.EXPERT,
            150 to DifficultyTier.MASTER,
            250 to DifficultyTier.MASTER,
            350 to DifficultyTier.EXTREME,
            500 to DifficultyTier.EXTREME,
            750 to DifficultyTier.INSANE,
            1000 to DifficultyTier.INSANE,
            1001 to DifficultyTier.ADVANCED_EXTREME,
            2500 to DifficultyTier.ADVANCED_EXTREME,
            10000 to DifficultyTier.ADVANCED_EXTREME,
            1000000 to DifficultyTier.ADVANCED_EXTREME
        )

        val generatedSignatures = HashSet<List<ArrowTile>>()
        for ((lvlNum, expectedTier) in sampledLevels) {
            val spec = LevelGenerator.generateLevel(lvlNum)
            assertEquals(lvlNum, spec.levelNumber)
            assertEquals(expectedTier, spec.difficulty)
            assertTrue("Unlimited level $lvlNum must be solvable", PuzzleEngine.isSolvable(spec.arrows, spec.rows, spec.cols))
            assertTrue(
                "Unlimited level $lvlNum must pass strict solution verification",
                PuzzleEngine.verifySolutionSequence(spec.arrows, spec.rows, spec.cols, spec.solutionSequence)
            )
            assertEquals(spec.arrows, LevelGenerator.generateLevel(lvlNum).arrows)
            assertTrue("Unlimited level $lvlNum should generate unique content", generatedSignatures.add(spec.arrows))
        }
    }

    @Test
    fun allPuzzlePatternsAppearAcrossGeneratedLevels() {
        val seenPatterns = HashSet<PuzzlePattern>()
        for (levelNum in 1..64) {
            seenPatterns.add(LevelGenerator.generateLevel(levelNum).pattern)
        }
        assertEquals(PuzzlePattern.entries.toSet(), seenPatterns)
    }

    @Test
    fun threeTierHintsAlwaysRecommendValidMovesAcrossFullPlaythrough() {
        val testLevels = listOf(1, 15, 60, 120, 300, 1005)
        for (lvlNum in testLevels) {
            val spec = LevelGenerator.generateLevel(lvlNum)

            // 1) Basic & Advanced hints must always return a clearable arrow at every step
            var current = spec.arrows
            while (current.isNotEmpty()) {
                val hint = if (current.size % 2 == 0) {
                    PuzzleEngine.findHintArrow(current, spec.rows, spec.cols)
                } else {
                    PuzzleEngine.findAdvancedHintArrow(current, spec.rows, spec.cols)
                }
                assertNotNull("Hint returned null while ${current.size} arrows remained on level $lvlNum", hint)
                val result = PuzzleEngine.evaluateTap(current, spec.rows, spec.cols, hint!!.id)
                assertTrue("Hint on level $lvlNum recommended a blocked move", result is MoveResult.Cleared)
                current = current.filter { it.id != hint.id }
            }

            // 2) Full Solution Sequence hint must clear every single arrow cleanly
            val seq = PuzzleEngine.computeSolutionSequence(spec.arrows, spec.rows, spec.cols)
            assertNotNull("Solution sequence should not be null for level $lvlNum", seq)
            assertTrue(
                "Solution sequence invalid for level $lvlNum",
                PuzzleEngine.verifySolutionSequence(spec.arrows, spec.rows, spec.cols, seq!!)
            )
        }
    }

    @Test
    fun proceduralGenerationStaysFastForLowEndDevices() {
        val benchmarkLevels = listOf(107, 259, 513, 1019, 5003, 10007)
        val elapsedMs = measureTimeMillis {
            for (lvlNum in benchmarkLevels) {
                val spec = LevelGenerator.generateLevel(lvlNum)
                assertTrue(spec.solutionSequence.isNotEmpty())
            }
        }
        val avgMs = elapsedMs.toDouble() / benchmarkLevels.size
        assertTrue(
            "Average generation time (${avgMs}ms) is too slow for smooth mobile gameplay",
            avgMs < 500.0
        )
    }

    @Test
    fun dailyChallengesAreSolvableAndDeterministic() {
        val sampleDates = listOf("2026-11-22", "2026-11-23", "2026-12-01", "2027-01-15", "2027-06-30")
        for (date in sampleDates) {
            val daily = LevelGenerator.generateDailyLevel(date)
            assertTrue(daily.isDaily)
            assertEquals(date, daily.dailyDateKey)
            assertTrue("Daily $date must be solvable", PuzzleEngine.isSolvable(daily.arrows, daily.rows, daily.cols))
            assertEquals(daily.arrows, LevelGenerator.generateDailyLevel(date).arrows)
        }
    }

    @Test
    fun dailyChallengesFollowWeeklyDifficultyScheduleAndAntiRepeat() {
        // 2026-11-02 is Monday, 2026-11-08 is Sunday
        assertEquals(DifficultyTier.EASY, LevelGenerator.dailyDifficultyForDate("2026-11-02"))
        assertEquals("Easy", LevelGenerator.dailyDifficultyForDate("2026-11-02").dailyDisplayName)
        assertEquals(DifficultyTier.EASY, LevelGenerator.dailyDifficultyForDate("2026-11-03"))
        assertEquals(DifficultyTier.MEDIUM, LevelGenerator.dailyDifficultyForDate("2026-11-04"))
        assertEquals("Medium", LevelGenerator.dailyDifficultyForDate("2026-11-04").dailyDisplayName)
        assertEquals(DifficultyTier.MEDIUM, LevelGenerator.dailyDifficultyForDate("2026-11-05"))
        assertEquals(DifficultyTier.HARD, LevelGenerator.dailyDifficultyForDate("2026-11-06"))
        assertEquals("Hard", LevelGenerator.dailyDifficultyForDate("2026-11-06").dailyDisplayName)
        assertEquals(DifficultyTier.HARD, LevelGenerator.dailyDifficultyForDate("2026-11-07"))
        assertEquals(DifficultyTier.EXPERT, LevelGenerator.dailyDifficultyForDate("2026-11-08"))
        assertEquals("Expert", LevelGenerator.dailyDifficultyForDate("2026-11-08").dailyDisplayName)

        // Verify 30 consecutive days: monotonic challenge numbers, solvability, and no repeats in 14-day window
        val recentLayouts = ArrayDeque<List<ArrowTile>>()
        var prevChallengeNum = 0
        for (day in 1..30) {
            val dateKey = String.format("2026-11-%02d", day)
            val daily = LevelGenerator.generateDailyLevel(dateKey)
            assertTrue(daily.isDaily)
            assertTrue("Challenge number should increase monotonically", daily.levelNumber > prevChallengeNum)
            prevChallengeNum = daily.levelNumber

            assertTrue("Daily $dateKey must be solvable", PuzzleEngine.isSolvable(daily.arrows, daily.rows, daily.cols))
            val signature = daily.arrows
            assertFalse("Daily $dateKey repeated a layout within the 14-day window", recentLayouts.contains(signature))
            recentLayouts.addLast(signature)
            if (recentLayouts.size > 14) {
                recentLayouts.removeFirst()
            }
        }
    }

    @Test
    fun snakingBlockedAndValidMoveEvaluationWorksAccurately() {
        // Horizontal top arrow blocking a vertical L-shaped arrow below it
        val blocker = ArrowTile(
            id = 1,
            points = listOf(GridPoint(0, 0), GridPoint(0, 1), GridPoint(0, 2)),
            direction = Direction.RIGHT,
            color = ArrowColor.BLUE
        )
        val blockedArrow = ArrowTile(
            id = 2,
            points = listOf(GridPoint(3, 2), GridPoint(3, 1), GridPoint(2, 1)),
            direction = Direction.UP,
            color = ArrowColor.GREEN
        )
        val arrows = listOf(blocker, blockedArrow)

        // Tapping blocked arrow fails because (0,1) lies on its upward exit ray
        val blockedResult = PuzzleEngine.evaluateTap(arrows, rows = 5, cols = 5, targetId = 2)
        assertTrue(blockedResult is MoveResult.Blocked)
        val b = blockedResult as MoveResult.Blocked
        assertEquals(1, b.blocker.id)

        // Hint must recommend the unobstructed blocker (id = 1)
        val hint = PuzzleEngine.findHintArrow(arrows, rows = 5, cols = 5)
        assertNotNull(hint)
        assertEquals(1, hint!!.id)

        // Clearing blocker unblocks arrow 2
        val clearFirst = PuzzleEngine.evaluateTap(arrows, rows = 5, cols = 5, targetId = 1)
        assertTrue(clearFirst is MoveResult.Cleared)
        assertFalse((clearFirst as MoveResult.Cleared).isBoardComplete)

        val remaining = listOf(blockedArrow)
        val clearSecond = PuzzleEngine.evaluateTap(remaining, rows = 5, cols = 5, targetId = 2)
        assertTrue(clearSecond is MoveResult.Cleared)
        assertTrue((clearSecond as MoveResult.Cleared).isBoardComplete)
    }

    @Test
    fun starRatingCalculatesThreeTwoOneCorrectly() {
        assertEquals(3, PuzzleEngine.calculateStars(0))
        assertEquals(2, PuzzleEngine.calculateStars(1))
        assertEquals(2, PuzzleEngine.calculateStars(2))
        assertEquals(1, PuzzleEngine.calculateStars(3))
        assertEquals(1, PuzzleEngine.calculateStars(12))
    }

    @Test
    fun admobMonetizationFormatsAndImmediatePostLevelInterstitialWorkCorrectly() {
        val manager = com.example.data.ads.AdManager()
        assertEquals("ca-app-pub-7700773097020018/1409412750", manager.bannerUnitId())
        assertEquals("ca-app-pub-7700773097020018/4546838294", manager.interstitialUnitId())
        val expectedRewarded = "ca-app-pub-7700773097020018/8262722027"
        assertEquals(expectedRewarded, manager.rewardedUnitIdFor(com.example.data.ads.RewardedOfferType.REVIVE_HEARTS))
        assertEquals(expectedRewarded, manager.rewardedUnitIdFor(com.example.data.ads.RewardedOfferType.EXTRA_HINT))
        assertEquals(expectedRewarded, manager.rewardedUnitIdFor(com.example.data.ads.RewardedOfferType.BONUS_COINS))
        assertEquals(expectedRewarded, manager.rewardedUnitIdFor(com.example.data.ads.RewardedOfferType.DOUBLE_LEVEL_COINS))
        assertEquals(expectedRewarded, manager.rewardedUnitIdFor(com.example.data.ads.RewardedOfferType.DAILY_BONUS_COINS))
        assertFalse(manager.config.allowAdsDuringActiveGameplay)

        // Interstitial ad triggers immediately upon completing every level starting from Level 1
        assertTrue(manager.shouldShowPostLevelInterstitial(1, nowMillis = 100_000L))
        assertTrue(manager.shouldShowPostLevelInterstitial(2, nowMillis = 105_000L))
        assertTrue(manager.shouldShowPostLevelInterstitial(3, nowMillis = 110_000L))

        // Still triggers immediately after watching a rewarded ad when a level finishes
        manager.recordRewardedAdWatched(nowMillis = 112_000L)
        assertTrue(manager.shouldShowPostLevelInterstitial(4, nowMillis = 115_000L))
    }
}
