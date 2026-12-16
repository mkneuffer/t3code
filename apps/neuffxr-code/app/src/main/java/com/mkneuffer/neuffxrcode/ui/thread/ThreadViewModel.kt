package com.mkneuffer.neuffxrcode.ui.thread

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mkneuffer.neuffxrcode.domain.model.ThreadDetail
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadView
import com.mkneuffer.neuffxrcode.domain.usecase.ThreadViews
import com.mkneuffer.neuffxrcode.platform.ServerConnection
import com.mkneuffer.neuffxrcode.platform.SpatialApplication
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn

/** One thread for one window. It listens to the thread only while a window is showing it. */
class ThreadViewModel(private val connection: ServerConnection, threadId: String) : ViewModel() {
    /** Where a changed model file can be loaded from, or null when it cannot be shown. */
    fun modelUri(fileName: String): String? = connection.modelUri(fileName)

    private val detail = connection.server.thread(threadId)
        .map<ThreadDetail, ThreadDetail?> { it }
        .onStart { emit(null) }
        .catch { emit(null) }

    /** Null until the thread list has it, or once the thread is gone. */
    val state: StateFlow<ThreadView?> = combine(connection.server.threads(), detail) { threads, detail ->
        threads.firstOrNull { it.id == threadId }?.let { ThreadViews.build(it, detail) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(threadId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { ThreadViewModel((this[APPLICATION_KEY] as SpatialApplication).connection, threadId) }
        }
    }
}
