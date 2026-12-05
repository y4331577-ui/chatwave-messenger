package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.model.AdminLogRecord
import com.example.data.model.AdminSessionInfo
import com.example.data.model.AdminUserRecord
import com.example.data.model.ModerationReport
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.AdminModerationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModel(
    val currentUserId: String,
    private val adminRepo: AdminModerationRepository
) : ViewModel() {

    private val _sessionState = MutableStateFlow<UiState<AdminSessionInfo>>(UiState.Loading)
    val sessionState: StateFlow<UiState<AdminSessionInfo>> = _sessionState.asStateFlow()

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    init {
        refreshAdminSession()
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun refreshAdminSession() {
        viewModelScope.launch {
            _sessionState.value = UiState.Loading
            val session = adminRepo.getAdminSession()
            _sessionState.value = UiState.Success(session)
        }
    }

    val allUsersState: StateFlow<UiState<List<PublicProfile>>> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) {
                adminRepo.observeAllUsersForAdmin()
                    .map<List<PublicProfile>, UiState<List<PublicProfile>>> { UiState.Success(it) }
                    .catch { err ->
                        rethrowIfPureCancellation(err)
                        emit(UiState.Error(unwrapFirestoreMessage(err, "Cannot load users")))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val allReportsState: StateFlow<UiState<List<ModerationReport>>> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) {
                adminRepo.observeAllReportsForAdmin()
                    .map<List<ModerationReport>, UiState<List<ModerationReport>>> { UiState.Success(it) }
                    .catch { err ->
                        rethrowIfPureCancellation(err)
                        emit(UiState.Error(unwrapFirestoreMessage(err, "Cannot load reports")))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val moderatorsState: StateFlow<UiState<List<AdminUserRecord>>> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) {
                adminRepo.observeAdminUsers()
                    .map<List<AdminUserRecord>, UiState<List<AdminUserRecord>>> { UiState.Success(it) }
                    .catch { err ->
                        rethrowIfPureCancellation(err)
                        emit(UiState.Error(unwrapFirestoreMessage(err, "Cannot load moderators")))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val adminLogsState: StateFlow<UiState<List<AdminLogRecord>>> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) {
                adminRepo.observeAdminLogs()
                    .map<List<AdminLogRecord>, UiState<List<AdminLogRecord>>> { UiState.Success(it) }
                    .catch { err ->
                        rethrowIfPureCancellation(err)
                        emit(UiState.Error(unwrapFirestoreMessage(err, "Cannot load audit logs")))
                    }
            } else {
                flowOf(UiState.Success(emptyList()))
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val globalMessageCount: StateFlow<Long> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) adminRepo.observeGlobalMessageCount()
            else flowOf(0L)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0L)

    val globalGroupsCount: StateFlow<Int> = _sessionState
        .flatMapLatest { state ->
            val session = (state as? UiState.Success)?.data
            if (session?.isAdmin == true) adminRepo.observeAllGroupsCount()
            else flowOf(0)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    fun setUserAccountStatus(targetUid: String, newStatus: String, reason: String) {
        viewModelScope.launch {
            val res = adminRepo.setUserAccountStatus(targetUid, newStatus, reason)
            res.onSuccess { _feedback.value = "Account updated to $newStatus" }
                .onFailure { _feedback.value = it.message ?: "Action denied" }
        }
    }

    fun resolveReport(reportId: String, newStatus: String, note: String) {
        viewModelScope.launch {
            val res = adminRepo.resolveReport(reportId, newStatus, note)
            res.onSuccess { _feedback.value = "Report marked as $newStatus" }
                .onFailure { _feedback.value = it.message ?: "Action denied" }
        }
    }

    fun addModerator(targetUid: String, email: String, displayName: String, role: String) {
        viewModelScope.launch {
            val res = adminRepo.addModerator(targetUid, email, displayName, role)
            res.onSuccess { _feedback.value = "Added $role access for $email" }
                .onFailure { _feedback.value = it.message ?: "Only Super-Admin can add moderators" }
        }
    }

    fun removeModerator(targetUid: String) {
        viewModelScope.launch {
            val res = adminRepo.removeModerator(targetUid)
            res.onSuccess { _feedback.value = "Moderator removed" }
                .onFailure { _feedback.value = it.message ?: "Only Super-Admin can remove moderators" }
        }
    }

    private fun rethrowIfPureCancellation(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
    }
}
