package com.peak.fitness.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.peak.fitness.PeakApp
import com.peak.fitness.data.SettingsStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as PeakApp).container
    private val settings = SettingsStore(app)
    private val today: String = LocalDate.now().toString()

    val state: StateFlow<HomeUiState> = combine(
        container.planRepository.observeDay(today),
        container.workoutRepository.observeFinishedSessions(),
        container.profileRepository.observe()
    ) { plan, sessions, _ ->
        HomeStateBuilder.build(
            date = today,
            plan = plan,
            hasApiKey = settings.hasApiKey(),
            sessionDates = sessions.map { it.date },
            today = today
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeStateBuilder.build(
            date = today,
            plan = null,
            hasApiKey = settings.hasApiKey(),
            sessionDates = emptyList(),
            today = today
        )
    )
}