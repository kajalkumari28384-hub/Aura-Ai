package com.aura.ai.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aura.ai.data.db.entity.DocumentEntity
import com.aura.ai.data.db.entity.MemoryEntity
import com.aura.ai.data.repo.DocumentsRepository
import com.aura.ai.data.repo.MemoryRepository
import com.aura.ai.di.ServiceLocator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Saved document library: search, open, share, delete (verified). */
class DocumentsViewModel(
    private val repo: DocumentsRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    val documents: StateFlow<List<DocumentEntity>> = combine(repo.observeAll(), query) { all, q ->
        if (q.isBlank()) all else all.filter {
            it.name.contains(q, true) || it.format.contains(q, true) || it.source.contains(q, true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    fun setSearch(v: String) {
        query.value = v
    }

    fun open(entity: DocumentEntity) {
        val ok = repo.open(entity)
        _status.value = if (ok) "Opening ${entity.name}" else "No app found to open .${entity.format}"
    }

    fun share(entity: DocumentEntity) {
        val ok = repo.share(entity)
        _status.value = if (ok) "Share sheet open" else "Share failed"
    }

    fun delete(entity: DocumentEntity) {
        viewModelScope.launch {
            val result = repo.delete(entity)
            _status.value = if (result.isSuccess) {
                "Deleted ${entity.name} ✓"
            } else {
                "Delete failed: ${result.exceptionOrNull()?.message}"
            }
        }
    }

    fun consumeStatus() {
        _status.value = null
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { DocumentsViewModel(ServiceLocator.documents) }
        }
    }
}

/** Personal memory: edit, delete, export, wipe. */
class MemoryViewModel(
    private val repo: MemoryRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    val memories: StateFlow<List<MemoryEntity>> = combine(repo.observeAll(), query) { all, q ->
        if (q.isBlank()) all else all.filter {
            it.key.contains(q, true) || it.value.contains(q, true)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val searchQuery: StateFlow<String> = query

    private val _exportText = MutableStateFlow<String?>(null)
    val exportText: StateFlow<String?> = _exportText

    private val _status = MutableStateFlow<String?>(null)
    val status: StateFlow<String?> = _status

    fun setSearch(v: String) {
        query.value = v
    }

    fun remember(key: String, value: String, category: String) {
        if (key.isBlank() || value.isBlank()) {
            _status.value = "Key aur value dono chahiye"
            return
        }
        viewModelScope.launch {
            repo.remember(key.trim(), value.trim(), category)
            _status.value = "Memory saved ✓"
        }
    }

    fun update(memory: MemoryEntity, newValue: String) {
        viewModelScope.launch {
            repo.update(memory.copy(value = newValue))
            _status.value = "Updated ✓"
        }
    }

    fun delete(memory: MemoryEntity) {
        viewModelScope.launch {
            repo.delete(memory)
            _status.value = "Deleted"
        }
    }

    fun clearAll() {
        viewModelScope.launch {
            repo.clear()
            _status.value = "All memories wiped"
        }
    }

    fun exportAll() {
        viewModelScope.launch {
            _exportText.value = repo.exportJson()
            _status.value = "Export ready"
        }
    }

    fun consumeExport() {
        _exportText.value = null
    }

    fun consumeStatus() {
        _status.value = null
    }

    companion object {
        fun factory() = viewModelFactory {
            initializer { MemoryViewModel(ServiceLocator.memoryRepository) }
        }
    }
}
