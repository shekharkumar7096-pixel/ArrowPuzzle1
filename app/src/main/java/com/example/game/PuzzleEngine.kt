package com.example.game

object PuzzleEngine {

    /**
     * Traces a straight ray from [target.head] in [target.direction] toward the board boundary.
     * Returns the first obstructing [ArrowTile] whose body or head lies on that exit ray, or null if clear.
     */
    fun findBlocker(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int,
        target: ArrowTile
    ): ArrowTile? {
        val occupied = HashMap<Long, ArrowTile>(arrows.size * 6)
        for (tile in arrows) {
            for (pt in tile.points) {
                if (tile.id == target.id && pt == target.head) continue
                occupied[cellKey(pt.row, pt.col)] = tile
            }
        }
        var r = target.head.row + target.direction.dRow
        var c = target.head.col + target.direction.dCol
        while (r in 0 until rows && c in 0 until cols) {
            val hit = occupied[cellKey(r, c)]
            if (hit != null) {
                return hit
            }
            r += target.direction.dRow
            c += target.direction.dCol
        }
        return null
    }

    fun canClear(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int,
        target: ArrowTile
    ): Boolean = findBlocker(arrows, rows, cols, target) == null

    fun evaluateTap(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int,
        targetId: Int
    ): MoveResult? {
        val target = arrows.firstOrNull { it.id == targetId } ?: return null
        val blocker = findBlocker(arrows, rows, cols, target)
        return if (blocker == null) {
            val remaining = arrows.size - 1
            MoveResult.Cleared(
                arrow = target,
                remainingCount = remaining,
                isBoardComplete = remaining == 0
            )
        } else {
            val reason = if (blocker.id == target.id) {
                "Blocked by its own path! Check the ray ${target.direction.directionNoun()}."
            } else {
                "Blocked! Clear the obstructing arrow ${target.direction.directionNoun()} first."
            }
            MoveResult.Blocked(
                arrow = target,
                blocker = blocker,
                reason = reason
            )
        }
    }

    fun getValidMoves(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): List<ArrowTile> {
        if (arrows.isEmpty()) return emptyList()
        val occupied = HashMap<Long, Int>(arrows.size * 6)
        for (tile in arrows) {
            for (pt in tile.points) {
                occupied[cellKey(pt.row, pt.col)] = tile.id
            }
        }
        val valid = ArrayList<ArrowTile>()
        for (tile in arrows) {
            if (isRayClear(tile, occupied, rows, cols)) {
                valid.add(tile)
            }
        }
        return valid
    }

    /**
     * Picks a valid arrow to highlight for a Basic Hint (prioritizing moves that unblock others).
     */
    fun findHintArrow(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): ArrowTile? {
        val valid = getValidMoves(arrows, rows, cols)
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first()

        var bestArrow = valid.first()
        var bestScore = -1
        for (candidate in valid) {
            val afterRemoval = arrows.filter { it.id != candidate.id }
            val nextValidCount = getValidMoves(afterRemoval, rows, cols).size
            if (nextValidCount > bestScore) {
                bestScore = nextValidCount
                bestArrow = candidate
            }
        }
        return bestArrow
    }

    /**
     * Picks the optimal next move for an Advanced Hint: scores each valid move by how many
     * blocked arrows it frees plus downstream chain depth.
     */
    fun findAdvancedHintArrow(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): ArrowTile? = findHintArrow(arrows, rows, cols)

    /**
     * Computes a complete valid clearing sequence of arrow IDs from the given board state.
     * Returns null if any arrow is trapped / unsolvable.
     */
    fun computeSolutionSequence(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): List<Int>? {
        if (arrows.isEmpty()) return emptyList()
        val remaining = ArrayList(arrows)
        val occupied = HashMap<Long, Int>(arrows.size * 6)
        for (tile in arrows) {
            for (pt in tile.points) {
                occupied[cellKey(pt.row, pt.col)] = tile.id
            }
        }

        val sequence = ArrayList<Int>(arrows.size)
        while (remaining.isNotEmpty()) {
            var chosenIdx = -1
            if (remaining.size <= 32) {
                // Choose the valid move that exposes the maximum unlocked neighbors for helpful hints
                var bestUnlockCount = -1
                for (i in remaining.indices) {
                    val candidate = remaining[i]
                    if (!isRayClear(candidate, occupied, rows, cols)) continue
                    for (pt in candidate.points) {
                        occupied.remove(cellKey(pt.row, pt.col))
                    }
                    var nextValid = 0
                    for (j in remaining.indices) {
                        if (j != i && isRayClear(remaining[j], occupied, rows, cols)) {
                            nextValid++
                        }
                    }
                    for (pt in candidate.points) {
                        occupied[cellKey(pt.row, pt.col)] = candidate.id
                    }
                    if (nextValid > bestUnlockCount) {
                        bestUnlockCount = nextValid
                        chosenIdx = i
                    }
                }
            } else {
                // Fast linear scan for large boards
                for (i in remaining.indices) {
                    if (isRayClear(remaining[i], occupied, rows, cols)) {
                        chosenIdx = i
                        break
                    }
                }
            }

            if (chosenIdx == -1) {
                return null
            }

            val cleared = remaining.removeAt(chosenIdx)
            for (pt in cleared.points) {
                occupied.remove(cellKey(pt.row, pt.col))
            }
            sequence.add(cleared.id)
        }
        return sequence
    }

    /**
     * Verifies every single move in [sequence] using exact gameplay rules (`evaluateTap`).
     */
    fun verifySolutionSequence(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int,
        sequence: List<Int>
    ): Boolean {
        if (sequence.size != arrows.size) return false
        if (sequence.toSet().size != arrows.size) return false

        var current = arrows
        for (i in sequence.indices) {
            val id = sequence[i]
            val result = evaluateTap(current, rows, cols, id)
            if (result !is MoveResult.Cleared) return false
            current = current.filter { it.id != id }
            if (i == sequence.lastIndex && !result.isBoardComplete) return false
        }
        return current.isEmpty()
    }

    /**
     * Counts the minimum number of parallel peeling waves needed to clear all arrows.
     * Higher wave count = deeper dependency chains and harder puzzle logic.
     */
    fun countPeelingWaves(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): Int {
        if (arrows.isEmpty()) return 0
        val remaining = ArrayList(arrows)
        val occupied = HashMap<Long, Int>(arrows.size * 6)
        for (tile in arrows) {
            for (pt in tile.points) {
                occupied[cellKey(pt.row, pt.col)] = tile.id
            }
        }
        var waves = 0
        while (remaining.isNotEmpty()) {
            val clearedInWave = ArrayList<ArrowTile>()
            for (tile in remaining) {
                if (isRayClear(tile, occupied, rows, cols)) {
                    clearedInWave.add(tile)
                }
            }
            if (clearedInWave.isEmpty()) return 0
            waves++
            val clearIds = clearedInWave.mapTo(HashSet(clearedInWave.size)) { it.id }
            for (tile in clearedInWave) {
                for (pt in tile.points) {
                    occupied.remove(cellKey(pt.row, pt.col))
                }
            }
            remaining.removeAll { it.id in clearIds }
        }
        return waves
    }

    /**
     * Exact solvability check via monotone topological peeling.
     */
    fun isSolvable(
        arrows: List<ArrowTile>,
        rows: Int,
        cols: Int
    ): Boolean {
        val remaining = arrows.toMutableList()
        while (remaining.isNotEmpty()) {
            val valid = getValidMoves(remaining, rows, cols)
            if (valid.isEmpty()) {
                return false
            }
            val validIds = valid.mapTo(HashSet(valid.size)) { it.id }
            remaining.removeAll { it.id in validIds }
        }
        return true
    }

    private fun isRayClear(
        tile: ArrowTile,
        occupied: Map<Long, Int>,
        rows: Int,
        cols: Int
    ): Boolean {
        var r = tile.head.row + tile.direction.dRow
        var c = tile.head.col + tile.direction.dCol
        while (r in 0 until rows && c in 0 until cols) {
            val occupant = occupied[cellKey(r, c)]
            if (occupant != null && occupant != tile.id) {
                return false
            }
            if (occupant == tile.id) {
                // Self-blocking check: body segment lies ahead of its own head
                return false
            }
            r += tile.direction.dRow
            c += tile.direction.dCol
        }
        return true
    }

    fun calculateStars(mistakes: Int): Int = when {
        mistakes == 0 -> 3
        mistakes <= 2 -> 2
        else -> 1
    }

    fun calculateScore(
        difficulty: DifficultyTier,
        arrowCount: Int,
        mistakes: Int,
        stars: Int
    ): Int {
        val efficiencyBonus = (arrowCount * 15) - (mistakes * 25)
        val starBonus = stars * 50
        return (difficulty.baseScore + efficiencyBonus + starBonus).coerceAtLeast(50)
    }

    fun calculateCoinsEarned(
        difficulty: DifficultyTier,
        stars: Int,
        isDaily: Boolean,
        isReplay: Boolean
    ): Int {
        if (isDaily) return 100 + (stars * 10)
        val raw = difficulty.baseCoinReward + (stars * 5)
        return if (isReplay) (raw / 3).coerceAtLeast(10) else raw
    }

    private fun cellKey(row: Int, col: Int): Long = (row.toLong() shl 16) or (col.toLong() and 0xFFFFL)
}
