package com.jason.agentgym.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import com.jason.agentgym.domain.model.LearningSearchResult
import com.jason.agentgym.domain.repository.LearningSearchRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.After

@OptIn(ExperimentalCoroutinesApi::class)
class SearchViewModelTest {
    private var activeVm: SearchViewModel? = null
    @After fun restoreDispatcher() { Dispatchers.resetMain() }
    @Test fun emptyQueriesNeverCallRepository() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            var calls = 0
            val repo = object : LearningSearchRepository {
                override suspend fun search(courseId: String, query: String): List<LearningSearchResult> { calls++; return emptyList() }
            }
            val vm = SearchViewModel(SavedStateHandle(), repo).also { activeVm = it }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.results.collect { } }
            vm.updateQuery("   "); advanceTimeBy(500); runCurrent()
            assertEquals(0, calls); assertEquals("", vm.results.value.query)
        } finally { activeVm?.viewModelScope?.cancel() }
    }
    @Test fun slowOldQueryCannotOverwriteLatestQuery() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val repo = object : LearningSearchRepository {
                override suspend fun search(courseId: String, query: String): List<LearningSearchResult> {
                    if (query == "old") delay(1_000)
                    return emptyList()
                }
            }
            val vm = SearchViewModel(SavedStateHandle(), repo).also { activeVm = it }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.results.collect { } }
            vm.updateQuery("old"); advanceTimeBy(250); runCurrent()
            vm.updateQuery("new"); advanceTimeBy(250); runCurrent()
            assertEquals("new", vm.results.value.query)
            advanceTimeBy(1_500); runCurrent(); assertEquals("new", vm.results.value.query)
        } finally { activeVm?.viewModelScope?.cancel() }
    }
    @Test fun savedQueryRestoresAndRecomputes() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val seen = mutableListOf<String>()
            val repo = object : LearningSearchRepository {
                override suspend fun search(courseId: String, query: String): List<LearningSearchResult> { seen += query; return emptyList() }
            }
            val handle = SavedStateHandle(mapOf("searchQuery" to "  智能体  "))
            val vm = SearchViewModel(handle, repo).also { activeVm = it }
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.results.collect { } }
            advanceTimeBy(250); runCurrent()
            assertEquals("  智能体  ", vm.query.value); assertEquals(listOf("智能体"), seen)
            vm.updateQuery("笔记"); assertEquals("笔记", handle.get<String>("searchQuery"))
        } finally { activeVm?.viewModelScope?.cancel() }
    }
}
