package com.example.game

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

object LevelGenerator {

    const val INITIAL_VISIBLE_LEVELS = 500
    private const val DAILY_EPOCH_DATE = "2026-11-01"
    private const val RECENT_DEDUP_WINDOW_DAYS = 14
    private const val CACHE_CAPACITY = 16

    // Small bounded LRU cache so replaying/restarting a level is instant without holding many levels in RAM
    private val levelCacheLock = Any()
    private val levelCache = object : LinkedHashMap<Int, LevelSpec>(CACHE_CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, LevelSpec>?): Boolean {
            return size > CACHE_CAPACITY
        }
    }

    fun generateLevel(levelNumber: Int): LevelSpec {
        val clamped = levelNumber.coerceAtLeast(1)
        synchronized(levelCacheLock) {
            levelCache[clamped]?.let { return it }
        }

        val spec = generateLevelUncached(clamped, checkRecentDuplicates = true)
        synchronized(levelCacheLock) {
            levelCache[clamped] = spec
        }
        return spec
    }

    private fun generateLevelUncached(
        levelNumber: Int,
        checkRecentDuplicates: Boolean
    ): LevelSpec {
        val difficulty = DifficultyTier.forLevel(levelNumber)
        val config = configForLevel(levelNumber)
        val patterns = PuzzlePattern.entries
        val primaryPattern = patterns[abs((splitMix64(levelNumber.toLong() * 0x9E3779B97F4A7C15uL.toLong()) % patterns.size).toInt())]
        val secondaryPattern = patterns[(primaryPattern.ordinal + 1 + (levelNumber % (patterns.size - 1))) % patterns.size]

        val recentSignatures: Set<List<Pair<List<GridPoint>, Direction>>> = if (checkRecentDuplicates && levelNumber > 1) {
            val start = (levelNumber - 3).coerceAtLeast(1)
            (start until levelNumber).mapTo(HashSet(3)) { prev ->
                val cached = synchronized(levelCacheLock) { levelCache[prev] }
                val prevSpec = cached ?: generateLevelUncached(prev, checkRecentDuplicates = false)
                prevSpec.arrows.map { it.points to it.direction }
            }
        } else {
            emptySet()
        }

        val baseSeed = splitMix64(levelNumber.toLong() * 0x9E3779B97F4A7C15uL.toLong() + 0xBF58476D1CE4E5B9uL.toLong())
        var chosenSpec: LevelSpec? = null

        for (salt in 0 until 4) {
            val seed = splitMix64(baseSeed xor (salt.toLong() * 0xD6E8FEB86659FD93uL.toLong()))
            val (arrows, solution) = generateVerifiedProceduralArrows(
                rows = config.rows,
                cols = config.cols,
                targetArrowCount = config.targetArrows,
                minRequiredArrows = config.minRequiredArrows,
                minPathLen = config.minLen,
                maxPathLen = config.maxLen,
                organicMask = config.organicMask,
                primaryPattern = primaryPattern,
                secondaryPattern = secondaryPattern,
                hotspotWeight = config.hotspotWeight,
                minPeelWaves = config.minPeelWaves,
                baseSeed = seed
            )
            val candidateSpec = LevelSpec(
                levelNumber = levelNumber,
                rows = config.rows,
                cols = config.cols,
                arrows = arrows,
                difficulty = difficulty,
                pattern = primaryPattern,
                solutionSequence = solution
            )
            chosenSpec = candidateSpec
            val sig = arrows.map { it.points to it.direction }
            if (sig !in recentSignatures) {
                break
            }
        }

        return chosenSpec!!
    }

    fun dailyChallengeNumber(dateKey: String): Int {
        val epochMillis = parseDateUtcMillis(DAILY_EPOCH_DATE)
        val targetMillis = parseDateUtcMillis(dateKey)
        val diffDays = ((targetMillis - epochMillis) / 86_400_000L).toInt()
        return (diffDays + 1).coerceAtLeast(1)
    }

    fun dailyDifficultyForDate(dateKey: String): DifficultyTier {
        val cal = parseDateUtcCalendar(dateKey)
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY, Calendar.TUESDAY -> DifficultyTier.EASY
            Calendar.WEDNESDAY, Calendar.THURSDAY -> DifficultyTier.MEDIUM
            Calendar.FRIDAY, Calendar.SATURDAY -> DifficultyTier.HARD
            Calendar.SUNDAY -> DifficultyTier.EXPERT
            else -> DifficultyTier.MEDIUM
        }
    }

    fun dailyDayOfWeekName(dateKey: String): String {
        val cal = parseDateUtcCalendar(dateKey)
        return when (cal.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "Monday"
            Calendar.TUESDAY -> "Tuesday"
            Calendar.WEDNESDAY -> "Wednesday"
            Calendar.THURSDAY -> "Thursday"
            Calendar.FRIDAY -> "Friday"
            Calendar.SATURDAY -> "Saturday"
            Calendar.SUNDAY -> "Sunday"
            else -> "Today"
        }
    }

    fun generateDailyLevel(dateKey: String): LevelSpec {
        return generateDailyLevelInternal(dateKey = dateKey, avoidRecentRepeats = true)
    }

    private fun generateDailyLevelInternal(
        dateKey: String,
        avoidRecentRepeats: Boolean
    ): LevelSpec {
        val difficulty = dailyDifficultyForDate(dateKey)
        val challengeNumber = dailyChallengeNumber(dateKey)
        val hash = dateKey.fold(1125899906842597L) { acc, ch -> acc * 31L + ch.code.toLong() }
        val variant = abs((hash % 6).toInt())
        val patterns = PuzzlePattern.entries
        val primaryPattern = patterns[abs((hash % patterns.size).toInt())]
        val secondaryPattern = patterns[(primaryPattern.ordinal + 2) % patterns.size]

        val config = when (difficulty) {
            DifficultyTier.EASY -> {
                val size = 9 + (variant % 2)
                val target = 18 + (variant % 4) * 2
                LevelConfig(size, size, target, (target * 2) / 3, 3, 8, (variant % 3 == 0), hotspotWeight = 14, minPeelWaves = 3)
            }
            DifficultyTier.MEDIUM -> {
                val size = 11 + (variant % 2)
                val target = 28 + (variant % 4) * 2
                LevelConfig(size, size, target, (target * 2) / 3, 3, 10, (variant % 3 == 1), hotspotWeight = 16, minPeelWaves = 4)
            }
            DifficultyTier.HARD,
            DifficultyTier.VERY_HARD -> {
                val size = 13 + (variant % 2)
                val target = 38 + (variant % 4) * 2
                LevelConfig(size, size, target, (target * 2) / 3, 3, 12, (variant % 2 == 0), hotspotWeight = 18, minPeelWaves = 5)
            }
            DifficultyTier.EXPERT,
            DifficultyTier.MASTER,
            DifficultyTier.EXTREME,
            DifficultyTier.INSANE,
            DifficultyTier.ADVANCED_EXTREME -> {
                val size = 15 + (variant % 2)
                val target = 48 + (variant % 4) * 2
                LevelConfig(size, size, target, (target * 2) / 3, 3, 14, (variant % 2 == 1), hotspotWeight = 20, minPeelWaves = 6)
            }
        }

        val recentSignatures: Set<List<Pair<List<GridPoint>, Direction>>> = if (avoidRecentRepeats) {
            (1..RECENT_DEDUP_WINDOW_DAYS).mapTo(HashSet()) { offset ->
                val prevKey = shiftDateKeyUtc(dateKey, -offset)
                generateDailyLevelInternal(prevKey, avoidRecentRepeats = false).arrows.map { it.points to it.direction }
            }
        } else {
            emptySet()
        }

        var chosenArrows: List<ArrowTile> = emptyList()
        var chosenSolution: List<Int> = emptyList()
        for (salt in 0 until 8) {
            val seed = splitMix64(hash xor 0x5A3C9F12L xor (salt.toLong() * 0x9E3779B97F4A7C15uL.toLong()))
            val (candidate, solution) = generateVerifiedProceduralArrows(
                rows = config.rows,
                cols = config.cols,
                targetArrowCount = config.targetArrows,
                minRequiredArrows = config.minRequiredArrows,
                minPathLen = config.minLen,
                maxPathLen = config.maxLen,
                organicMask = config.organicMask,
                primaryPattern = primaryPattern,
                secondaryPattern = secondaryPattern,
                hotspotWeight = config.hotspotWeight,
                minPeelWaves = config.minPeelWaves,
                baseSeed = seed
            )
            chosenArrows = candidate
            chosenSolution = solution
            val sig = candidate.map { it.points to it.direction }
            if (sig !in recentSignatures) {
                break
            }
        }

        return LevelSpec(
            levelNumber = challengeNumber,
            rows = config.rows,
            cols = config.cols,
            arrows = chosenArrows,
            difficulty = difficulty,
            pattern = primaryPattern,
            solutionSequence = chosenSolution,
            isDaily = true,
            dailyDateKey = dateKey
        )
    }

    private fun shiftDateKeyUtc(dateKey: String, daysOffset: Int): String {
        val cal = parseDateUtcCalendar(dateKey)
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(cal.time)
    }

    private fun parseDateUtcMillis(dateKey: String): Long = parseDateUtcCalendar(dateKey).timeInMillis

    private fun parseDateUtcCalendar(dateKey: String): Calendar {
        val utc = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc, Locale.US)
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = utc
            isLenient = false
        }
        val parsed = runCatching { sdf.parse(dateKey) }.getOrNull()
        if (parsed != null) {
            cal.time = parsed
        }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    private fun splitMix64(input: Long): Long {
        var z = input + 0x9E3779B97F4A7C15uL.toLong()
        z = (z xor (z ushr 30)) * 0xBF58476D1CE4E5B9uL.toLong()
        z = (z xor (z ushr 27)) * 0x94D049BB133111EBuL.toLong()
        return z xor (z ushr 31)
    }

    private data class LevelConfig(
        val rows: Int,
        val cols: Int,
        val targetArrows: Int,
        val minRequiredArrows: Int,
        val minLen: Int,
        val maxLen: Int,
        val organicMask: Boolean,
        val hotspotWeight: Int,
        val minPeelWaves: Int
    )

    private fun configForLevel(level: Int): LevelConfig = when {
        // Levels 1–10: Hard from the very start, clean 7x7..9x9 tightly interlocked puzzles
        level <= 10 -> {
            val t = (level - 1) / 9.0
            val size = (7 + (t * 2.2).toInt()).coerceIn(7, 9)
            val arrows = (13 + (t * 9).toInt()).coerceIn(13, 22)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 3) / 4,
                minLen = if (level <= 3) 2 else 3,
                maxLen = (6 + (t * 2).toInt()).coerceIn(6, 8),
                organicMask = false,
                hotspotWeight = 16,
                minPeelWaves = 3
            )
        }
        // Levels 11–50: Very Hard (8x8..11x11, 22..34 arrows, stronger bottlenecking)
        level <= 50 -> {
            val t = (level - 11) / 39.0
            val size = (8 + (t * 3.1).toInt()).coerceIn(8, 11)
            val arrows = (22 + (t * 12).toInt()).coerceIn(22, 34)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 3) / 4,
                minLen = 3,
                maxLen = (8 + (t * 2).toInt()).coerceIn(8, 10),
                organicMask = (level % 5 == 0),
                hotspotWeight = 18,
                minPeelWaves = 4
            )
        }
        // Levels 51–100: Expert (10x10..12x12, 32..44 arrows)
        level <= 100 -> {
            val t = (level - 51) / 49.0
            val size = (10 + (t * 2.4).toInt()).coerceIn(10, 12)
            val arrows = (32 + (t * 12).toInt()).coerceIn(32, 44)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 2) / 3,
                minLen = 3,
                maxLen = 11,
                organicMask = (level % 4 == 0),
                hotspotWeight = 20,
                minPeelWaves = 5
            )
        }
        // Levels 101–250: Master (11x11..14x14, 42..56 arrows)
        level <= 250 -> {
            val t = (level - 101) / 149.0
            val size = (11 + (t * 3.1).toInt()).coerceIn(11, 14)
            val arrows = (42 + (t * 14).toInt()).coerceIn(42, 56)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 2) / 3,
                minLen = 3,
                maxLen = 12,
                organicMask = (level % 3 == 1),
                hotspotWeight = 22,
                minPeelWaves = 6
            )
        }
        // Levels 251–500: Extreme (13x13..16x16, 52..68 arrows)
        level <= 500 -> {
            val t = (level - 251) / 249.0
            val size = (13 + (t * 3.1).toInt()).coerceIn(13, 16)
            val arrows = (52 + (t * 16).toInt()).coerceIn(52, 68)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 2) / 3,
                minLen = 3,
                maxLen = 13,
                organicMask = (level % 3 == 0),
                hotspotWeight = 24,
                minPeelWaves = 7
            )
        }
        // Levels 501–1000: Insane (14x14..17x17, 62..78 arrows)
        level <= 1000 -> {
            val t = (level - 501) / 499.0
            val size = (14 + (t * 3.1).toInt()).coerceIn(14, 17)
            val arrows = (62 + (t * 16).toInt()).coerceIn(62, 78)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 2) / 3,
                minLen = 3,
                maxLen = 15,
                organicMask = (level % 2 == 0),
                hotspotWeight = 26,
                minPeelWaves = 8
            )
        }
        // Levels 1001+: Advanced Extreme — board capped at 18x18 for mobile touch clarity while
        // density, path length, hotspot pressure, and dependency depth scale continuously forever.
        else -> {
            val endlessOffset = level - 1001
            val wave = endlessOffset % 100
            val cycle = (endlessOffset / 100).coerceAtMost(12)
            val t = wave / 99.0
            val size = (15 + (t * 3.1).toInt()).coerceIn(15, 18)
            val arrows = (68 + (t * 20).toInt() + cycle).coerceIn(68, 96)
            LevelConfig(
                rows = size,
                cols = size,
                targetArrows = arrows,
                minRequiredArrows = (arrows * 2) / 3,
                minLen = 3,
                maxLen = (14 + (cycle / 3)).coerceIn(14, 17),
                organicMask = (level % 2 == 1),
                hotspotWeight = (28 + cycle).coerceAtMost(40),
                minPeelWaves = (9 + (cycle / 3)).coerceAtMost(14)
            )
        }
    }

    private fun generateVerifiedProceduralArrows(
        rows: Int,
        cols: Int,
        targetArrowCount: Int,
        minRequiredArrows: Int,
        minPathLen: Int,
        maxPathLen: Int,
        organicMask: Boolean,
        primaryPattern: PuzzlePattern,
        secondaryPattern: PuzzlePattern,
        hotspotWeight: Int,
        minPeelWaves: Int,
        baseSeed: Long
    ): Pair<List<ArrowTile>, List<Int>> {
        var bestArrows: List<ArrowTile> = emptyList()
        var bestSolution: List<Int> = emptyList()
        var bestQuality = -1

        for (attempt in 0 until 6) {
            val attemptSeed = splitMix64(baseSeed + attempt.toLong() * 0x517CC1B727220A95L)
            val candidate = generateGuaranteedSolvableSnakingArrows(
                rows = rows,
                cols = cols,
                targetArrowCount = targetArrowCount,
                minPathLen = minPathLen,
                maxPathLen = maxPathLen,
                organicMask = organicMask,
                primaryPattern = primaryPattern,
                secondaryPattern = secondaryPattern,
                hotspotWeight = hotspotWeight,
                seed = attemptSeed
            )
            if (candidate.isEmpty()) continue

            val solution = PuzzleEngine.computeSolutionSequence(candidate, rows, cols) ?: continue
            if (!PuzzleEngine.verifySolutionSequence(candidate, rows, cols, solution)) continue

            val waves = PuzzleEngine.countPeelingWaves(candidate, rows, cols)
            val quality = (waves * 100) + candidate.size
            if (quality > bestQuality) {
                bestQuality = quality
                bestArrows = candidate
                bestSolution = solution
            }
            if (candidate.size >= minRequiredArrows && waves >= minPeelWaves) {
                return candidate to solution
            }
        }

        if (bestArrows.isNotEmpty()) {
            return bestArrows to bestSolution
        }

        // Ultra-safe deterministic verified fallback
        for (fallbackAttempt in 0 until 4) {
            val fallbackSeed = splitMix64(baseSeed xor (fallbackAttempt.toLong() + 99L))
            val fallback = generateGuaranteedSolvableSnakingArrows(
                rows = rows,
                cols = cols,
                targetArrowCount = targetArrowCount,
                minPathLen = 2,
                maxPathLen = maxPathLen,
                organicMask = false,
                primaryPattern = PuzzlePattern.INTERLOCKING,
                secondaryPattern = PuzzlePattern.REVERSE_DIRECTION,
                hotspotWeight = hotspotWeight,
                seed = fallbackSeed
            )
            val sol = PuzzleEngine.computeSolutionSequence(fallback, rows, cols)
            if (fallback.isNotEmpty() && sol != null && PuzzleEngine.verifySolutionSequence(fallback, rows, cols, sol)) {
                return fallback to sol
            }
        }
        return bestArrows to bestSolution
    }

    /**
     * Pattern-Aware Inductive Reverse-Peeling Snaking Arrow Generator:
     * Places multi-cell orthogonal paths A_1, A_2, ..., A_k such that each newly placed arrow A_m
     * has an unobstructed exit ray from its head to the grid border against {A_1..A_{m-1}} AND
     * against its own body. Combining [primaryPattern] and [secondaryPattern] creates spiral,
     * cross, maze, reverse-direction, multi-layer, interlocking, complex-exit, and extreme-blocked
     * puzzles that remain 100% solvable.
     */
    private fun generateGuaranteedSolvableSnakingArrows(
        rows: Int,
        cols: Int,
        targetArrowCount: Int,
        minPathLen: Int,
        maxPathLen: Int,
        organicMask: Boolean,
        primaryPattern: PuzzlePattern,
        secondaryPattern: PuzzlePattern,
        hotspotWeight: Int,
        seed: Long
    ): List<ArrowTile> {
        val rng = Random(seed)
        val grid = Array(rows) { IntArray(cols) } // 0 = empty, >0 = arrow id, -1 = masked
        val blockerHotspot = Array(rows) { IntArray(cols) }
        val placed = ArrayList<ArrowTile>(targetArrowCount)
        val allDirs = Direction.entries.toTypedArray()
        val colorfulPalette = listOf(
            ArrowColor.BLUE,
            ArrowColor.GREEN,
            ArrowColor.YELLOW,
            ArrowColor.RED,
            ArrowColor.PURPLE
        )

        val centerR = (rows - 1) / 2.0
        val centerC = (cols - 1) / 2.0

        if (organicMask && rows >= 9 && cols >= 9) {
            val maxR = minOf(centerR, centerC) + 0.85
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    val dr = r - centerR
                    val dc = c - centerC
                    if (sqrt(dr * dr + dc * dc) > maxR) {
                        grid[r][c] = -1
                    }
                }
            }
        }

        fun isCellEmpty(r: Int, c: Int): Boolean {
            return r in 0 until rows && c in 0 until cols && grid[r][c] == 0
        }

        fun isRayClearOfExisting(headRow: Int, headCol: Int, dir: Direction): Set<Long>? {
            val rayCells = HashSet<Long>()
            var r = headRow + dir.dRow
            var c = headCol + dir.dCol
            while (r in 0 until rows && c in 0 until cols) {
                if (grid[r][c] > 0) return null
                rayCells.add(cellKey(r, c))
                r += dir.dRow
                c += dir.dCol
            }
            return rayCells
        }

        fun registerHotspots(head: GridPoint, dir: Direction) {
            var r = head.row + dir.dRow
            var c = head.col + dir.dCol
            while (r in 0 until rows && c in 0 until cols) {
                if (grid[r][c] != -1) {
                    blockerHotspot[r][c]++
                }
                r += dir.dRow
                c += dir.dCol
            }
        }

        fun patternScore(
            pattern: PuzzlePattern,
            r: Int,
            c: Int,
            dir: Direction,
            placedCount: Int
        ): Int {
            val dr = r - centerR
            val dc = c - centerC
            val edgeDist = when (dir) {
                Direction.UP -> r
                Direction.DOWN -> (rows - 1) - r
                Direction.LEFT -> c
                Direction.RIGHT -> (cols - 1) - c
            }
            return when (pattern) {
                PuzzlePattern.SPIRAL -> {
                    // Tangential clockwise tangent around board center
                    val tangentScore = when {
                        abs(dr) >= abs(dc) && dr < 0 && dir == Direction.RIGHT -> 18
                        abs(dr) >= abs(dc) && dr > 0 && dir == Direction.LEFT -> 18
                        abs(dc) > abs(dr) && dc > 0 && dir == Direction.DOWN -> 18
                        abs(dc) > abs(dr) && dc < 0 && dir == Direction.UP -> 18
                        else -> 0
                    }
                    tangentScore + edgeDist
                }
                PuzzlePattern.CROSS -> {
                    val onCrossAxis = abs(dr) <= 1.5 || abs(dc) <= 1.5
                    (if (onCrossAxis) 16 else 4) + edgeDist
                }
                PuzzlePattern.MAZE -> {
                    val interior = minOf(minOf(r, rows - 1 - r), minOf(c, cols - 1 - c))
                    interior * 4 + edgeDist * 2
                }
                PuzzlePattern.REVERSE_DIRECTION -> {
                    val prev = placed.lastOrNull()
                    val reverseMatch = if (prev != null && dir == prev.direction.opposite()) 20 else 0
                    reverseMatch + edgeDist * 2
                }
                PuzzlePattern.INTERLOCKING -> {
                    blockerHotspot[r][c] * 8 + edgeDist * 2
                }
                PuzzlePattern.MULTI_LAYER -> {
                    val distFromCenter = sqrt(dr * dr + dc * dc)
                    val targetRing = (placedCount.toDouble() / targetArrowCount.coerceAtLeast(1)) * minOf(centerR, centerC)
                    val ringProximity = (12 - (abs(distFromCenter - targetRing) * 3).toInt()).coerceAtLeast(0)
                    ringProximity + edgeDist
                }
                PuzzlePattern.COMPLEX_EXIT -> {
                    edgeDist * 5
                }
                PuzzlePattern.EXTREME_BLOCKED -> {
                    blockerHotspot[r][c] * 14 + edgeDist * 3
                }
            }
        }

        data class HeadCandidate(val row: Int, val col: Int, val direction: Direction, val rayCells: Set<Long>, val score: Int)

        var nextId = 1
        var failedAttempts = 0

        while (placed.size < targetArrowCount && failedAttempts < 24) {
            val candidates = ArrayList<HeadCandidate>()
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (grid[r][c] != 0) continue
                    for (dir in allDirs) {
                        val neckR = r - dir.dRow
                        val neckC = c - dir.dCol
                        if (!isCellEmpty(neckR, neckC)) continue

                        val rayCells = isRayClearOfExisting(r, c, dir) ?: continue
                        val neckKey = cellKey(neckR, neckC)
                        if (neckKey in rayCells) continue

                        val hotspotBonus = (blockerHotspot[r][c] + blockerHotspot[neckR][neckC]) * hotspotWeight
                        val activePattern = if (placed.size % 3 == 0) secondaryPattern else primaryPattern
                        val geomBonus = patternScore(activePattern, r, c, dir, placed.size)
                        val score = hotspotBonus + geomBonus + rng.nextInt(5)
                        candidates.add(HeadCandidate(r, c, dir, rayCells, score))
                    }
                }
            }

            if (candidates.isEmpty()) break

            candidates.sortByDescending { it.score }
            val topSlice = (candidates.size / 4).coerceIn(1, 10)
            val chosenHead = candidates[rng.nextInt(topSlice)]

            val desiredLen = rng.nextInt(minPathLen, maxPathLen + 1)
            val revPoints = ArrayList<GridPoint>(desiredLen)
            val usedKeys = HashSet<Long>(desiredLen * 2)

            val headPt = GridPoint(chosenHead.row, chosenHead.col)
            val neckPt = GridPoint(chosenHead.row - chosenHead.direction.dRow, chosenHead.col - chosenHead.direction.dCol)
            revPoints.add(headPt)
            revPoints.add(neckPt)
            usedKeys.add(cellKey(headPt.row, headPt.col))
            usedKeys.add(cellKey(neckPt.row, neckPt.col))

            var prevStepDir = Direction.entries.first {
                it.dRow == (neckPt.row - headPt.row) && it.dCol == (neckPt.col - headPt.col)
            }

            val turnWeight = when (primaryPattern) {
                PuzzlePattern.SPIRAL, PuzzlePattern.MAZE -> 12
                else -> 8
            }

            while (revPoints.size < desiredLen) {
                val curr = revPoints.last()
                val neighbors = ArrayList<Pair<GridPoint, Direction>>(4)
                for (d in allDirs) {
                    val nr = curr.row + d.dRow
                    val nc = curr.col + d.dCol
                    if (!isCellEmpty(nr, nc)) continue
                    val nKey = cellKey(nr, nc)
                    if (nKey in usedKeys) continue
                    if (nKey in chosenHead.rayCells) continue
                    neighbors.add(GridPoint(nr, nc) to d)
                }
                if (neighbors.isEmpty()) break

                var bestNeighbor: Pair<GridPoint, Direction> = neighbors[0]
                var secondBest: Pair<GridPoint, Direction>? = null
                var bestScore = Int.MIN_VALUE

                for (entry in neighbors) {
                    val pt = entry.first
                    val dir = entry.second
                    val turnBonus = if (dir != prevStepDir) turnWeight else 2
                    val blockBonus = blockerHotspot[pt.row][pt.col] * (hotspotWeight / 2).coerceAtLeast(6)
                    val emptyNeighbors = countEmptyNeighbors(grid, rows, cols, pt.row, pt.col)
                    val corridorScore = if (primaryPattern == PuzzlePattern.MAZE) (4 - emptyNeighbors) * 3 else emptyNeighbors
                    val s = turnBonus + blockBonus + corridorScore + rng.nextInt(5)
                    if (s > bestScore) {
                        secondBest = bestNeighbor
                        bestScore = s
                        bestNeighbor = entry
                    }
                }

                val picked = if (secondBest != null && rng.nextDouble() < 0.18) secondBest else bestNeighbor
                revPoints.add(picked.first)
                usedKeys.add(cellKey(picked.first.row, picked.first.col))
                prevStepDir = picked.second
            }

            if (revPoints.size < 2) {
                failedAttempts++
                continue
            }

            val id = nextId++
            val forwardPoints = revPoints.asReversed()
            for (pt in forwardPoints) {
                grid[pt.row][pt.col] = id
            }
            val color = colorfulPalette[(id - 1) % colorfulPalette.size]
            val arrow = ArrowTile(
                id = id,
                points = forwardPoints,
                direction = chosenHead.direction,
                color = color
            )
            placed.add(arrow)
            registerHotspots(headPt, chosenHead.direction)
            failedAttempts = 0
        }

        // Fill remaining tight gaps with 2-cell blocking arrows when density target isn't reached
        if (placed.size < targetArrowCount) {
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if (placed.size >= targetArrowCount) break
                    if (grid[r][c] != 0) continue
                    for (dir in allDirs) {
                        val neckR = r - dir.dRow
                        val neckC = c - dir.dCol
                        if (!isCellEmpty(neckR, neckC)) continue
                        val ray = isRayClearOfExisting(r, c, dir) ?: continue
                        if (cellKey(neckR, neckC) in ray) continue
                        val id = nextId++
                        grid[r][c] = id
                        grid[neckR][neckC] = id
                        val headPt = GridPoint(r, c)
                        placed.add(
                            ArrowTile(
                                id = id,
                                points = listOf(GridPoint(neckR, neckC), headPt),
                                direction = dir,
                                color = colorfulPalette[(id - 1) % colorfulPalette.size]
                            )
                        )
                        registerHotspots(headPt, dir)
                        break
                    }
                }
            }
        }

        return placed.mapIndexed { idx, tile -> tile.copy(id = idx + 1) }
    }

    private fun countEmptyNeighbors(grid: Array<IntArray>, rows: Int, cols: Int, r: Int, c: Int): Int {
        var count = 0
        if (r > 0 && grid[r - 1][c] == 0) count++
        if (r < rows - 1 && grid[r + 1][c] == 0) count++
        if (c > 0 && grid[r][c - 1] == 0) count++
        if (c < cols - 1 && grid[r][c + 1] == 0) count++
        return count
    }

    private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 16) or (col.toLong() and 0xFFFFL)
}
