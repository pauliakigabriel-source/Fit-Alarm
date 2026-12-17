package com.fitalarm.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitalarm.app.appContainer
import com.fitalarm.app.data.AlarmEntity
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = app.appContainer.repository

    val alarms: StateFlow<List<AlarmEntity>> =
        repo.alarms.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setEnabled(id: Int, enabled: Boolean) {
        viewModelScope.launch { repo.setEnabled(id, enabled) }
    }
}
