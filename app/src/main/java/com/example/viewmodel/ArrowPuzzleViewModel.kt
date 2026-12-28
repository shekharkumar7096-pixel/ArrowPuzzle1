package com.example.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.GameSoundManager
import com.example.data.GameRepository
import com.example.data.HintSpendOutcome
import com.example.data.MilestoneDefinition
import com.example.data.StreakMilestoneDefinition
import com.example.data.ads.GameAdController
import com.example.data.ads.RewardedOfferType
import com.example.data.local.ArrowPuzzleDatabase
import com.example.data.local.DailyCompletionEntity
import com.example.data.local.LevelProgressEntity
import com.example.data.local.PlayerPreferences
import com.example.data.local.PreferencesManager
import com.example.game.ArrowTile
import com.example.game.DifficultyTier
import com.example.game.GameMoveSnapshot
import com.example.game.HintTier
import com.example.game.LevelCompletionSummary
import com.example.game.LevelGenerator
import com.example.game.LevelSpec
import com.example.game.MoveResult
import com.example.game.PuzzleEngine
import com.example.ui.theme.GameThemePalette
import com.example.ui.theme.GameThemes
import java.util.Calendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BlockedFeedback(
    val arrowId: Int,
    val blockerId: Int,
    val message: String,
    val nonce: Long = System.nanoTime()
)

data class ExitingArrow(
    val tile: ArrowTile,
    val key: Long = System.nanoTime()
)

data class GameplayUiState(
    val level: LevelSpec = LevelGenerator.generateLevel(1),
    val arrows: List<ArrowTile> = level.arrows,
    val exitingArrows: List<ExitingArrow> = emptyList(),
    val blockedArrowIds: Set<Int> = emptySet(),
    val movesCount: Int = 0,
    val mistakesCount: Int = 0,
    val heartsRemaining: Int = 3,
    val undoStack: List<GameMoveSnapshot> = emptyList(),
    val hintedArrowId: Int? = null,
    val hintFeedbackText: String? = null,
    val solutionHintSteps: Map<Int, Int> = emptyMap(),
    val activeHintTier: HintTier? = null,
    val blockedFeedback: BlockedFeedback? = null,
    val showPathGuide: Boolean = false,
    val isPaused: Boolean = false,
    val isCompleting: Boolean = false,
    val isGeneratingLevel: Boolean = false,
    val showInsufficientCoinsDialog: Boolean = false,
    val comboCount: Int = 0,
    val elapsedSeconds: Long = 0L
) {
    val remainingCount: Int get() = arrows.size
    val canUndo: Boolean get() = undoStack.isNotEmpty() && !isCompleting
    val isOutOfHearts: Boolean get() = heartsRemaining <= 0 && !isCompleting
    val currentProjectedStars: Int get() = PuzzleEngine.calculateStars(mistakesCount)
}

data class AppUiState(
    val preferences: PlayerPreferences = PlayerPreferences(),
    val levelProgress: Map<Int, LevelProgressEntity> = emptyMap(),
    val dailyCompletions: Map<String, DailyCompletionEntity> = emptyMap(),
    val activeTheme: GameThemePalette = GameThemes.ClassicBlue,
    val currentDateKey: String = GameRepository.todayDateKey(),
    val todayChallengeNumber: Int = LevelGenerator.dailyChallengeNumber(currentDateKey),
    val todayDailyDifficulty: DifficultyTier = LevelGenerator.dailyDifficultyForDate(currentDateKey),
    val dailyStreak: Int = 0,
    val bestDailyStreak: Int = 0,
    val totalStars: Int = 0,
    val completedLevelsCount: Int = 0,
    val isDailyRewardAvailableToday: Boolean = true,
    val isTodayDailyChallengeDone: Boolean = false,
    val isTodayDailyRewardClaimed: Boolean = false,
    val isClockTampered: Boolean = false,
    val streakMilestones: List<StreakMilestoneDefinition> = emptyList(),
    val milestones: List<MilestoneDefinition> = emptyList()
)

sealed interface RewardedAdUiState {
    data object Idle : RewardedAdUiState
    data class Loading(val offer: RewardedOfferType) : RewardedAdUiState
    data class Error(val offer: RewardedOfferType, val message: String) : RewardedAdUiState
}

sealed interface GameNavEvent {
    data class OpenLevelComplete(
        val summary: LevelCompletionSummary,
        val showInterstitial: Boolean = false
    ) : GameNavEvent
    data class ShowToast(val message: String) : GameNavEvent
}

class ArrowPuzzleViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ArrowPuzzleDatabase.getInstance(application)
    private val prefsManager = PreferencesManager(application)
    val repository = GameRepository(database.gameDao(), prefsManager)
    val soundManager = GameSoundManager(application)
    val adController = GameAdController(repository.adManager)

    private val _currentDateKey = MutableStateFlow(GameRepository.todayDateKey())
    private val _isClockTampered = MutableStateFlow(false)

    val appState: StateFlow<AppUiState> = combine(
        repository.preferences,
        repository.levelProgressMap,
        repository.dailyCompletionsMap,
        _currentDateKey,
        _isClockTampered
    ) { prefs, progressMap, dailyMap, today, clockTampered ->
        soundManager.soundEnabled = prefs.soundEnabled
        soundManager.musicEnabled = prefs.musicEnabled
        soundManager.vibrationEnabled = prefs.vibrationEnabled

        val completedCount = progressMap.values.count { it.isCompleted }
        val totalStars = progressMap.values.sumOf { it.stars }
        val currentStreak = GameRepository.calculateDailyStreak(dailyMap, today)
        val bestStreak = maxOf(
            prefs.dailyChallengeBestStreak,
            GameRepository.calculateBestDailyStreak(dailyMap, prefs.dailyChallengeBestStreak),
            currentStreak
        )
        val todayEntry = dailyMap[today]
        val todayRewardClaimed = (todayEntry?.rewardClaimed == true) ||
            (today in prefs.claimedDailyChallengeDates)

        AppUiState(
            preferences = prefs,
            levelProgress = progressMap,
            dailyCompletions = dailyMap,
            activeTheme = GameThemes.byId(prefs.selectedThemeId),
            currentDateKey = today,
            todayChallengeNumber = LevelGenerator.dailyChallengeNumber(today),
            todayDailyDifficulty = LevelGenerator.dailyDifficultyForDate(today),
            dailyStreak = currentStreak,
            bestDailyStreak = bestStreak,
            totalStars = totalStars,
            completedLevelsCount = completedCount,
            isDailyRewardAvailableToday = prefs.lastDailyRewardDate != today,
            isTodayDailyChallengeDone = todayEntry != null,
            isTodayDailyRewardClaimed = todayRewardClaimed,
            isClockTampered = clockTampered,
            streakMilestones = GameRepository.buildStreakMilestones(
                currentStreak = currentStreak,
                bestStreak = bestStreak,
                claimedStreakIds = prefs.claimedStreakMilestones
            ),
            milestones = GameRepository.buildMilestones(
                completedLevelsCount = completedCount,
                totalStars = totalStars,
                dailyCompletedCount = dailyMap.size,
                claimedIds = prefs.claimedMilestoneIds
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = AppUiState()
    )

    private val _gameplayState = MutableStateFlow(GameplayUiState())
    val gameplayState: StateFlow<GameplayUiState> = _gameplayState.asStateFlow()

    private val _lastCompletion = MutableStateFlow<LevelCompletionSummary?>(null)
    val lastCompletion: StateFlow<LevelCompletionSummary?> = _lastCompletion.asStateFlow()

    private val _showDailyRewardPopup = MutableStateFlow(false)
    val showDailyRewardPopup: StateFlow<Boolean> = _showDailyRewardPopup.asStateFlow()

    private val _activeRewardOffer = MutableStateFlow<RewardedOfferType?>(null)
    val activeRewardOffer: StateFlow<RewardedOfferType?> = _activeRewardOffer.asStateFlow()

    private val _rewardedAdState = MutableStateFlow<RewardedAdUiState>(RewardedAdUiState.Idle)
    val rewardedAdState: StateFlow<RewardedAdUiState> = _rewardedAdState.asStateFlow()

    private val _navEvents = MutableSharedFlow<GameNavEvent>(extraBufferCapacity = 4)
    val navEvents: SharedFlow<GameNavEvent> = _navEvents.asSharedFlow()

    private var completionJob: Job? = null
    private var gameplayTimerJob: Job? = null
    private var midnightWatcherJob: Job? = null
    private var levelLoadJob: Job? = null

    init {
        refreshCurrentDate()
        startMidnightWatcher()
    }

    fun refreshCurrentDate() {
        val today = GameRepository.todayDateKey()
        _currentDateKey.value = today
        viewModelScope.launch {
            val clockValid = repository.syncLocalDateAndValidateClock(today)
            _isClockTampered.value = !clockValid
            repository.syncStreakMetrics(appState.value.dailyCompletions, today)
        }
    }

    private fun startMidnightWatcher() {
        midnightWatcherJob?.cancel()
        midnightWatcherJob = viewModelScope.launch {
            while (true) {
                val now = Calendar.getInstance()
                val nextMidnight = Calendar.getInstance().apply {
                    timeInMillis = now.timeInMillis
                    add(Calendar.DAY_OF_YEAR, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 250)
                }
                val waitMillis = (nextMidnight.timeInMillis - now.timeInMillis).coerceIn(5_000L, 86_400_500L)
                delay(waitMillis)
                refreshCurrentDate()
            }
        }
    }

    fun initializeAds(context: Context) {
        adController.initializeAndPreload(context)
    }

    fun startLevel(levelNumber: Int) {
        levelLoadJob?.cancel()
        _gameplayState.update { it.copy(isGeneratingLevel = true, isCompleting = false) }
        levelLoadJob = viewModelScope.launch {
            val spec = withContext(Dispatchers.Default) {
                repository.getLevel(levelNumber)
            }
            loadLevelSpec(spec)
        }
    }

    fun startDailyChallenge(dateKey: String = _currentDateKey.value) {
        refreshCurrentDate()
        levelLoadJob?.cancel()
        _gameplayState.update { it.copy(isGeneratingLevel = true, isCompleting = false) }
        levelLoadJob = viewModelScope.launch {
            val spec = withContext(Dispatchers.Default) {
                repository.getDailyLevel(dateKey)
            }
            loadLevelSpec(spec)
        }
    }

    private fun loadLevelSpec(spec: LevelSpec) {
        completionJob?.cancel()
        completionJob = null
        gameplayTimerJob?.cancel()
        adController.preloadInterstitialAd(getApplication())
        _showDailyRewardPopup.value = false
        _gameplayState.value = GameplayUiState(
            level = spec,
            arrows = spec.arrows,
            exitingArrows = emptyList(),
            blockedArrowIds = emptySet(),
            movesCount = 0,
            mistakesCount = 0,
            heartsRemaining = 3,
            undoStack = emptyList(),
            hintedArrowId = null,
            hintFeedbackText = null,
            solutionHintSteps = emptyMap(),
            activeHintTier = null,
            blockedFeedback = null,
            showPathGuide = false,
            isPaused = false,
            isCompleting = false,
            isGeneratingLevel = false,
            showInsufficientCoinsDialog = false,
            comboCount = 0,
            elapsedSeconds = 0L
        )
        startGameplayTimer()
    }

    private fun startGameplayTimer() {
        gameplayTimerJob?.cancel()
        gameplayTimerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val state = _gameplayState.value
                if (!state.isPaused && !state.isCompleting && !state.isOutOfHearts && !state.isGeneratingLevel && _activeRewardOffer.value == null) {
                    _gameplayState.update { current ->
                        if (current.isPaused || current.isCompleting || current.isOutOfHearts || current.isGeneratingLevel) current
                        else current.copy(elapsedSeconds = current.elapsedSeconds + 1L)
                    }
                }
            }
        }
    }

    fun onArrowTapped(arrowId: Int) {
        val state = _gameplayState.value
        if (state.isPaused || state.isCompleting || state.isOutOfHearts) return

        val result = PuzzleEngine.evaluateTap(
            arrows = state.arrows,
            rows = state.level.rows,
            cols = state.level.cols,
            targetId = arrowId
        ) ?: return

        when (result) {
            is MoveResult.Cleared -> {
                val snapshot = GameMoveSnapshot(
                    arrows = state.arrows,
                    movesCount = state.movesCount,
                    mistakesCount = state.mistakesCount,
                    heartsRemaining = state.heartsRemaining,
                    blockedArrowIds = state.blockedArrowIds
                )
                val updatedArrows = state.arrows.filter { it.id != result.arrow.id }
                val exiting = ExitingArrow(tile = result.arrow)
                val nextCombo = state.comboCount + 1

                soundManager.playSlidePop(pitchStep = nextCombo)
                soundManager.vibrateLight()

                val nextSolutionSteps: Map<Int, Int>
                val nextHintId: Int?
                val nextHintText: String?
                val nextHintTier: HintTier?
                if (state.solutionHintSteps.isNotEmpty() && updatedArrows.isNotEmpty()) {
                    val recomputed = PuzzleEngine.computeSolutionSequence(
                        arrows = updatedArrows,
                        rows = state.level.rows,
                        cols = state.level.cols
                    )
                    if (recomputed != null && recomputed.isNotEmpty()) {
                        nextSolutionSteps = recomputed.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
                        nextHintId = recomputed.first()
                        nextHintText = "Solution Step 1/${recomputed.size}: Tap arrow #1"
                        nextHintTier = HintTier.SOLUTION
                    } else {
                        nextSolutionSteps = emptyMap()
                        nextHintId = null
                        nextHintText = null
                        nextHintTier = null
                    }
                } else {
                    nextSolutionSteps = emptyMap()
                    nextHintId = if (state.hintedArrowId == result.arrow.id) null else state.hintedArrowId
                    nextHintText = if (state.hintedArrowId == result.arrow.id) null else state.hintFeedbackText
                    nextHintTier = if (state.hintedArrowId == result.arrow.id) null else state.activeHintTier
                }

                _gameplayState.update { current ->
                    current.copy(
                        arrows = updatedArrows,
                        exitingArrows = current.exitingArrows + exiting,
                        blockedArrowIds = current.blockedArrowIds - result.arrow.id,
                        movesCount = current.movesCount + 1,
                        undoStack = (current.undoStack + snapshot).takeLast(50),
                        hintedArrowId = nextHintId,
                        hintFeedbackText = nextHintText,
                        solutionHintSteps = nextSolutionSteps,
                        activeHintTier = nextHintTier,
                        blockedFeedback = null,
                        isCompleting = result.isBoardComplete,
                        comboCount = nextCombo
                    )
                }

                viewModelScope.launch {
                    delay(400L)
                    _gameplayState.update { current ->
                        current.copy(exitingArrows = current.exitingArrows.filterNot { it.key == exiting.key })
                    }
                }

                if (result.isBoardComplete) {
                    handleLevelCompleted()
                }
            }

            is MoveResult.Blocked -> {
                soundManager.playBlockedThud()
                val feedback = BlockedFeedback(
                    arrowId = result.arrow.id,
                    blockerId = result.blocker.id,
                    message = result.reason
                )
                _gameplayState.update { current ->
                    current.copy(
                        mistakesCount = current.mistakesCount + 1,
                        heartsRemaining = (current.heartsRemaining - 1).coerceAtLeast(0),
                        blockedArrowIds = current.blockedArrowIds + result.arrow.id,
                        blockedFeedback = feedback,
                        comboCount = 0
                    )
                }
            }
        }
    }

    fun refillHeartsWithCoins() {
        viewModelScope.launch {
            if (repository.spendCoinsForRefill(50)) {
                soundManager.playCoinCollect()
                _gameplayState.update {
                    it.copy(heartsRemaining = 3, blockedArrowIds = emptySet(), blockedFeedback = null)
                }
            } else {
                soundManager.playBlockedThud()
                _navEvents.tryEmit(GameNavEvent.ShowToast("Need 50 coins to refill hearts, or use Restart!"))
            }
        }
    }

    private fun handleLevelCompleted() {
        if (completionJob?.isActive == true) return
        gameplayTimerJob?.cancel()
        completionJob = viewModelScope.launch {
            delay(420L)
            val state = _gameplayState.value
            if (!state.isCompleting || state.arrows.isNotEmpty()) return@launch
            val stars = PuzzleEngine.calculateStars(state.mistakesCount)
            val score = PuzzleEngine.calculateScore(
                difficulty = state.level.difficulty,
                arrowCount = state.level.arrows.size,
                mistakes = state.mistakesCount,
                stars = stars
            )

            if (state.level.isDaily && state.level.dailyDateKey != null) {
                val dateKey = state.level.dailyDateKey
                val today = GameRepository.todayDateKey()
                _currentDateKey.value = today
                val outcome = repository.recordDailyChallengeRun(
                    dateKey = dateKey,
                    stars = stars,
                    moves = state.movesCount,
                    score = score,
                    elapsedSeconds = state.elapsedSeconds.toInt(),
                    todayKey = today
                )
                _isClockTampered.value = outcome.rewardBlockedReason?.contains("rollback", ignoreCase = true) == true
                val showInterstitial = repository.adManager.shouldShowPostLevelInterstitial(state.level.levelNumber.coerceAtLeast(1))
                soundManager.playWinFanfare()

                val summary = LevelCompletionSummary(
                    levelNumber = state.level.levelNumber,
                    isDaily = true,
                    dailyDateKey = dateKey,
                    stars = stars,
                    coinsEarned = 0,
                    score = score,
                    moves = state.movesCount,
                    mistakes = state.mistakesCount,
                    initialLevel = state.level,
                    bonusClaimed = outcome.isBonusAdClaimed,
                    elapsedSeconds = state.elapsedSeconds,
                    dailyChallengeNumber = state.level.levelNumber,
                    isFirstDailyCompletion = outcome.isFirstCompletion,
                    dailyRewardPendingClaim = outcome.isRewardPendingClaim,
                    dailyRewardClaimed = outcome.isRewardAlreadyClaimed,
                    dailyRewardBlockedReason = outcome.rewardBlockedReason,
                    currentStreak = outcome.currentStreak,
                    bestStreak = outcome.bestStreak,
                    unlockedMilestones = outcome.newlyUnlockedMilestones
                )
                _lastCompletion.value = summary
                _showDailyRewardPopup.value = outcome.isRewardPendingClaim
                _navEvents.tryEmit(GameNavEvent.OpenLevelComplete(summary, showInterstitial))
            } else {
                val isReplay = repository.isLevelAlreadyCompleted(state.level.levelNumber)
                val coinsEarned = PuzzleEngine.calculateCoinsEarned(
                    difficulty = state.level.difficulty,
                    stars = stars,
                    isDaily = false,
                    isReplay = isReplay
                )
                repository.recordLevelCompletion(
                    levelNumber = state.level.levelNumber,
                    stars = stars,
                    moves = state.movesCount,
                    score = score,
                    coinsEarned = coinsEarned,
                    elapsedSeconds = state.elapsedSeconds.toInt()
                )
                val showInterstitial = repository.adManager.shouldShowPostLevelInterstitial(state.level.levelNumber)
                soundManager.playWinFanfare()

                val summary = LevelCompletionSummary(
                    levelNumber = state.level.levelNumber,
                    isDaily = false,
                    dailyDateKey = null,
                    stars = stars,
                    coinsEarned = coinsEarned,
                    score = score,
                    moves = state.movesCount,
                    mistakes = state.mistakesCount,
                    initialLevel = state.level,
                    bonusClaimed = false,
                    elapsedSeconds = state.elapsedSeconds
                )
                _lastCompletion.value = summary
                _navEvents.tryEmit(GameNavEvent.OpenLevelComplete(summary, showInterstitial))
            }
        }
    }

    fun claimDailyRewardFromPopup() {
        val summary = _lastCompletion.value ?: return
        val dateKey = summary.dailyDateKey ?: return
        if (!summary.dailyRewardPendingClaim || summary.dailyRewardClaimed) {
            _showDailyRewardPopup.value = false
            return
        }
        viewModelScope.launch {
            val result = repository.claimDailyChallengeReward(dateKey, GameRepository.todayDateKey())
            _showDailyRewardPopup.value = false
            if (result.succeeded) {
                soundManager.playCoinCollect()
                _lastCompletion.value = summary.copy(
                    coinsEarned = summary.coinsEarned + result.totalCoinsClaimed,
                    dailyRewardPendingClaim = false,
                    dailyRewardClaimed = true
                )
                val milestoneNote = if (result.claimedMilestones.isNotEmpty()) {
                    " (+${result.claimedMilestones.sumOf { it.coins }} streak bonus!)"
                } else {
                    ""
                }
                _navEvents.tryEmit(GameNavEvent.ShowToast("+${result.totalCoinsClaimed} Coins claimed!$milestoneNote"))
            } else {
                _lastCompletion.value = summary.copy(
                    dailyRewardPendingClaim = false,
                    dailyRewardBlockedReason = result.rejectedReason
                )
                result.rejectedReason?.let {
                    _navEvents.tryEmit(GameNavEvent.ShowToast(it))
                }
            }
        }
    }

    fun dismissDailyRewardPopup() {
        _showDailyRewardPopup.value = false
    }

    fun reopenDailyRewardPopup() {
        val summary = _lastCompletion.value ?: return
        if (summary.dailyRewardPendingClaim && !summary.dailyRewardClaimed) {
            _showDailyRewardPopup.value = true
        }
    }

    fun claimPendingDailyRewardForDate(dateKey: String) {
        viewModelScope.launch {
            val result = repository.claimDailyChallengeReward(dateKey, _currentDateKey.value)
            if (result.succeeded) {
                soundManager.playCoinCollect()
                _navEvents.tryEmit(GameNavEvent.ShowToast("+${result.totalCoinsClaimed} Daily Challenge Coins claimed!"))
            } else if (result.rejectedReason != null) {
                _navEvents.tryEmit(GameNavEvent.ShowToast(result.rejectedReason))
            }
        }
    }

    fun claimStreakMilestone(milestone: StreakMilestoneDefinition) {
        if (!milestone.isReadyToClaim) return
        viewModelScope.launch {
            if (repository.claimStreakMilestone(milestone)) {
                soundManager.playCoinCollect()
                _navEvents.tryEmit(GameNavEvent.ShowToast("+${milestone.rewardCoins} ${milestone.days}-Day Streak bonus claimed!"))
            }
        }
    }

    fun onUndoClicked() {
        val state = _gameplayState.value
        if (!state.canUndo) return
        val lastSnapshot = state.undoStack.last()
        soundManager.playUndoTick()
        _gameplayState.update { current ->
            current.copy(
                arrows = lastSnapshot.arrows,
                movesCount = lastSnapshot.movesCount,
                mistakesCount = lastSnapshot.mistakesCount,
                heartsRemaining = lastSnapshot.heartsRemaining,
                blockedArrowIds = lastSnapshot.blockedArrowIds,
                undoStack = current.undoStack.dropLast(1),
                hintedArrowId = null,
                hintFeedbackText = null,
                solutionHintSteps = emptyMap(),
                activeHintTier = null,
                blockedFeedback = null,
                comboCount = 0
            )
        }
    }

    fun onRestartClicked() {
        if (_gameplayState.value.isCompleting) return
        soundManager.playButtonClick()
        loadLevelSpec(_gameplayState.value.level)
    }

    fun onHintClicked(tier: HintTier = HintTier.BASIC) {
        val state = _gameplayState.value
        if (state.isPaused || state.isCompleting || state.isGeneratingLevel || state.arrows.isEmpty()) return

        if (tier == HintTier.BASIC) {
            val existingHint = state.hintedArrowId?.let { id -> state.arrows.firstOrNull { it.id == id } }
            if (existingHint != null && PuzzleEngine.canClear(state.arrows, state.level.rows, state.level.cols, existingHint)) {
                soundManager.playHintSparkle()
                return
            }
        }

        viewModelScope.launch {
            val outcome = repository.consumeTieredHint(tier)
            when (outcome) {
                is HintSpendOutcome.UsedFreeHint,
                is HintSpendOutcome.PaidWithCoins -> {
                    when (tier) {
                        HintTier.BASIC -> {
                            val hintTile = PuzzleEngine.findHintArrow(state.arrows, state.level.rows, state.level.cols)
                                ?: return@launch
                            soundManager.playHintSparkle()
                            _gameplayState.update {
                                it.copy(
                                    hintedArrowId = hintTile.id,
                                    hintFeedbackText = "Basic Hint: Tap the highlighted arrow!",
                                    activeHintTier = HintTier.BASIC,
                                    blockedFeedback = null,
                                    showInsufficientCoinsDialog = false
                                )
                            }
                        }

                        HintTier.ADVANCED -> {
                            val hintTile = PuzzleEngine.findAdvancedHintArrow(state.arrows, state.level.rows, state.level.cols)
                                ?: return@launch
                            soundManager.playHintSparkle()
                            _gameplayState.update {
                                it.copy(
                                    hintedArrowId = hintTile.id,
                                    hintFeedbackText = "Advanced Hint: Slide the highlighted arrow ${hintTile.direction.label}!",
                                    activeHintTier = HintTier.ADVANCED,
                                    showPathGuide = true,
                                    blockedFeedback = null,
                                    showInsufficientCoinsDialog = false
                                )
                            }
                        }

                        HintTier.SOLUTION -> {
                            val sequence = withContext(Dispatchers.Default) {
                                PuzzleEngine.computeSolutionSequence(
                                    arrows = state.arrows,
                                    rows = state.level.rows,
                                    cols = state.level.cols
                                )
                            } ?: return@launch
                            if (sequence.isEmpty()) return@launch
                            val stepMap = sequence.mapIndexed { idx, id -> id to (idx + 1) }.toMap()
                            soundManager.playHintSparkle()
                            _gameplayState.update {
                                it.copy(
                                    hintedArrowId = sequence.first(),
                                    solutionHintSteps = stepMap,
                                    hintFeedbackText = "Solution Sequence: Follow steps 1 → ${sequence.size}!",
                                    activeHintTier = HintTier.SOLUTION,
                                    blockedFeedback = null,
                                    showInsufficientCoinsDialog = false
                                )
                            }
                        }
                    }
                }

                is HintSpendOutcome.InsufficientCoins -> {
                    soundManager.playBlockedThud()
                    _gameplayState.update { it.copy(showInsufficientCoinsDialog = true) }
                }
            }
        }
    }

    fun dismissInsufficientCoinsDialog() {
        _gameplayState.update { it.copy(showInsufficientCoinsDialog = false) }
    }

    fun togglePathGuide() {
        soundManager.playButtonClick()
        _gameplayState.update { it.copy(showPathGuide = !it.showPathGuide) }
    }

    fun setPaused(paused: Boolean) {
        if (paused && _gameplayState.value.isCompleting) return
        soundManager.playButtonClick()
        _gameplayState.update { it.copy(isPaused = paused) }
    }

    fun toggleSound() {
        val next = !appState.value.preferences.soundEnabled
        viewModelScope.launch {
            repository.setSoundEnabled(next)
            if (next) soundManager.playButtonClick()
        }
    }

    fun toggleMusic() {
        val next = !appState.value.preferences.musicEnabled
        soundManager.playButtonClick()
        viewModelScope.launch { repository.setMusicEnabled(next) }
    }

    fun toggleVibration() {
        val next = !appState.value.preferences.vibrationEnabled
        soundManager.playButtonClick()
        viewModelScope.launch { repository.setVibrationEnabled(next) }
    }

    fun setLanguage(code: String) {
        soundManager.playButtonClick()
        viewModelScope.launch { repository.setLanguageCode(code) }
    }

    fun onThemeClicked(theme: GameThemePalette) {
        val prefs = appState.value.preferences
        viewModelScope.launch {
            if (theme.id in prefs.unlockedThemeIds) {
                soundManager.playButtonClick()
                repository.selectTheme(theme.id)
            } else {
                val unlocked = repository.unlockOrSelectTheme(theme.id, theme.priceCoins)
                if (unlocked) {
                    soundManager.playCoinCollect()
                    _navEvents.tryEmit(GameNavEvent.ShowToast("${theme.name} theme unlocked!"))
                } else {
                    soundManager.playBlockedThud()
                    _navEvents.tryEmit(
                        GameNavEvent.ShowToast("Need ${theme.priceCoins - prefs.coins} more coins to unlock ${theme.name}.")
                    )
                }
            }
        }
    }

    fun claimDailyLoginReward() {
        viewModelScope.launch {
            val awarded = repository.claimDailyLoginReward()
            if (awarded != null) {
                soundManager.playCoinCollect()
                _navEvents.tryEmit(GameNavEvent.ShowToast("+$awarded Daily Reward coins claimed!"))
            } else {
                _navEvents.tryEmit(GameNavEvent.ShowToast("Today's daily reward is already claimed!"))
            }
        }
    }

    fun claimMilestone(milestone: MilestoneDefinition) {
        if (!milestone.isReadyToClaim) return
        viewModelScope.launch {
            if (repository.claimMilestone(milestone.id, milestone.rewardCoins)) {
                soundManager.playCoinCollect()
                _navEvents.tryEmit(GameNavEvent.ShowToast("+${milestone.rewardCoins} coins claimed!"))
            }
        }
    }

    fun startRewardedOffer(offer: RewardedOfferType) {
        soundManager.playButtonClick()
        _gameplayState.update { it.copy(showInsufficientCoinsDialog = false) }
        _activeRewardOffer.value = offer
    }

    fun launchRewardedAd(activity: Activity?, offer: RewardedOfferType) {
        if (activity == null) {
            _rewardedAdState.value = RewardedAdUiState.Error(offer, "Host activity unavailable.")
            return
        }
        adController.loadAndShowRewardedAd(
            activity = activity,
            offer = offer,
            onLoadingStarted = {
                _rewardedAdState.value = RewardedAdUiState.Loading(offer)
            },
            onAdOpened = {
                _rewardedAdState.value = RewardedAdUiState.Idle
            },
            onRewardEarned = {
                completeRewardedOffer(offer)
            },
            onDismissedWithoutReward = {
                _activeRewardOffer.value = null
                _rewardedAdState.value = RewardedAdUiState.Idle
                _navEvents.tryEmit(GameNavEvent.ShowToast("Finish watching the ad to claim ${offer.rewardSummary}."))
            },
            onFailed = { errorMsg ->
                _rewardedAdState.value = RewardedAdUiState.Error(offer, errorMsg)
            }
        )
    }

    fun cancelRewardedOffer() {
        _activeRewardOffer.value = null
        _rewardedAdState.value = RewardedAdUiState.Idle
    }

    fun completeRewardedOffer(offer: RewardedOfferType) {
        _activeRewardOffer.value = null
        _rewardedAdState.value = RewardedAdUiState.Idle
        viewModelScope.launch {
            when (offer) {
                RewardedOfferType.EXTRA_HINT -> {
                    repository.addFreeHint(1)
                    soundManager.playHintSparkle()
                    _navEvents.tryEmit(GameNavEvent.ShowToast("+1 Free Hint added!"))
                }

                RewardedOfferType.BONUS_COINS -> {
                    repository.addBonusCoins(100)
                    soundManager.playCoinCollect()
                    _navEvents.tryEmit(GameNavEvent.ShowToast("+100 Bonus Coins added!"))
                }

                RewardedOfferType.DOUBLE_LEVEL_COINS -> {
                    val summary = _lastCompletion.value
                    if (summary != null && !summary.bonusClaimed) {
                        repository.addBonusCoins(summary.coinsEarned)
                        soundManager.playCoinCollect()
                        _lastCompletion.value = summary.copy(
                            coinsEarned = summary.coinsEarned * 2,
                            bonusClaimed = true
                        )
                        _navEvents.tryEmit(GameNavEvent.ShowToast("Coins doubled!"))
                    }
                }

                RewardedOfferType.REVIVE_HEARTS -> {
                    soundManager.playCoinCollect()
                    _gameplayState.update {
                        it.copy(heartsRemaining = 3, blockedArrowIds = emptySet(), blockedFeedback = null)
                    }
                    _navEvents.tryEmit(GameNavEvent.ShowToast("+3 Hearts refilled!"))
                }

                RewardedOfferType.DAILY_BONUS_COINS -> {
                    val summary = _lastCompletion.value
                    if (summary != null && !summary.bonusClaimed) {
                        val awarded = repository.claimDailyBonusAdCoins(summary.dailyDateKey)
                        if (awarded > 0) {
                            soundManager.playCoinCollect()
                            _lastCompletion.value = summary.copy(
                                coinsEarned = summary.coinsEarned + awarded,
                                bonusClaimed = true
                            )
                            _navEvents.tryEmit(GameNavEvent.ShowToast("+$awarded Daily Bonus Coins added!"))
                        }
                    }
                }
            }
        }
    }

    fun resetProgress() {
        soundManager.playButtonClick()
        viewModelScope.launch {
            repository.resetAllProgress()
            _isClockTampered.value = false
            _lastCompletion.value = null
            _showDailyRewardPopup.value = false
            loadLevelSpec(repository.getLevel(1))
            _navEvents.tryEmit(GameNavEvent.ShowToast("Progress reset to Level 1."))
        }
    }

    override fun onCleared() {
        super.onCleared()
        completionJob?.cancel()
        gameplayTimerJob?.cancel()
        midnightWatcherJob?.cancel()
        levelLoadJob?.cancel()
        soundManager.release()
    }
}
