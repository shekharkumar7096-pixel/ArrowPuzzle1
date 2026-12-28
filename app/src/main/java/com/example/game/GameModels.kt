package com.example.game

enum class Direction(val dRow: Int, val dCol: Int, val label: String) {
    UP(-1, 0, "upward"),
    DOWN(1, 0, "downward"),
    LEFT(0, -1, "to the left"),
    RIGHT(0, 1, "to the right");

    fun directionNoun(): String = when (this) {
        UP -> "above"
        DOWN -> "below"
        LEFT -> "to the left"
        RIGHT -> "to the right"
    }

    fun opposite(): Direction = when (this) {
        UP -> DOWN
        DOWN -> UP
        LEFT -> RIGHT
        RIGHT -> LEFT
    }
}

enum class ArrowColor(val label: String) {
    NAVY("Navy"),
    BLUE("Blue"),
    GREEN("Green"),
    YELLOW("Yellow"),
    RED("Red"),
    PURPLE("Purple")
}

enum class PuzzlePattern(val displayName: String) {
    SPIRAL("Spiral Arrow"),
    CROSS("Cross Arrow"),
    MAZE("Maze Arrow"),
    REVERSE_DIRECTION("Reverse Direction"),
    INTERLOCKING("Interlocking Arrow"),
    MULTI_LAYER("Multi-Layer Arrow"),
    COMPLEX_EXIT("Complex Exit"),
    EXTREME_BLOCKED("Extreme Blocked Path")
}

enum class HintTier(val displayName: String, val coinCost: Int) {
    BASIC("Basic Hint", 50),
    ADVANCED("Advanced Hint", 75),
    SOLUTION("Solution Hint", 150)
}

enum class DifficultyTier(
    val displayName: String,
    val dailyDisplayName: String,
    val levelRange: IntRange,
    val rangeLabel: String,
    val baseCoinReward: Int,
    val baseScore: Int,
    val isMainLevelTier: Boolean = true
) {
    // Daily Challenge Monday–Thursday easy/medium tiers
    EASY("Easy", "Easy", 1..0, "Daily", 30, 180, isMainLevelTier = false),
    MEDIUM("Medium", "Medium", 1..0, "Daily", 45, 280, isMainLevelTier = false),

    // Unlimited Hard Level System progression (Levels 1 .. infinity)
    HARD("Hard", "Hard", 1..10, "1–10", 35, 220, isMainLevelTier = true),
    VERY_HARD("Very Hard", "Very Hard", 11..50, "11–50", 45, 320, isMainLevelTier = true),
    EXPERT("Expert", "Expert", 51..100, "51–100", 60, 460, isMainLevelTier = true),
    MASTER("Master", "Master", 101..250, "101–250", 75, 620, isMainLevelTier = true),
    EXTREME("Extreme", "Extreme", 251..500, "251–500", 95, 820, isMainLevelTier = true),
    INSANE("Insane", "Insane", 501..1000, "501–1000", 120, 1080, isMainLevelTier = true),
    ADVANCED_EXTREME("Advanced Extreme", "Advanced Extreme", 1001..Int.MAX_VALUE, "1001+", 150, 1400, isMainLevelTier = true);

    companion object {
        val mainLevelTiers: List<DifficultyTier>
            get() = entries.filter { it.isMainLevelTier }

        fun forLevel(levelNumber: Int): DifficultyTier = when {
            levelNumber <= 10 -> HARD
            levelNumber <= 50 -> VERY_HARD
            levelNumber <= 100 -> EXPERT
            levelNumber <= 250 -> MASTER
            levelNumber <= 500 -> EXTREME
            levelNumber <= 1000 -> INSANE
            else -> ADVANCED_EXTREME
        }
    }
}

data class GridPoint(
    val row: Int,
    val col: Int
)

/**
 * A multi-cell snaking arrow path on the grid.
 * [points] is ordered from tail -> ... -> head (at least 2 points).
 * [direction] is the exit direction at the head (points.last()).
 */
data class ArrowTile(
    val id: Int,
    val points: List<GridPoint>,
    val direction: Direction,
    val color: ArrowColor = ArrowColor.NAVY
) {
    val head: GridPoint get() = points.last()
    val tail: GridPoint get() = points.first()
}

data class LevelSpec(
    val levelNumber: Int,
    val rows: Int,
    val cols: Int,
    val arrows: List<ArrowTile>,
    val difficulty: DifficultyTier,
    val pattern: PuzzlePattern = PuzzlePattern.INTERLOCKING,
    val solutionSequence: List<Int> = emptyList(),
    val isDaily: Boolean = false,
    val dailyDateKey: String? = null
)

data class GameMoveSnapshot(
    val arrows: List<ArrowTile>,
    val movesCount: Int,
    val mistakesCount: Int,
    val heartsRemaining: Int,
    val blockedArrowIds: Set<Int>
)

sealed interface MoveResult {
    data class Cleared(
        val arrow: ArrowTile,
        val remainingCount: Int,
        val isBoardComplete: Boolean
    ) : MoveResult

    data class Blocked(
        val arrow: ArrowTile,
        val blocker: ArrowTile,
        val reason: String
    ) : MoveResult
}

data class StreakMilestoneReward(
    val days: Int,
    val coins: Int,
    val id: String = "daily_streak_$days"
)

data class LevelCompletionSummary(
    val levelNumber: Int,
    val isDaily: Boolean,
    val dailyDateKey: String?,
    val stars: Int,
    val coinsEarned: Int,
    val score: Int,
    val moves: Int,
    val mistakes: Int,
    val initialLevel: LevelSpec,
    val bonusClaimed: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val dailyChallengeNumber: Int = levelNumber,
    val isFirstDailyCompletion: Boolean = false,
    val dailyRewardPendingClaim: Boolean = false,
    val dailyRewardClaimed: Boolean = false,
    val dailyRewardBlockedReason: String? = null,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val unlockedMilestones: List<StreakMilestoneReward> = emptyList()
)
