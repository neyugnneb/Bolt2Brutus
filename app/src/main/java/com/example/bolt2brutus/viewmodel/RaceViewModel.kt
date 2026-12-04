package com.example.bolt2brutus.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.example.bolt2brutus.data.repository.AuthRepository
import com.example.bolt2brutus.data.repository.RaceAttemptRepository
import com.example.bolt2brutus.data.repository.RaceRepository
import com.example.bolt2brutus.data.repository.StatueVisitRepository
import com.example.bolt2brutus.data.repository.UserRepository
import com.example.bolt2brutus.data.seed.DataSeeder
import com.example.bolt2brutus.model.Race
import com.example.bolt2brutus.model.RaceAttempt
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

data class AttemptHistoryState(
    val attempts: List<RaceAttempt> = emptyList(),
    val pageNumber: Int = 1,
    val hasNext: Boolean = false,
    val isLoading: Boolean = false,
    val lastVisible: DocumentSnapshot? = null,
)

/** Presenter for choosing a race and creating, finishing, and deleting race attempts. */
@OptIn(ExperimentalCoroutinesApi::class)
class RaceViewModel(
    authRepository: AuthRepository = AuthRepository(),
    raceRepository: RaceRepository = RaceRepository(),
    private val raceAttemptRepository: RaceAttemptRepository = RaceAttemptRepository(),
    private val userRepository: UserRepository = UserRepository(),
    private val statueVisitRepository: StatueVisitRepository = StatueVisitRepository(),
    dataSeeder: DataSeeder = DataSeeder(),
) : ViewModel() {

    private val uid: String? = authRepository.currentUserId

    private data class PageRequest(
        val after: DocumentSnapshot? = null,
        val pageNumber: Int = 1,
        val revision: Int = 0,
    )

    private val pageRequest = MutableStateFlow(PageRequest())
    private val previousCursors = mutableListOf<DocumentSnapshot?>()
    private var displayedRequest: PageRequest? = null

    private val _message = MutableLiveData<String?>()
    val message: LiveData<String?> = _message

    val races: LiveData<List<Race>> = raceRepository.observeAll()
        .catch { _message.value = it.message }
        .asLiveData()

    val attemptHistory: LiveData<AttemptHistoryState> = pageRequest.flatMapLatest { request ->
        if (uid == null) {
            flowOf(AttemptHistoryState())
        } else {
            raceAttemptRepository.observePageForUser(uid, request.after)
                .map { page ->
                    displayedRequest = request
                    AttemptHistoryState(
                        attempts = page.attempts,
                        pageNumber = request.pageNumber,
                        hasNext = page.hasNext,
                        lastVisible = page.lastVisible,
                    )
                }
                .onStart { emit(AttemptHistoryState(pageNumber = request.pageNumber, isLoading = true)) }
                .catch {
                    _message.value = it.message
                    emit(AttemptHistoryState(pageNumber = request.pageNumber))
                }
        }
    }.asLiveData(timeoutInMs = 0)

    fun nextAttemptsPage() {
        val state = attemptHistory.value ?: return
        if (state.isLoading || !state.hasNext || displayedRequest != pageRequest.value) return
        val cursor = state.lastVisible ?: return
        previousCursors.add(pageRequest.value.after)
        pageRequest.value = PageRequest(cursor, state.pageNumber + 1)
    }

    fun previousAttemptsPage() {
        val state = attemptHistory.value ?: return
        if (state.isLoading || previousCursors.isEmpty() || state.pageNumber != pageRequest.value.pageNumber) return
        pageRequest.value = PageRequest(previousCursors.removeAt(previousCursors.lastIndex), state.pageNumber - 1)
    }

    private fun refreshAttempts() {
        previousCursors.clear()
        pageRequest.value = PageRequest(revision = pageRequest.value.revision + 1)
    }

    init {
        viewModelScope.launch {
            try {
                dataSeeder.seedIfOutdated()
            } catch (e: Exception) {
                _message.value = e.message
            }
        }
    }

    fun startRace(race: Race) {
        val uid = uid ?: return
        launchCatching {
            val user = userRepository.get(uid) ?: error("Profile not found")
            raceAttemptRepository.start(user, race)
            refreshAttempts()
            statueVisitRepository.record(uid, race.startStatue)
            _message.value = "Started ${race.raceName}"
        }
    }

    // TODO: Replace with GPS arrival detection at the destination statue.
    fun finishRace(attempt: RaceAttempt) {
        val uid = uid ?: return
        launchCatching {
            raceAttemptRepository.complete(attempt)
            refreshAttempts()
            races.value?.find { it.id == attempt.raceId }?.let { race ->
                statueVisitRepository.record(uid, race.endStatue)
            }
        }
    }

    fun deleteAttempt(attempt: RaceAttempt) {
        launchCatching {
            raceAttemptRepository.delete(attempt.id)
            refreshAttempts()
        }
    }

    fun messageShown() {
        _message.value = null
    }

    private fun launchCatching(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: Exception) {
                _message.value = e.message ?: "Something went wrong"
            }
        }
    }
}
