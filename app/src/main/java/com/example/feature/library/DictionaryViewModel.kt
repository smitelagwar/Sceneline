package com.example.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.LexiconEntry
import com.example.core.model.LexiconEntryDetail
import com.example.core.model.LexiconIntegrityInfo
import com.example.data.learning.SavedLexiconRepository
import com.example.data.lexicon.LexiconRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DictionaryUiState(
    val query: String = "",
    val selectedTrack: String = "ALL",
    val isSearching: Boolean = false,
    val results: List<LexiconEntry> = emptyList(),
    val selectedDetail: LexiconEntryDetail? = null,
    val integrityInfo: LexiconIntegrityInfo? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class DictionaryViewModel(
    private val lexiconRepository: LexiconRepository,
    private val savedLexiconRepository: SavedLexiconRepository,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val trackFlow = MutableStateFlow("ALL")
    private val selectedDetailFlow = MutableStateFlow<LexiconEntryDetail?>(null)
    private val integrityFlow = MutableStateFlow<LexiconIntegrityInfo?>(null)

    private val searchResultsFlow = combine(
        queryFlow.debounce(110L),
        trackFlow,
    ) { q, track -> q to track }
        .flatMapLatest { (q, track) ->
            flow {
                emit(true to emptyList<LexiconEntry>())
                val hits = runCatching {
                    lexiconRepository.searchEntries(
                        query = q,
                        trackFilter = track,
                        limit = 60,
                    )
                }.getOrDefault(emptyList())
                emit(false to hits)
            }
        }

    val uiState: StateFlow<DictionaryUiState> = combine(
        queryFlow,
        trackFlow,
        searchResultsFlow,
        selectedDetailFlow,
        integrityFlow,
    ) { query, track, searchPair, detail, integrity ->
        DictionaryUiState(
            query = query,
            selectedTrack = track,
            isSearching = searchPair.first,
            results = searchPair.second,
            selectedDetail = detail,
            integrityInfo = integrity,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DictionaryUiState(),
    )

    init {
        viewModelScope.launch {
            runCatching { lexiconRepository.getIntegrityInfo() }
                .onSuccess { integrityFlow.value = it }
        }
    }

    fun updateQuery(newQuery: String) {
        queryFlow.value = newQuery
    }

    fun selectTrack(track: String) {
        trackFlow.value = track
    }

    fun openEntryDetail(entryId: String) {
        viewModelScope.launch {
            selectedDetailFlow.value = runCatching {
                lexiconRepository.getEntryDetail(entryId)
            }.getOrNull()
        }
    }

    fun dismissEntryDetail() {
        selectedDetailFlow.value = null
    }

    fun toggleSaveEntry(entry: LexiconEntry, currentlySaved: Boolean) {
        viewModelScope.launch {
            savedLexiconRepository.toggleSaveLexiconEntry(entry, currentlySaved)
        }
    }

    companion object {
        fun factory(
            lexiconRepository: LexiconRepository,
            savedLexiconRepository: SavedLexiconRepository,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return DictionaryViewModel(
                    lexiconRepository = lexiconRepository,
                    savedLexiconRepository = savedLexiconRepository,
                ) as T
            }
        }
    }
}
