package app.ogma.feature.ideas

import app.ogma.core.data.IdeaRepository
import app.ogma.core.model.IdeaSummary
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IdeasViewModelTest {
    private val summaries = MutableSharedFlow<List<IdeaSummary>>()
    private val viewModel by lazy {
        val unused = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(IdeaRepository::class.java)) { _, method, _ ->
            error("${method.name} is not expected here")
        } as IdeaRepository
        IdeasViewModel(object : IdeaRepository by unused {
            override fun observeSummaries() = summaries
        }, CoroutineScope(Dispatchers.Unconfined))
    }

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun `stays loading until the store answers, so empty never flashes`() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
        assertEquals(IdeasUiState.Loading, viewModel.state.value)
        val rows = listOf(IdeaSummary(null, 1, "hello"))
        summaries.emit(rows)
        assertEquals(IdeasUiState.Loaded(rows), viewModel.state.value)
    }
}
